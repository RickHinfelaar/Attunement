package nl.rickscreations.attunement.client.scene;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.Texts;
import nl.rickscreations.attunement.core.scene.Scene;
import nl.rickscreations.attunement.core.scene.Spot;
import nl.rickscreations.attunement.core.scene.Thing;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Scenes as a small turning 3D view, for any screen. The block in the middle switches between before and after. Knows
 * nothing about JEI.
 */
public final class SceneView {
    private static final float PITCH = 28, YAW = 225, MAX_SCALE = 26, BEHIND = 0.4f;
    /** Milliseconds. */
    private static final int BEFORE_AFTER = 2200, FADE = 500, NEXT_LOOK = 1500, FULL_TURN = 24_000, REST = 6000;

    private static final Set<EntityType<?>> BROKEN_MOBS = new HashSet<>();

    /** @param why the condition it belongs to, or null */
    private record Part(BlockPos pos, List<BlockState> looks, Component why, boolean any) {}

    private record Mob(List<EntityType<?>> types, Vec3 at, Component why, boolean any) {}

    /** What is under the mouse. */
    private record Hit(Component name, Component why, double distance) {}

    private final int width, height;
    private final List<Scene> scenes;
    private final List<BlockState> before, after;
    private final Map<EntityType<?>, Entity> mobEntities = new HashMap<>();
    private List<Part> parts;
    private List<Mob> mobs;
    private Vec3 middle;
    private float radius, yaw = YAW, pitch = PITCH;
    private int index;
    private long lastFrame = Util.getMillis(), touched = -REST;

    public SceneView(int width, int height, List<Scene> scenes, List<BlockState> before, List<BlockState> after) {
        this.width = width;
        this.height = height;
        this.scenes = scenes;
        this.before = before;
        this.after = after;
        show(0);
    }

    public Scene scene() {
        return scenes.get(index);
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int index() {
        return index;
    }

    public int count() {
        return scenes.size();
    }

    /** Another way to do the same. Starts over after the last. */
    public void show(int which) {
        index = Math.floorMod(which, scenes.size());
        parts = new ArrayList<>();
        mobs = new ArrayList<>();
        AABB bounds = new AABB(0, 0, 0, 1, 1, 1);
        for (Map.Entry<Spot, Scene.Cell> e : scene().cells().entrySet()) {
            Spot s = e.getKey();
            Thing thing = e.getValue().thing();
            BlockPos pos = new BlockPos(s.x(), s.y(), s.z());
            bounds = bounds.minmax(new AABB(pos));
            parts.add(new Part(pos, Looks.of(thing), why(e.getValue().why()), thing instanceof Thing.AnyBlock));
        }
        for (Scene.Mob m : scene().mobs()) {
            Spot s = m.spot();
            bounds = bounds.minmax(new AABB(new BlockPos(s.x(), s.y(), s.z())));
            mobs.add(new Mob(
                    Looks.mobs(m.what().type()),
                    new Vec3(s.x() + 0.5, s.y(), s.z() + 0.5),
                    why(m.why()),
                    m.what().type() == null));
        }
        middle = bounds.getCenter();
        radius = (float) new Vec3(bounds.getXsize(), bounds.getYsize(), bounds.getZsize()).length() / 2;
    }

    private static Component why(nl.rickscreations.attunement.core.data.Text text) {
        return text == null ? null : Texts.of(text);
    }

    public void turn(double dx, double dy) {
        yaw = Mth.wrapDegrees(yaw + (float) dx * 1.2f);
        pitch = Mth.clamp(pitch + (float) dy * 1.2f, -85, 85);
        touched = Util.getMillis();
    }

    private static <T> T now(List<T> list, long time) {
        return list.isEmpty() ? null : list.get((int) (time / NEXT_LOOK % list.size()));
    }

    /** From blocks to pixels. */
    private Matrix4f camera() {
        float scale = Math.min(MAX_SCALE, Math.min(width, height) / 2f / radius);
        return new Matrix4f()
                .translate(width / 2f, height / 2f, 100)
                .scale(scale, -scale, scale)
                .rotate(rotation())
                .translate((float) -middle.x, (float) -middle.y, (float) -middle.z);
    }

    private Quaternionf rotation() {
        return Axis.XP.rotationDegrees(pitch).mul(Axis.YP.rotationDegrees(yaw));
    }

    /** Draws in the box from 0, 0 of the current pose. Never throws and leaves everything as it was. */
    public void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long time = Util.getMillis();
        if (time - touched > REST) yaw = Mth.wrapDegrees(yaw + (time - lastFrame) * 360f / FULL_TURN);
        lastFrame = time;
        g.flush();
        Matrix4f at = g.pose().last().pose();
        Vector3f from = at.transformPosition(0, 0, 0, new Vector3f()),
                to = at.transformPosition(width, height, 0, new Vector3f());
        g.enableScissor(Mth.floor(from.x), Mth.floor(from.y), Mth.ceil(to.x), Mth.ceil(to.y));
        try {
            drawAll(mc, at, time);
        } catch (RuntimeException | LinkageError e) {
            BlockPainter.restart();
            Attunement.LOG.debug("Could not draw a recipe scene this time", e);
        } finally {
            g.disableScissor();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            Lighting.setupFor3DItems();
        }
    }

    private void drawAll(Minecraft mc, Matrix4f at, long time) {
        Lighting.setupFor3DItems();
        SceneLevel level = new SceneLevel(mc.level);
        Map<BlockPos, Part> byPos = new HashMap<>();
        for (Part p : parts) {
            BlockState state = now(p.looks, time);
            if (state != null) level.blocks.put(p.pos, state);
            byPos.put(p.pos, p);
        }
        BlockState old = now(before, time), next = now(after, time);
        if (old != null) level.blocks.put(BlockPos.ZERO, old);
        level.settle();

        PoseStack pose = new PoseStack();
        pose.mulPose(new Matrix4f(at).mul(camera()));
        Quaternionf upright = rotation().conjugate();
        List<BlockPos> solid = new ArrayList<>(), ghosts = new ArrayList<>();
        for (BlockPos pos : level.blocks.keySet())
            if (!pos.equals(BlockPos.ZERO)) {
                Part p = byPos.get(pos);
                (p != null && p.any || hides(pos) ? ghosts : solid).add(pos);
            }
        for (BlockPos pos : solid) block(level, pos, level.getBlockState(pos), pose, 1, upright);
        centre(level, old, next, time, pose, upright);
        for (Mob m : mobs) mob(mc, m, time, pose, upright);
        BlockPainter.buffers().endBatch();
        // From back to front, or the one in front would hide the ones behind it.
        ghosts.sort(java.util.Comparator.comparingDouble(this::depth));
        for (BlockPos pos : ghosts) block(level, pos, level.getBlockState(pos), pose, BEHIND, upright);
        BlockPainter.buffers().endBatch();
        // Cells that must stay empty.
        for (Part p : parts)
            if (level.getBlockState(p.pos).isAir()) outline(pose, new AABB(p.pos).deflate(0.05), 0x808080, 0.5f, 0.02f);
        BlockPainter.buffers().endBatch();
    }

    private static void block(
            SceneLevel level, BlockPos pos, BlockState state, PoseStack pose, float alpha, Quaternionf upright) {
        pose.pushPose();
        pose.translate(pos.getX(), pos.getY(), pos.getZ());
        BlockPainter.draw(level, pos, state, pose, alpha, upright);
        pose.popPose();
    }

    /** First what you place, then what it becomes, with a short fade between them. */
    private void centre(
            SceneLevel level, BlockState old, BlockState next, long time, PoseStack pose, Quaternionf upright) {
        int at = (int) (time % (2 * BEFORE_AFTER));
        boolean second = at >= BEFORE_AFTER;
        float fade = Math.min(1, (at % BEFORE_AFTER) / (float) FADE);
        BlockState shown = second ? next : old, was = second ? old : next;
        if (shown == null || next == null) {
            shown = old;
            was = null;
        }
        if (shown == null) return;
        if (fade < 1 && was != null) block(level, BlockPos.ZERO, was, pose, 1, upright);
        BlockPainter.buffers().endBatch();
        pose.pushPose();
        float size = fade < 1 ? 1.004f : 1;
        pose.translate(0.5, 0.5, 0.5);
        pose.scale(size, size, size);
        pose.translate(-0.5, -0.5, -0.5);
        BlockPainter.draw(level, BlockPos.ZERO, shown, pose, was == null ? 1 : fade, upright);
        pose.popPose();
    }

    private void mob(Minecraft mc, Mob m, long time, PoseStack pose, Quaternionf upright) {
        EntityType<?> type = now(m.types, time);
        if (type == null || BROKEN_MOBS.contains(type)) return;
        var renderer = mc.getEntityRenderDispatcher();
        try {
            Entity mob = mobEntities.computeIfAbsent(type, t -> t.create(mc.level));
            if (mob == null) return;
            float size = Math.min(1, 1.6f / Math.max(mob.getBbHeight(), mob.getBbWidth()));
            pose.pushPose();
            pose.translate(m.at.x, m.at.y, m.at.z);
            pose.scale(size, size, size);
            // They look at the charging block.
            pose.mulPose(Axis.YP.rotationDegrees((float) Math.toDegrees(Math.atan2(0.5 - m.at.x, 0.5 - m.at.z))));
            renderer.setRenderShadow(false);
            renderer.overrideCameraOrientation(upright);
            RenderSystem.runAsFancy(
                    () -> renderer.render(mob, 0, 0, 0, 0, 1, pose, BlockPainter.buffers(), LightTexture.FULL_BRIGHT));
            pose.popPose();
        } catch (RuntimeException | LinkageError e) {
            BROKEN_MOBS.add(type);
            Attunement.LOG.warn("Cannot show {} in a recipe scene", EntityType.getKey(type), e);
            throw e;
        } finally {
            renderer.setRenderShadow(true);
        }
    }

    /** Larger is closer to the viewer. */
    private float depth(BlockPos pos) {
        return seen(pos).z;
    }

    private Vector3f seen(BlockPos pos) {
        return rotation().transform(new Vector3f(pos.getX(), pos.getY(), pos.getZ()));
    }

    /** True when a block is in front of the charging block. */
    private boolean hides(BlockPos pos) {
        Vector3f v = seen(pos);
        return v.z > 0.3f && v.x * v.x + v.y * v.y < 0.95f;
    }

    /** Twelve thin bars. */
    private static void outline(PoseStack pose, AABB b, int color, float alpha, float thick) {
        VertexConsumer c = BlockPainter.buffers().getBuffer(RenderType.debugQuads());
        double[] x = {b.minX, b.maxX}, y = {b.minY, b.maxY}, z = {b.minZ, b.maxZ};
        for (int i = 0; i < 2; i++)
            for (int j = 0; j < 2; j++) {
                bar(pose, c, new AABB(b.minX, y[i], z[j], b.maxX, y[i], z[j]).inflate(thick / 2), color, alpha);
                bar(pose, c, new AABB(x[i], b.minY, z[j], x[i], b.maxY, z[j]).inflate(thick / 2), color, alpha);
                bar(pose, c, new AABB(x[i], y[j], b.minZ, x[i], y[j], b.maxZ).inflate(thick / 2), color, alpha);
            }
    }

    private static void bar(PoseStack pose, VertexConsumer c, AABB b, int color, float alpha) {
        float[] x = {(float) b.minX, (float) b.maxX},
                y = {(float) b.minY, (float) b.maxY},
                z = {(float) b.minZ, (float) b.maxZ};
        int argb = Math.round(alpha * 255) << 24 | color;
        int[][] ring = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (int side = 0; side < 2; side++)
            for (int[] r : ring)
                c.addVertex(pose.last(), x[side], y[r[0]], z[r[1]]).setColor(argb);
        for (int side = 0; side < 2; side++)
            for (int[] r : ring)
                c.addVertex(pose.last(), x[r[0]], y[side], z[r[1]]).setColor(argb);
        for (int side = 0; side < 2; side++)
            for (int[] r : ring)
                c.addVertex(pose.last(), x[r[0]], y[r[1]], z[side]).setColor(argb);
    }

    /** What to say about the block or mob at a pixel. Empty when there is nothing. */
    public List<Component> tooltip(double mouseX, double mouseY) {
        long time = Util.getMillis();
        Matrix4f back = camera().invert();
        Vector3f near = back.transformPosition((float) mouseX, (float) mouseY, 2000, new Vector3f()),
                far = back.transformPosition((float) mouseX, (float) mouseY, -2000, new Vector3f());
        Vec3 from = new Vec3(near), to = new Vec3(far);
        BlockState old = now(before, time), next = now(after, time);
        if (old != null && new AABB(0, 0, 0, 1, 1, 1).clip(from, to).isPresent() && !covered(from, to))
            return next == null
                    ? List.of(old.getBlock().getName(), Component.translatable("attunement.scene.centre"))
                    : List.of(
                            Component.translatable("attunement.scene.turns", Looks.name(old), Looks.name(next)),
                            Component.translatable("attunement.scene.centre"));
        Hit best = null;
        for (Part p : parts) {
            BlockState state = now(p.looks, time);
            double d = distance(new AABB(p.pos), state, from, to);
            if (d < 0 || best != null && best.distance <= d) continue;
            Component name = p.any
                    ? Component.translatable("attunement.scene.any_block")
                    : state == null ? Component.translatable("attunement.scene.unknown") : Looks.name(state);
            best = new Hit(name, p.why, d);
        }
        for (Mob m : mobs) {
            EntityType<?> type = now(m.types, time);
            var hit = new AABB(m.at.x - 0.5, m.at.y, m.at.z - 0.5, m.at.x + 0.5, m.at.y + 1.5, m.at.z + 0.5)
                    .clip(from, to);
            if (type == null || hit.isEmpty()) continue;
            double d = hit.get().distanceTo(from);
            if (best == null || d < best.distance)
                best = new Hit(
                        m.any ? Component.translatable("attunement.scene.any_mob") : type.getDescription(), m.why, d);
        }
        if (best == null) return List.of();
        List<Component> lines = new ArrayList<>(List.of(best.name));
        if (best.why != null) lines.add(best.why.copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        return lines;
    }

    /** Blocks in front that are not see-through come first. */
    private boolean covered(Vec3 from, Vec3 to) {
        double centre = new AABB(0, 0, 0, 1, 1, 1).clip(from, to).orElseThrow().distanceTo(from);
        for (Part p : parts) {
            if (p.any || hides(p.pos)) continue;
            var hit = new AABB(p.pos).clip(from, to);
            if (hit.isPresent() && hit.get().distanceTo(from) < centre) return true;
        }
        return false;
    }

    /** Uses the real shape for slabs and the like. */
    private static double distance(AABB cell, BlockState state, Vec3 from, Vec3 to) {
        AABB box = cell;
        try {
            VoxelShape shape = state == null
                    ? null
                    : state.getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (shape != null && !shape.isEmpty()) box = shape.bounds().move(cell.minX, cell.minY, cell.minZ);
        } catch (RuntimeException e) {
            // Some shapes need a real world. The whole cell is close enough.
        }
        Vec3 hit = box.clip(from, to).orElse(null);
        return hit == null ? -1 : hit.distanceTo(from);
    }
}
