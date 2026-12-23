package nl.rickscreations.attunement.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import nl.rickscreations.attunement.core.charge.Charge;
import nl.rickscreations.attunement.core.charge.Placement;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.event.Permission;
import nl.rickscreations.attunement.rules.RuleStore;
import nl.rickscreations.attunement.world.States;

/** Passes a rule on to matching blocks nearby that nobody placed. Only for rules that are meant for those. */
final class Spread {
    private Spread() {}

    static void from(BlockHost host, int radius, int max, int generations) {
        Charge c = host.charge;
        Rule rule = c == null ? null : RuleStore.book().get(c.rule);
        int left = c == null ? 0 : (c.generations < 0 ? generations : c.generations) - 1;
        if (rule == null || rule.playerPlacedOnly || left < 0) return;
        for (BlockPos pos : candidates(host, rule, radius)) {
            if (max <= 0) return;
            if (Permission.mayChange(host.level, pos, c.placement)
                    && host.charges.track(pos, spreadTo(host, c, pos), rule.id, left)) max--;
        }
    }

    private static List<BlockPos> candidates(BlockHost host, Rule rule, int radius) {
        ServerLevel level = host.level;
        List<BlockPos> spots = new ArrayList<>();
        for (BlockPos p : BlockPos.withinManhattan(host.pos, radius, radius, radius)) {
            if (p.equals(host.pos) || !level.isLoaded(p) || host.charges.get(p) != null) continue;
            if (rule.input.test(States.ref(level.getBlockState(p)), host)) spots.add(p.immutable());
        }
        Collections.shuffle(spots, new java.util.Random(level.random.nextLong()));
        return spots;
    }

    private static Placement spreadTo(BlockHost host, Charge c, BlockPos to) {
        BlockPos d = to.subtract(host.pos);
        Direction side = Direction.getNearest(d.getX(), d.getY(), d.getZ());
        return new Placement(
                c.placement.source(),
                Dir.byId(side.getName()),
                States.ref(host.level.getBlockState(host.pos)),
                c.placement.player(),
                false);
    }
}
