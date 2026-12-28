package nl.rickscreations.attunement.loader;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** What happened to a block. Has the shape of the events of other loaders, so the code that listens is the same. */
public abstract class BlockEvent {
    private final Level level;
    private final BlockPos pos;

    private BlockEvent(Level level, BlockPos pos) {
        this.level = level;
        this.pos = pos;
    }

    public Level getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    /** A player, real or not, is about to break a block. */
    public static final class BreakEvent extends BlockEvent {
        private final Player player;
        private boolean canceled;

        public BreakEvent(Level level, BlockPos pos, Player player) {
            super(level, pos);
            this.player = player;
        }

        public Player getPlayer() {
            return player;
        }

        public void setCanceled(boolean canceled) {
            this.canceled = canceled;
        }

        public boolean isCanceled() {
            return canceled;
        }
    }

    /** An item placed or changed a block. */
    public static final class EntityPlaceEvent extends BlockEvent {
        private final BlockState against;
        private final Entity entity;

        public EntityPlaceEvent(Level level, BlockPos pos, BlockState against, Entity entity) {
            super(level, pos);
            this.against = against;
            this.entity = entity;
        }

        public BlockState getPlacedAgainst() {
            return against;
        }

        /** Null for a machine. */
        public Entity getEntity() {
            return entity;
        }

        /** What stood there before is not known: here the event always comes after the block. */
        public Snapshot getBlockSnapshot() {
            return new Snapshot(null);
        }

        public record Snapshot(BlockState getState) {}
    }
}
