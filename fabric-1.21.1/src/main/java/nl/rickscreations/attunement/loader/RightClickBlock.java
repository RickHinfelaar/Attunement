package nl.rickscreations.attunement.loader;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** A player used an item on a block. */
public final class RightClickBlock {
    private final Player player;
    private final Level level;
    private final InteractionHand hand;
    private final BlockPos pos;
    private boolean canceled;

    public RightClickBlock(Player player, Level level, InteractionHand hand, BlockPos pos) {
        this.player = player;
        this.level = level;
        this.hand = hand;
        this.pos = pos;
    }

    public Player getEntity() {
        return player;
    }

    public Level getLevel() {
        return level;
    }

    public InteractionHand getHand() {
        return hand;
    }

    public BlockPos getPos() {
        return pos;
    }

    public ItemStack getItemStack() {
        return player.getItemInHand(hand);
    }

    public void setCanceled(boolean canceled) {
        this.canceled = canceled;
    }

    public boolean isCanceled() {
        return canceled;
    }
}
