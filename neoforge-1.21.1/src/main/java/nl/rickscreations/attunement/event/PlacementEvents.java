package nl.rickscreations.attunement.event;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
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

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void placed(BlockEvent.EntityPlaceEvent e) {
        if (Permission.isAsking() || !(e.getLevel() instanceof ServerLevel level)) return;
        Dir face = e.getPos().equals(lastPos) && lastFace != null ? Dir.byId(lastFace.getName()) : null;
        lastPos = null;
        boolean player = e.getEntity() instanceof Player && !(e.getEntity() instanceof FakePlayer),
                fake = e.getEntity() instanceof FakePlayer;
        Placement.Source s = player || CommonConfig.MACHINES_ARE_PLAYERS.get()
                ? Placement.Source.PLAYER
                : fake ? Placement.Source.FAKE_PLAYER : Placement.Source.MACHINE;
        LevelCharges.of(level)
                .placedBy(
                        e.getPos(),
                        new Placement(
                                s,
                                face,
                                face == null ? null : States.ref(e.getPlacedAgainst()),
                                e.getEntity() instanceof Player p ? p.getUUID().toString() : null,
                                e.getEntity() != null && e.getEntity().isShiftKeyDown()));
    }
}
