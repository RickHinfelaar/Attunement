package nl.rickscreations.attunement.net;

import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import nl.rickscreations.attunement.Attunement;

/** How packets travel on Forge. */
public final class Channel {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL =
            NetworkRegistry.newSimpleChannel(Attunement.id("main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private int next;

    /** The second value of the handler is only there to be the same as in other versions. */
    <T extends CustomPacketPayload> void playToClient(
            CustomPacketPayload.Type<T> type, StreamCodec<FriendlyByteBuf, T> codec, BiConsumer<T, Object> handler) {
        @SuppressWarnings("unchecked")
        Class<T> kind = (Class<T>)
                (type == Net.Charges.TYPE
                        ? Net.Charges.class
                        : type == Net.Removed.TYPE ? Net.Removed.class : Net.Rules.class);
        CHANNEL.registerMessage(
                next++,
                kind,
                (packet, to) -> codec.encode(to, packet),
                codec::decode,
                (packet, context) -> {
                    context.get().enqueueWork(() -> handler.accept(packet, context));
                    context.get().setPacketHandled(true);
                },
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** Bots of other mods are players without our channel. */
    static void send(ServerPlayer player, CustomPacketPayload packet) {
        if (player.connection != null && CHANNEL.isRemotePresent(player.connection.connection))
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }
}
