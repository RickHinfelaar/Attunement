package nl.rickscreations.attunement.client;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import nl.rickscreations.attunement.client.effect.BoosterStream;
import nl.rickscreations.attunement.client.render.BlockMesh;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.core.look.Effects;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.net.Net;

/** One block that is changing, as this client sees it. */
public final class ChargingBlock {
    public final BlockPos pos;
    public final String ruleId;
    public final Rule rule;
    /** The block being replaced and what it turns into. */
    public final BlockState old, to;

    public final Dir from;
    public final float total, rate, start;
    public final boolean reverting;
    public final long since;
    public long finished = -1;
    /** The old block is left out of the chunk mesh and drawn by the overlay. */
    public volatile boolean hidden;

    public BlockMesh mesh;
    public long nextSound, lookAgain;
    public List<BoosterStream.Source> sources = List.of();
    public int seed;

    public ChargingBlock(Net.ChargeData d, BlockState old, long now) {
        pos = d.pos();
        ruleId = d.rule();
        rule = ClientRules.get(d.rule());
        this.old = old;
        to = Block.stateById(d.state());
        from = Dir.values()[d.from()];
        total = d.total();
        rate = d.rate();
        start = d.progress();
        reverting = d.reverting();
        since = now;
        seed = Long.hashCode(pos.asLong() * 31);
    }

    /** All times are in game ticks. They are doubles, because a float cannot count single ticks in an old world. */
    public float raw(double time) {
        return finished >= 0 ? 1 : (float) Math.max(0, Math.min(1, (start + rate * (time - since)) / total));
    }

    public double eased(double time) {
        return rule == null || reverting ? raw(time) : finished >= 0 ? 1 : rule.easing.apply(raw(time));
    }

    /** How far the visible block has changed. With stages this restarts at every new block. */
    public float shown(double time) {
        double e = eased(time);
        if (rule == null || reverting || finished >= 0) return (float) e;
        double[] s = rule.segment(e);
        return (float) ((e - s[0]) / (s[1] - s[0]));
    }

    public Effects effects(double time) {
        return rule == null ? Effects.DEFAULT : rule.effectsAt(eased(time));
    }
}
