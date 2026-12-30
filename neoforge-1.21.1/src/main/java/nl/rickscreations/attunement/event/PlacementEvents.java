package nl.rickscreations.attunement.event;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.config.CommonConfig;
import nl.rickscreations.attunement.core.charge.Placement;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.engine.LevelCharges;
import nl.rickscreations.attunement.world.States;

/** Tells the engine who placed a block, and against what. */
@EventBusSubscriber(modid = Attunement.ID)
public final class PlacementEvents {
    private PlacementEvents() {}

    /**
     * What items placed since the last tick of a level. The event does not say against which side a block was placed, and it leaves out blocks
     * that were placed while another one was.
     */
    private static final List<ByItem> BY_ITEM = new ArrayList<>();

    /** `told` when the engine already knows, or when nobody is known to have placed it. */
    private record ByItem(ServerLevel level, BlockPos pos, Direction face, BlockState state, Player by, boolean told) {}

    /**
     * An item placed a block. Most of the time the event follows. It does not when a machine or the game uses the item
     * itself, without its stack: formation planes of Applied Energistics 2 do, and so do lily pads.
     */
    public static void placedByItem(ServerLevel level, BlockPos pos, Direction face, Player by) {
        boolean now = by != null && !eventFollows(level);
        // Also when it is told now, for a tool that sends the event itself after this.
        BY_ITEM.add(new ByItem(level, pos.immutable(), face, level.getBlockState(pos), by, now || by == null));
        if (now) placed(level, pos, face, by, false);
    }

    /** Every tick, and when the server stops: the list would keep its levels and players in memory. */
    static void forgetAll() {
        BY_ITEM.clear();
        ItemPlacing.forgetAll();
    }

    /** A block placer of another mod put a block on top of what is below it, without an item that places it. */
    public static void placedByPlacer(ServerLevel level, BlockPos pos) {
        placedByItem(level, pos, Direction.UP, FakePlayerFactory.getMinecraft(level));
    }

    /** While a stack is used, the loader collects what changes and tells it afterwards. */
    private static boolean eventFollows(ServerLevel level) {
        return level.captureBlockSnapshots;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void placed(BlockEvent.EntityPlaceEvent e) {
        if (Permission.isAsking() || !(e.getLevel() instanceof ServerLevel level)) return;
        List<ByItem> all = List.copyOf(BY_ITEM);
        BY_ITEM.clear();
        Direction face = null;
        for (ByItem i : all) {
            if (i.level == level && i.pos.equals(e.getPos())) face = i.face;
            else if (!i.told && i.level.getBlockState(i.pos) == i.state) placed(i.level, i.pos, i.face, i.by, false);
        }
        placed(level, e.getPos(), face, e.getEntity(), isAhead(level, e));
    }

    /** Building tools ask first and place after that: then nothing has changed yet. */
    private static boolean isAhead(ServerLevel level, BlockEvent.EntityPlaceEvent e) {
        BlockState now = level.getBlockState(e.getPos());
        return now.canBeReplaced() && now == e.getBlockSnapshot().getState();
    }

    private static void placed(ServerLevel level, BlockPos pos, Direction side, Entity by, boolean ahead) {
        boolean player = by instanceof Player && !(by instanceof FakePlayer), fake = by instanceof FakePlayer;
        Placement.Source s = player || CommonConfig.MACHINES_ARE_PLAYERS.get()
                ? Placement.Source.PLAYER
                : fake ? Placement.Source.FAKE_PLAYER : Placement.Source.MACHINE;
        Placement placement = new Placement(
                s,
                side == null ? null : Dir.byId(side.getName()),
                side == null ? null : States.ref(level.getBlockState(pos.relative(side.getOpposite()))),
                by instanceof Player p ? p.getUUID().toString() : null,
                by != null && by.isShiftKeyDown());
        if (ahead) LevelCharges.of(level).announcedBy(pos, placement);
        else LevelCharges.of(level).placedBy(pos, placement);
    }
}
