package nl.rickscreations.attunement.client.effect;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import nl.rickscreations.attunement.client.ChargingBlock;
import nl.rickscreations.attunement.client.ClientRules;
import nl.rickscreations.attunement.config.ClientConfig;
import nl.rickscreations.attunement.core.look.Effects;
import nl.rickscreations.attunement.core.rule.Booster;
import nl.rickscreations.attunement.world.States;

/** Particles that fly from boosters to the block they help. */
public final class BoosterStream {
    private BoosterStream() {}

    /** Where the boosters of a block are, and which. */
    public record Source(BlockPos pos, Booster booster) {}

    private static List<Source> sources(ClientLevel level, ChargingBlock s) {
        if (s.rule == null) return List.of();
        List<Booster> l = ClientRules.book().boosters(s.rule);
        if (l.isEmpty()) return List.of();
        int far = 1;
        for (Booster b : l) far = Math.max(far, b.distance);
        List<Source> out = new ArrayList<>();
        int[] n = new int[l.size()];
        for (int x = -far; x <= far; x++)
            for (int y = -far; y <= far; y++)
                for (int z = -far; z <= far; z++) {
                    BlockPos p = s.pos.offset(x, y, z);
                    var state = level.getBlockState(p);
                    if (state.isAir()) continue;
                    for (int i = 0; i < l.size(); i++) {
                        Booster b = l.get(i);
                        if (n[i] < b.max
                                && b.reaches(x, y, z)
                                && b.block.test(States.ref(state), States::blockHasTag)) {
                            n[i]++;
                            out.add(new Source(p, b));
                        }
                    }
                }
        return out;
    }

    /** A thin stream from every booster to the block it helps. */
    public static void tick(ClientLevel level, ChargingBlock s, long now) {
        double much = ClientConfig.BOOSTER_PARTICLES.get();
        if (much <= 0 || s.rate <= 0 || !ChargeParticles.budgetLeft() || !ChargeParticles.near(s)) return;
        if (now >= s.lookAgain) {
            s.sources = sources(level, s);
            s.lookAgain = now + 20 + level.random.nextInt(10);
        }
        RandomSource r = level.random;
        for (Source x : s.sources) {
            Effects.Particles fx = x.booster.particles;
            if (fx.options() == null) continue;
            for (int i = ChargeParticles.amount(fx.rate() * much * 0.25, r); i > 0 && ChargeParticles.takeOne(); i--) {
                Vec3
                        to =
                                Vec3.atCenterOf(s.pos)
                                        .add(
                                                r.nextDouble() * 0.8 - 0.4,
                                                r.nextDouble() * 0.6,
                                                r.nextDouble() * 0.8 - 0.4),
                        from =
                                Vec3.atCenterOf(x.pos)
                                        .add(
                                                r.nextDouble() * 0.6 - 0.3,
                                                r.nextDouble() * 0.6 - 0.3,
                                                r.nextDouble() * 0.6 - 0.3);
                ParticleOptions type =
                        ChargeParticles.read(level, fx.options(), "Booster " + x.booster.id, ParticleTypes.ENCHANT);
                Vec3 d = from.subtract(to);
                // Enchanting glyphs start at the offset and fly to the position. Others just get a push.
                if (type.getType() == ParticleTypes.ENCHANT)
                    level.addParticle(type, to.x, to.y + 0.6, to.z, d.x, d.y - 0.6, d.z);
                else
                    level.addParticle(
                            type,
                            from.x,
                            from.y,
                            from.z,
                            -d.x * 0.08 * fx.speed(),
                            -d.y * 0.08 * fx.speed(),
                            -d.z * 0.08 * fx.speed());
            }
        }
    }
}
