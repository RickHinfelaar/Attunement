package nl.rickscreations.attunement.api;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import nl.rickscreations.attunement.core.charge.Charge;
import nl.rickscreations.attunement.core.charge.Placement;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.engine.LevelCharges;
import nl.rickscreations.attunement.world.States;

/** For other mods. Call it on the server thread. */
public final class AttunementApi {
    private AttunementApi() {}

    /** Progress from 0 to 1, or -1 when the block is not charging. */
    public static double progress(ServerLevel level, BlockPos pos) {
        LevelCharges l = LevelCharges.of(level);
        Charge c = l.get(pos);
        return c == null || c.rule == null || c.phase != Charge.Phase.CHARGING
                ? -1
                : c.progressAt(level.getGameTime(), l.speed()) / c.total;
    }

    /** The id of the rule that is changing this block, or null. */
    public static String rule(ServerLevel level, BlockPos pos) {
        Charge c = LevelCharges.of(level).get(pos);
        return c == null ? null : c.rule;
    }

    /** Starts a block as if this player placed it on top of the block below. Returns false when no rule can apply. */
    public static boolean start(ServerLevel level, BlockPos pos, UUID player) {
        LevelCharges.of(level)
                .placedBy(
                        pos,
                        new Placement(
                                Placement.Source.PLAYER,
                                Dir.UP,
                                States.ref(level.getBlockState(pos.below())),
                                player == null ? null : player.toString(),
                                false));
        return LevelCharges.of(level).get(pos) != null;
    }

    /** Stops the change. The block stays as it looks now. */
    public static void stop(ServerLevel level, BlockPos pos) {
        LevelCharges.of(level).forget(pos);
    }
}
