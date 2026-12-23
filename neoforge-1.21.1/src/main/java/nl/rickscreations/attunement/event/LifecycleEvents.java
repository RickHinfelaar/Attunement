package nl.rickscreations.attunement.event;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.command.Access;
import nl.rickscreations.attunement.command.AttunementCommand;
import nl.rickscreations.attunement.engine.LevelCharges;
import nl.rickscreations.attunement.net.Net;
import nl.rickscreations.attunement.rules.RuleEdits;
import nl.rickscreations.attunement.rules.RuleReport;
import nl.rickscreations.attunement.rules.RuleStore;

/** Ticking, chunks, reloads and commands. */
@EventBusSubscriber(modid = Attunement.ID)
public final class LifecycleEvents {
    private LifecycleEvents() {}

    @SubscribeEvent
    static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel l)) return;
        LevelCharges c = LevelCharges.of(l);
        if (l.tickRateManager().runsNormally()) c.tick();
        c.flush();
    }

    @SubscribeEvent
    static void load(ChunkEvent.Load e) {
        if (e.getLevel() instanceof ServerLevel l && e.getChunk() instanceof LevelChunk c)
            LevelCharges.of(l).load(c);
    }

    @SubscribeEvent
    static void unload(ChunkEvent.Unload e) {
        if (e.getLevel() instanceof ServerLevel l && e.getChunk() instanceof LevelChunk c)
            LevelCharges.of(l).unload(c);
    }

    @SubscribeEvent
    static void unload(LevelEvent.Unload e) {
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
    static void watch(ChunkWatchEvent.Sent e) {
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
        e.getRelevantPlayers().forEach(Net::sendRules);
        if (e.getPlayer() == null) {
            RuleReport.checkDimensions(e.getPlayerList().getServer());
            e.getPlayerList()
                    .getServer()
                    .getAllLevels()
                    .forEach(l -> LevelCharges.of(l).rulesChanged());
            for (ServerPlayer p : e.getPlayerList().getPlayers())
                if (Access.use(p.createCommandSourceStack())) p.sendSystemMessage(RuleReport.summary());
        } else if (Access.use(e.getPlayer().createCommandSourceStack())
                && RuleStore.loaded().errors() > 0) e.getPlayer().sendSystemMessage(RuleReport.summary());
    }

    @SubscribeEvent
    static void started(net.neoforged.neoforge.event.server.ServerStartedEvent e) {
        RuleReport.checkDimensions(e.getServer());
    }
}
