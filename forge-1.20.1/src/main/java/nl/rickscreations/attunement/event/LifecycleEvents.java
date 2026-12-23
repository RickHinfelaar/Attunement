package nl.rickscreations.attunement.event;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.permission.events.PermissionGatherEvent;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.command.Access;
import nl.rickscreations.attunement.command.AttunementCommand;
import nl.rickscreations.attunement.engine.LevelCharges;
import nl.rickscreations.attunement.net.Net;
import nl.rickscreations.attunement.rules.RuleEdits;
import nl.rickscreations.attunement.rules.RuleReport;
import nl.rickscreations.attunement.rules.RuleStore;

/**
 * Ticking, chunks, reloads and commands. Two handlers with the same name and the same last part of the event name get mixed
 * up in this version of Forge, so every handler has its own name.
 */
@Mod.EventBusSubscriber(modid = Attunement.ID)
public final class LifecycleEvents {
    private LifecycleEvents() {}

    @SubscribeEvent
    static void tick(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.level instanceof ServerLevel l)) return;
        LevelCharges c = LevelCharges.of(l);
        c.tick();
        c.flush();
    }

    @SubscribeEvent
    static void load(ChunkEvent.Load e) {
        if (e.getLevel() instanceof ServerLevel l && e.getChunk() instanceof LevelChunk c)
            LevelCharges.of(l).load(c);
    }

    @SubscribeEvent
    static void unloadChunk(ChunkEvent.Unload e) {
        if (e.getLevel() instanceof ServerLevel l && e.getChunk() instanceof LevelChunk c)
            LevelCharges.of(l).unload(c);
    }

    @SubscribeEvent
    static void unloadLevel(LevelEvent.Unload e) {
        if (e.getLevel() instanceof ServerLevel l) LevelCharges.forget(l);
    }

    @SubscribeEvent
    static void stopping(ServerStoppingEvent e) {
        e.getServer().getAllLevels().forEach(l -> LevelCharges.of(l).beforeStop());
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent e) {
        LevelCharges.forgetAll();
        RuleEdits.clearUndo();
    }

    @SubscribeEvent
    static void watch(ChunkWatchEvent.Watch e) {
        LevelCharges.of(e.getLevel()).sendChunk(e.getPlayer(), e.getChunk());
    }

    @SubscribeEvent
    static void listeners(AddReloadListenerEvent e) {
        e.addListener(new RuleStore());
    }

    @SubscribeEvent
    static void tags(TagsUpdatedEvent e) {
        RuleStore.tagsChanged();
    }

    @SubscribeEvent
    static void commands(RegisterCommandsEvent e) {
        AttunementCommand.register(e.getDispatcher(), e.getBuildContext());
    }

    @SubscribeEvent
    static void permissions(PermissionGatherEvent.Nodes e) {
        e.addNodes(Access.USE, Access.EDIT);
    }

    @SubscribeEvent
    static void sync(OnDatapackSyncEvent e) {
        List<ServerPlayer> players = e.getPlayer() == null ? e.getPlayerList().getPlayers() : List.of(e.getPlayer());
        players.forEach(Net::sendRules);
        if (e.getPlayer() == null) {
            RuleReport.checkDimensions(e.getPlayerList().getServer());
            e.getPlayerList()
                    .getServer()
                    .getAllLevels()
                    .forEach(l -> LevelCharges.of(l).rulesChanged());
            for (ServerPlayer p : players)
                if (Access.use(p.createCommandSourceStack())) p.sendSystemMessage(RuleReport.summary());
        } else if (Access.use(e.getPlayer().createCommandSourceStack())
                && RuleStore.loaded().errors() > 0) e.getPlayer().sendSystemMessage(RuleReport.summary());
    }

    @SubscribeEvent
    static void started(ServerStartedEvent e) {
        RuleReport.checkDimensions(e.getServer());
    }
}
