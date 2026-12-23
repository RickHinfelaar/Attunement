package nl.rickscreations.attunement.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.packs.PackType;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.client.render.ChargeRenderer;
import nl.rickscreations.attunement.client.scene.BlockPainter;
import nl.rickscreations.attunement.config.ClientConfig;
import nl.rickscreations.attunement.net.Channel;
import nl.rickscreations.attunement.world.LightMap;

/** Connects the client side to the game. */
public final class AttunementClient implements ClientModInitializer {
    private static final int LOOK = 40;

    private static ClientLevel level;
    private static int ticks;

    @Override
    public void onInitializeClient() {
        Attunement.loadClientConfig();
        Channel.receivers().forEach(AttunementClient::receive);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> ClientCommand.register(dispatcher));
        ClientTickEvents.END_CLIENT_TICK.register(AttunementClient::tick);
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, now) -> changed(now));
        ClientPlayConnectionEvents.DISCONNECT.register((connection, mc) -> mc.execute(AttunementClient::left));
        // After the block entities, and always called, whether or not there is an outline.
        WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, hit) -> {
            ChargeRenderer.render(context);
            return true;
        });
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new ModelReload());
    }

    private static <P extends CustomPacketPayload> void receive(Channel.Receiver<P> r) {
        ClientPlayNetworking.registerGlobalReceiver(
                r.type(), (p, context) -> r.action().accept(p));
    }

    private static void tick(Minecraft mc) {
        if (mc.level != null && !mc.isPaused()) ClientCharges.tick(mc.level);
        if (++ticks % LOOK == 0 && ClientConfig.SPEC.reload()) ClientCharges.refresh();
    }

    private static void changed(ClientLevel now) {
        ClientCharges.clear();
        if (level != null) LightMap.clear(level);
        level = now;
    }

    private static void left() {
        // Block entities of a scene hold on to their world.
        BlockPainter.clear();
        ClientRules.clear();
        changed(null);
    }
}
