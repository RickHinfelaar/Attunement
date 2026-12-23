package nl.rickscreations.attunement.client.effect;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.client.ChargingBlock;
import nl.rickscreations.attunement.client.render.BlockMesh;
import nl.rickscreations.attunement.config.ClientConfig;
import nl.rickscreations.attunement.core.look.Effects;
import nl.rickscreations.attunement.core.look.Reveal;

/** Chips and glints along the moving edge, and a puff at the end. */
public final class ChargeParticles {
    private static final Map<JsonObject, Optional<ParticleOptions>> PARSED = new HashMap<>();
    /** What is left of this tick's allowance. */
    private static int left;

    private ChargeParticles() {}

    public static void clear() {
        PARSED.clear();
    }

    static boolean budgetLeft() {
        return left > 0;
    }

    static boolean takeOne() {
        return left-- > 0;
    }

    public static void newTick() {
        left = ClientConfig.MAX_PARTICLES.getAsInt();
    }

    static ParticleOptions read(ClientLevel level, JsonObject o, String who, ParticleOptions fallback) {
        return PARSED.computeIfAbsent(
                        o,
                        x -> ParticleTypes.CODEC
                                .parse(level.registryAccess().createSerializationContext(JsonOps.INSTANCE), x)
                                .resultOrPartial(m -> Attunement.LOG.warn(
                                        "{} has particles that cannot be read, using the default: {}", who, m)))
                .orElse(fallback);
    }

    /** Null for chips of the block it is turning into, as if they settle on it. */
    private static ParticleOptions chip(ClientLevel level, ChargingBlock s, Effects e) {
        return e.particles().options() == null
                ? null
                : read(level, e.particles().options(), "Rule " + s.ruleId, blockChip(s));
    }

    private static ParticleOptions blockChip(ChargingBlock s) {
        return s.to.isAir() ? ParticleTypes.POOF : new BlockParticleOption(ParticleTypes.BLOCK, s.to).setPos(s.pos);
    }

    private static ParticleOptions glint(ClientLevel level, ChargingBlock s, Effects e) {
        return e.particles().glint() == null
                ? ParticleTypes.WAX_OFF
                : read(level, e.particles().glint(), "Rule " + s.ruleId, ParticleTypes.WAX_OFF);
    }

    /** A random spot on the outside of the block. */
    private static float[] spot(RandomSource r, AABB b) {
        float x = (float) Mth.lerp(r.nextDouble(), b.minX, b.maxX),
                y = (float) Mth.lerp(r.nextDouble(), b.minY, b.maxY),
                z = (float) Mth.lerp(r.nextDouble(), b.minZ, b.maxZ);
        switch (r.nextInt(6)) {
            case 0 -> x = (float) b.minX;
            case 1 -> x = (float) b.maxX;
            case 2 -> y = (float) b.minY;
            case 3 -> y = (float) b.maxY;
            case 4 -> z = (float) b.minZ;
            default -> z = (float) b.maxZ;
        }
        return new float[] {x, y, z};
    }

    private static AABB bounds(ClientLevel level, ChargingBlock s) {
        VoxelShape v = level.getBlockState(s.pos).getShape(level, s.pos);
        return v.isEmpty() ? new AABB(0, 0, 0, 1, 1, 1) : v.bounds();
    }

    static boolean near(ChargingBlock s) {
        double d = ClientConfig.PARTICLE_DISTANCE.get();
        return s.pos.distToCenterSqr(
                        Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())
                <= d * d;
    }

    static int amount(double want, RandomSource r) {
        return (int) want + (r.nextDouble() < want % 1 ? 1 : 0);
    }

    /** @param out how far outside the surface, for the default spread */
    private static void add(
            ClientLevel level,
            ChargingBlock s,
            ParticleOptions type,
            float[] at,
            double out,
            double spread,
            double vx,
            double vy,
            double vz) {
        if (!takeOne()) return;
        double f = 1 + out * spread;
        Vec3 p = Vec3.atLowerCornerOf(s.pos)
                .add(0.5 + (at[0] - 0.5) * f, 0.5 + (at[1] - 0.5) * f, 0.5 + (at[2] - 0.5) * f);
        BlockMesh.Chip chip = type != null || s.mesh == null ? null : s.mesh.chip(level.random);
        if (chip != null) ChipParticle.add(level, p, new Vec3(vx, vy, vz), s, chip);
        else level.addParticle(type == null ? blockChip(s) : type, p.x, p.y, p.z, vx, vy, vz);
    }

    public static void tick(ClientLevel level, ChargingBlock s, Effects e, long now) {
        Effects.Particles fx = e.particles();
        double rate = fx.rate() * ClientConfig.PARTICLES.get(), glints = fx.glints() * ClientConfig.GLINTS.get();
        if (s.rate <= 0 || rate <= 0 && glints <= 0 || left <= 0 || !near(s)) return;
        float p = s.shown(now);
        // Few at the start, more towards the end.
        double grow = 0.35 + 1.1 * p;
        RandomSource r = level.random;
        int chips = amount(rate * grow * 0.85, r), sparks = amount(glints * grow * 0.15, r);
        if (chips + sparks == 0) return;
        AABB b = bounds(level, s);
        Reveal style = Reveal.get(e.style());
        boolean edge = !e.style().equals("fade") && !e.style().equals("none");
        for (int i = 0; i < chips + sparks; i++) {
            float[] at = spot(r, b);
            // Try a few times to land on the moving edge.
            for (int t = 0;
                    edge
                            && t < 12
                            && Math.abs(style.threshold(
                                                    Mth.clamp(at[0], 0.001f, 0.999f),
                                                    Mth.clamp(at[1], 0.001f, 0.999f),
                                                    Mth.clamp(at[2], 0.001f, 0.999f),
                                                    s.from,
                                                    s.seed)
                                            - p)
                                    > 0.07f;
                    t++) at = spot(r, b);
            Vec3 d = new Vec3(at[0] - 0.5, at[1] - 0.5, at[2] - 0.5).scale(0.03 * fx.speed());
            add(
                    level,
                    s,
                    i < chips ? chip(level, s, e) : glint(level, s, e),
                    at,
                    0.08,
                    fx.spread(),
                    d.x,
                    d.y + 0.01 * fx.speed(),
                    d.z);
        }
    }

    public static void burst(ClientLevel level, ChargingBlock s) {
        if (!near(s)) return;
        Effects e = s.effects(level.getGameTime());
        Effects.Particles fx = e.particles();
        RandomSource r = level.random;
        int chips = amount(fx.burst() * ClientConfig.BURST.get(), r),
                sparks = chips == 0 ? 0 : amount(fx.glints() * ClientConfig.GLINTS.get() * 4, r);
        AABB b = bounds(level, s);
        for (int i = 0; i < chips + sparks; i++) {
            float[] at = spot(r, b);
            double v = 0.2 * fx.speed();
            add(
                    level,
                    s,
                    i < chips ? chip(level, s, e) : glint(level, s, e),
                    at,
                    0.12,
                    fx.spread(),
                    (at[0] - 0.5) * v,
                    (at[1] - 0.5) * v + 0.03,
                    (at[2] - 0.5) * v);
        }
    }
}
