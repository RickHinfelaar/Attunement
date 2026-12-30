package nl.rickscreations.attunement.event;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import nl.rickscreations.attunement.loader.BlockEvent;

/** Follows an item while it is used on a block, because Fabric does not tell what was placed. */
public final class ItemUse {
    /** The item that is being used now, or null. */
    private static ItemUse now;

    private final ServerLevel level;
    /** The first block that changed: of a door or a bed that is the part that was placed. */
    private BlockPos first;

    private ItemUse(ServerLevel level) {
        this.level = level;
    }

    public static InteractionResult watch(UseOnContext context, Supplier<InteractionResult> use) {
        if (!(context.getLevel() instanceof ServerLevel level)
                || !level.getServer().isSameThread()) return use.get();
        ItemUse before = now, mine = new ItemUse(level);
        Direction face = context.getClickedFace();
        now = mine;
        InteractionResult result;
        try {
            result = use.get();
        } finally {
            now = before;
        }
        if (result.consumesAction() && mine.first != null)
            PlacementEvents.placed(new BlockEvent.EntityPlaceEvent(
                    level,
                    mine.first,
                    level.getBlockState(mine.first.relative(face.getOpposite())),
                    context.getPlayer()));
        return result;
    }

    /** Then the event follows when the item is done. */
    static boolean isWatching() {
        return now != null;
    }

    /** Every block that is about to change comes through here. */
    public static void changing(ServerLevel level, BlockPos pos) {
        if (now != null && now.level == level && now.first == null) now.first = pos.immutable();
    }
}
