package nl.rickscreations.attunement.net;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Our packets, all from server to client. */
public final class Channel {
    /** What a client does with a packet. */
    public record Receiver<P extends CustomPacketPayload>(CustomPacketPayload.Type<P> type, Consumer<P> action) {}

    private static final List<Receiver<?>> RECEIVERS = new ArrayList<>();

    /** Only a client may connect these. */
    public static List<Receiver<?>> receivers() {
        return RECEIVERS;
    }

    <P extends CustomPacketPayload> void playToClient(
            CustomPacketPayload.Type<P> type, StreamCodec<FriendlyByteBuf, P> codec, BiConsumer<P, Object> action) {
        PayloadTypeRegistry.playS2C().register(type, codec);
        RECEIVERS.add(new Receiver<>(type, p -> action.accept(p, null)));
    }

    /** Bots of other mods are players without our channel, and sending to them throws. */
    static void send(ServerPlayer player, CustomPacketPayload p) {
        if (player.connection != null && ServerPlayNetworking.canSend(player, p.type()))
            ServerPlayNetworking.send(player, p);
    }
}
