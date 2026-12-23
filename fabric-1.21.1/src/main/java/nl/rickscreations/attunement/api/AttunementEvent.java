package nl.rickscreations.attunement.api;

import java.util.UUID;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Callbacks on the server. */
public final class AttunementEvent {
    private AttunementEvent() {}

    /** A block is about to start charging. When one of them says no it waits, and asks again a second later. */
    public static final Event<Start> START =
            EventFactory.createArrayBacked(Start.class, all -> (level, pos, rule, player) -> {
                for (Start s : all) if (!s.mayStart(level, pos, rule, player)) return false;
                return true;
            });

    /** A block was just replaced by its result. */
    public static final Event<Finish> FINISH =
            EventFactory.createArrayBacked(Finish.class, all -> (level, pos, rule, player, result) -> {
                for (Finish f : all) f.finished(level, pos, rule, player, result);
            });

    @FunctionalInterface
    public interface Start {
        /** @param player who placed the block, or null */
        boolean mayStart(ServerLevel level, BlockPos pos, String rule, UUID player);
    }

    @FunctionalInterface
    public interface Finish {
        /** @param player who placed the block, or null */
        void finished(ServerLevel level, BlockPos pos, String rule, UUID player, BlockState result);
    }
}
