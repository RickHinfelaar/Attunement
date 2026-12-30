package nl.rickscreations.attunement.event;

import java.util.ArrayDeque;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;

/** Follows items while they place a block. Placing one can place another one before the first is done. */
public final class ItemPlacing {
    private static final ArrayDeque<ItemPlacing> BUSY = new ArrayDeque<>();

    private final BlockPlaceContext asked;
    /** Where the block really goes, and against which side. Scaffolding moves on from where was clicked. */
    private BlockPlaceContext real;

    private ItemPlacing(BlockPlaceContext asked) {
        this.asked = asked;
    }

    public static void start(BlockPlaceContext asked) {
        if (onServer(asked)) BUSY.push(new ItemPlacing(asked));
    }

    /** What is left was broken off by an error in another mod. */
    static void forgetAll() {
        BUSY.clear();
    }

    public static void placing(BlockPlaceContext real) {
        if (onServer(real) && !BUSY.isEmpty()) BUSY.peek().real = real;
    }

    public static void end(BlockPlaceContext asked, boolean placed) {
        if (!onServer(asked)) return;
        ItemPlacing p;
        do p = BUSY.poll();
        while (p != null && p.asked != asked);
        if (placed && p != null && p.real != null)
            PlacementEvents.placedByItem(
                    (ServerLevel) asked.getLevel(),
                    p.real.getClickedPos(),
                    p.real.getClickedFace(),
                    p.real.getPlayer());
    }

    private static boolean onServer(BlockPlaceContext context) {
        return context.getLevel() instanceof ServerLevel level
                && level.getServer().isSameThread();
    }
}
