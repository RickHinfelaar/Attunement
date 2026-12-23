package nl.rickscreations.attunement.api;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/** Fired on the Forge event bus, on the server. */
public abstract class AttunementEvent extends Event {
    private final ServerLevel level;
    private final BlockPos pos;
    private final String rule;
    private final UUID player;

    protected AttunementEvent(ServerLevel level, BlockPos pos, String rule, UUID player) {
        this.level = level;
        this.pos = pos;
        this.rule = rule;
        this.player = player;
    }

    public ServerLevel getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    public String getRule() {
        return rule;
    }
    /** Who placed the block, or null. */
    public UUID getPlayer() {
        return player;
    }

    /** A block is about to start charging. When cancelled it waits, and asks again a second later. */
    @Cancelable
    public static final class Start extends AttunementEvent {
        public Start(ServerLevel level, BlockPos pos, String rule, UUID player) {
            super(level, pos, rule, player);
        }
    }

    /** A block was just replaced by its result. "getResult" already means something else for Forge events. */
    public static final class Finish extends AttunementEvent {
        private final BlockState result;

        public Finish(ServerLevel level, BlockPos pos, String rule, UUID player, BlockState result) {
            super(level, pos, rule, player);
            this.result = result;
        }

        public BlockState getResultState() {
            return result;
        }
    }
}
