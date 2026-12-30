package nl.rickscreations.attunement.event;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.command.Access;
import nl.rickscreations.attunement.command.AttunementCommand;
import nl.rickscreations.attunement.config.CommonConfig;
import nl.rickscreations.attunement.engine.LevelCharges;
import nl.rickscreations.attunement.loader.BlockDropsEvent;
import nl.rickscreations.attunement.loader.BlockEvent;
import nl.rickscreations.attunement.loader.RightClickBlock;
import nl.rickscreations.attunement.net.Net;
import nl.rickscreations.attunement.rules.RuleEdits;
import nl.rickscreations.attunement.rules.RuleReport;
import nl.rickscreations.attunement.rules.RuleStore;

/** Connects the mod to the game. What Fabric has no callback for comes in from a mixin. */
public final class LifecycleEvents {
    /** Ticks between two looks at the settings file. */
    private static final int LOOK = 40;

    private LifecycleEvents() {}

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(LifecycleEvents::tick);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % LOOK == 0) CommonConfig.SPEC.reload();
        });
        ServerChunkEvents.CHUNK_LOAD.register(
                (level, chunk) -> LevelCharges.of(level).load(chunk));
        ServerWorldEvents.UNLOAD.register((server, level) -> LevelCharges.forget(level));
        ServerLifecycleEvents.SERVER_STARTED.register(RuleReport::checkDimensions);
        ServerLifecycleEvents.SERVER_STOPPING.register(
                server -> server.getAllLevels().forEach(l -> LevelCharges.of(l).beforeStop()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            LevelCharges.forgetAll();
            PlacementEvents.forgetAll();
            RuleEdits.clearUndo();
        });
        ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register((player, joined) -> {
            if (joined) joined(player);
        });
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> RuleStore.tagsChanged());
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, context, where) -> AttunementCommand.register(dispatcher, context));
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new Rules());
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> {
            BlockEvent.BreakEvent e = new BlockEvent.BreakEvent(level, pos, player);
            BreakEvents.breaking(e);
            return !e.isCanceled();
        });
        // Comes last, so land claims can refuse it first.
        ResourceLocation last = Attunement.id("last");
        UseBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, last);
        UseBlockCallback.EVENT.register(last, (player, level, hand, hit) -> {
            RightClickBlock e = new RightClickBlock(player, level, hand, hit.getBlockPos());
            FeedEvents.feed(e);
            return e.isCanceled() ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
    }

    private static void tick(ServerLevel l) {
        PlacementEvents.forgetAll();
        LevelCharges c = LevelCharges.of(l);
        if (l.tickRateManager().runsNormally()) c.tick();
        c.flush();
    }

    private static void joined(ServerPlayer p) {
        Net.sendRules(p);
        if (Access.use(p.createCommandSourceStack()) && RuleStore.loaded().errors() > 0)
            p.sendSystemMessage(RuleReport.summary());
    }

    public static void reloaded(PlayerList players) {
        players.getPlayers().forEach(Net::sendRules);
        RuleReport.checkDimensions(players.getServer());
        players.getServer().getAllLevels().forEach(l -> LevelCharges.of(l).rulesChanged());
        for (ServerPlayer p : players.getPlayers())
            if (Access.use(p.createCommandSourceStack())) p.sendSystemMessage(RuleReport.summary());
    }

    /** The normal drops, or what the rule says in their place. */
    public static List<ItemStack> drops(
            List<ItemStack> normal, ServerLevel level, BlockPos pos, BlockEntity block, ItemStack tool) {
        List<ItemEntity> items = new ArrayList<>();
        for (ItemStack s : normal) items.add(new ItemEntity(level, pos.getX(), pos.getY(), pos.getZ(), s));
        BreakEvents.drops(new BlockDropsEvent(level, pos, block, tool, items));
        return items.stream().map(ItemEntity::getItem).toList();
    }

    /** Fabric wants a name for everything that loads data. */
    private static final class Rules implements IdentifiableResourceReloadListener {
        private final RuleStore store = new RuleStore();

        @Override
        public ResourceLocation getFabricId() {
            return Attunement.id("rules");
        }

        @Override
        public CompletableFuture<Void> reload(
                PreparationBarrier barrier,
                ResourceManager manager,
                ProfilerFiller prepare,
                ProfilerFiller apply,
                Executor background,
                Executor game) {
            return store.reload(barrier, manager, prepare, apply, background, game);
        }
    }
}
