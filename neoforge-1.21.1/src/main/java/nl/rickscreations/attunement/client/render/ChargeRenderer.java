package nl.rickscreations.attunement.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.client.ChargingBlock;
import nl.rickscreations.attunement.client.ClientCharges;
import nl.rickscreations.attunement.config.ClientConfig;
import nl.rickscreations.attunement.core.look.Effects;

/** Draws the new block growing over the old one. */
public final class ChargeRenderer {
    /** Rules whose overlay failed once. They keep their particles and glow. */
    private static final Set<String> BROKEN = new HashSet<>();

    /** Most meshes replaced by a fresh one in the same frame. New blocks do not wait. */
    private static final int REBUILDS = 24;

    private static int rebuilds;

    private ChargeRenderer() {}

    public static void reset() {
        BROKEN.clear();
    }

    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES
                || ClientCharges.all().isEmpty()
                || ClientConfig.quality() == ClientConfig.Quality.OFF) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Vec3 cam = e.getCamera().getPosition();
        double max = ClientConfig.DISTANCE.get() * ClientConfig.DISTANCE.get();
        List<ChargingBlock> list = new ArrayList<>();
        for (ChargingBlock s : ClientCharges.all().values())
            // Hidden blocks must always be drawn, or they would be invisible.
            if ((s.hidden || s.pos.distToCenterSqr(cam) < max) && e.getFrustum().isVisible(new AABB(s.pos)))
                list.add(s);
        int cap = ClientConfig.MAX_RENDERED.getAsInt();
        if (list.size() > cap) {
            list.sort(Comparator.comparingDouble(s -> s.hidden ? -1 : s.pos.distToCenterSqr(cam)));
            list = new ArrayList<>(list.subList(
                    0, Math.max(cap, (int) list.stream().filter(s -> s.hidden).count())));
        }
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        double time = level.getGameTime() + (double) e.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack pose = new PoseStack();
        // Pull everything a hair towards the camera. The offset grows with distance, just like depth errors do.
        pose.scale(0.9997f, 0.9997f, 0.9997f);
        rebuilds = REBUILDS;
        list.removeIf(s -> !s.effects(time).showProgress() || !prepare(level, s, time, cam));
        for (RenderType layer : LAYERS)
            for (ChargingBlock s : list) {
                if (s.mesh == null
                        || !s.mesh.has(layer)
                        || s.finished >= 0 && time - s.finished >= ClientCharges.LINGER - 4) continue;
                draw(pose, cam, s, (x, eye) -> s.mesh.draw(x, buffers.getBuffer(layer), layer, eye[0], eye[1], eye[2]));
            }
        for (ChargingBlock s : list)
            draw(pose, cam, s, (x, eye) -> glow(s, time, x, buffers.getBuffer(GlowType.GLOW), eye));
        buffers.endBatch();
    }

    private static final List<RenderType> LAYERS = List.of(
            RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout(), RenderType.translucentMovingBlock());

    private static void draw(PoseStack pose, Vec3 cam, ChargingBlock s, BiConsumer<PoseStack.Pose, float[]> what) {
        float[] eye = {(float) (cam.x - s.pos.getX()), (float) (cam.y - s.pos.getY()), (float) (cam.z - s.pos.getZ())};
        pose.pushPose();
        pose.translate(s.pos.getX() - cam.x, s.pos.getY() - cam.y, s.pos.getZ() - cam.z);
        what.accept(pose.last(), eye);
        pose.popPose();
    }

    /** Pixels along one side of a block. Far away nobody can tell, and it saves most of the work. */
    private static int pixels(double distanceSqr) {
        int near = ClientConfig.quality() == ClientConfig.Quality.LOW ? 8 : 16;
        return distanceSqr < 14 * 14 ? near : distanceSqr < 36 * 36 ? near / 2 : near / 4;
    }

    /** Builds what is needed for this frame. A model that cannot be read never stops the others. */
    private static boolean prepare(ClientLevel level, ChargingBlock s, double time, Vec3 cam) {
        if (BROKEN.contains(s.ruleId)) {
            s.mesh = null;
            return true;
        }
        try {
            Effects fx = s.effects(time);
            int size = pixels(s.pos.distToCenterSqr(cam));
            // Light and neighbours can change, so look again twice a second.
            if (s.mesh == null || rebuilds > 0 && (s.mesh.size != size || Math.abs(time - s.mesh.looked) > 10)) {
                long around = BlockMesh.surroundings(level, s.pos);
                if (s.mesh == null || s.mesh.size != size || s.mesh.surroundings != around) {
                    s.mesh = new BlockMesh(level, s, fx.style(), (float) fx.softness(), size, around);
                    rebuilds--;
                }
                s.mesh.looked = (long) time - (s.seed & 3);
            }
            float p = s.shown(time);
            if (!fx.style().equals("none"))
                s.mesh.update(s.finished >= 0 ? 1.01f : p, (float) (fx.glow() * ClientConfig.GLOW.get()));
            return true;
        } catch (RuntimeException x) {
            if (BROKEN.add(s.ruleId))
                Attunement.LOG.error(
                        "Could not draw the transformation of rule {} into {}. It now only shows a glow.",
                        s.ruleId,
                        s.to,
                        x);
            s.mesh = null;
            if (s.hidden) {
                s.hidden = false;
                level.setSectionDirtyWithNeighbors(s.pos.getX() >> 4, s.pos.getY() >> 4, s.pos.getZ() >> 4);
            }
            return true;
        }
    }

    private static void glow(ChargingBlock s, double time, PoseStack.Pose pose, VertexConsumer c, float[] eye) {
        Effects fx = s.effects(time);
        // A colour in the rule wins. Otherwise everything takes its colour from the blocks.
        Integer own = fx.color();
        float p = s.shown(time), glow = (float) (fx.glow() * ClientConfig.GLOW.get());
        if (s.mesh == null) {
            box(pose, c, own == null ? 0xFFFFFF : own, 0.25f + 0.15f * (float) Math.sin(time * 0.2));
            return;
        }
        if (glow <= 0) return;
        if (!fx.style().equals("none"))
            for (BlockMesh.Glow g : s.mesh.glow)
                if (BlockMesh.towards(g.corners(), 3, eye[0], eye[1], eye[2]))
                    quad(pose, c, g.corners(), own == null ? g.color() : own, g.strength());
        int all = own == null ? Colors.pack(Colors.lift(Colors.unpack(s.mesh.color), 1.5f)) : own;
        float shine;
        if (s.finished >= 0) {
            // A short flash that fades out softly.
            float left = (float) Math.max(0, 1 - (time - s.finished) / ClientCharges.LINGER);
            shine = (float) fx.flash() * 0.45f * left * left;
        } else shine = 0.1f * p * p * (0.6f + 0.4f * (float) Math.sin(time * 0.15));
        for (float[] q : s.mesh.shell)
            if (BlockMesh.towards(q, 3, eye[0], eye[1], eye[2])) quad(pose, c, q, all, shine * glow);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer c, float[] q, int color, float a) {
        int alpha = Mth.clamp((int) (a * 255), 0, 255);
        for (int i = 0; i < 12; i += 3)
            c.addVertex(pose, q[i], q[i + 1], q[i + 2])
                    .setColor(color >> 16 & 255, color >> 8 & 255, color & 255, alpha);
    }

    private static void box(PoseStack.Pose pose, VertexConsumer c, int color, float a) {
        float l = -0.003f, h = 1.003f;
        for (float[] q : new float[][] {
            {l, l, l, h, l, l, h, l, h, l, l, h},
            {l, h, l, l, h, h, h, h, h, h, h, l},
            {l, l, l, l, h, l, h, h, l, h, l, l},
            {l, l, h, h, l, h, h, h, h, l, h, h},
            {l, l, l, l, l, h, l, h, h, l, h, l},
            {h, l, l, h, h, l, h, h, h, h, l, h}
        }) quad(pose, c, q, color, a);
    }
}
