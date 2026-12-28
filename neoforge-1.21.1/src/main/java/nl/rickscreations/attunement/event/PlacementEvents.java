package nl.rickscreations.attunement.event;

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

    /** Set by a mixin while an item places a block: the event itself does not say which face was clicked. */
    private static BlockPos lastPos;

    private static Direction lastFace;

    public static void placing(BlockPos pos, Direction face) {
        lastPos = pos.immutable();
        lastFace = face;
    }

    /** Before something is placed in a way that has no event. */
    public static void expect() {
        lastPos = null;
    }

    /** After it. Does nothing when nothing was placed. */
    public static void placedWithoutEvent(ServerLevel level, Player by) {
        if (lastPos != null)
            placed(level, lastPos, level.getBlockState(lastPos.relative(lastFace.getOpposite())), by, false);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void placed(BlockEvent.EntityPlaceEvent e) {
        if (!Permission.isAsking() && e.getLevel() instanceof ServerLevel level)
            placed(level, e.getPos(), e.getPlacedAgainst(), e.getEntity(), isAhead(level, e));
    }

    /** Building tools ask first and place after that: then nothing has changed yet. */
    private static boolean isAhead(ServerLevel level, BlockEvent.EntityPlaceEvent e) {
        BlockState now = level.getBlockState(e.getPos());
        return now.canBeReplaced() && now == e.getBlockSnapshot().getState();
    }

    private static void placed(ServerLevel level, BlockPos pos, BlockState against, Entity by, boolean ahead) {
        Dir face = pos.equals(lastPos) && lastFace != null ? Dir.byId(lastFace.getName()) : null;
        lastPos = null;
        boolean player = by instanceof Player && !(by instanceof FakePlayer), fake = by instanceof FakePlayer;
        Placement.Source s = player || CommonConfig.MACHINES_ARE_PLAYERS.get()
                ? Placement.Source.PLAYER
                : fake ? Placement.Source.FAKE_PLAYER : Placement.Source.MACHINE;
        Placement placement = new Placement(
                s,
                face,
                face == null ? null : States.ref(against),
                by instanceof Player p ? p.getUUID().toString() : null,
                by != null && by.isShiftKeyDown());
        if (ahead) LevelCharges.of(level).announcedBy(pos, placement);
        else LevelCharges.of(level).placedBy(pos, placement);
    }
}
