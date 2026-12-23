package nl.rickscreations.attunement.net;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/** Our packets, all from server to client. */
public final class Channel {
    /** What a client does with a packet. */
    public record Receiver<P extends CustomPacketPayload>(
            CustomPacketPayload.Type<P> type, StreamCodec<FriendlyByteBuf, P> codec, Consumer<P> action) {}

    private static final List<Receiver<?>> RECEIVERS = new ArrayList<>();

    /** Only a client may connect these. */
    public static List<Receiver<?>> receivers() {
        return RECEIVERS;
    }

    <P extends CustomPacketPayload> void playToClient(
            CustomPacketPayload.Type<P> type, StreamCodec<FriendlyByteBuf, P> codec, BiConsumer<P, Object> action) {
        RECEIVERS.add(new Receiver<>(type, codec, p -> action.accept(p, null)));
    }

    /** Bots of other mods are players without our channel. */
    static void send(ServerPlayer player, CustomPacketPayload p) {
        if (player.connection == null
                || !ServerPlayNetworking.canSend(player, p.type().id())) return;
        for (Receiver<?> r : RECEIVERS) if (r.type() == p.type()) send(player, r, p);
    }

    @SuppressWarnings("unchecked")
    private static <P extends CustomPacketPayload> void send(
            ServerPlayer player, Receiver<P> r, CustomPacketPayload p) {
        FriendlyByteBuf to = PacketByteBufs.create();
        r.codec().encode(to, (P) p);
        ServerPlayNetworking.send(player, r.type().id(), to);
    }
}
