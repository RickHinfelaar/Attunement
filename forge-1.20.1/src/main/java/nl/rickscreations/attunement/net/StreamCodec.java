package nl.rickscreations.attunement.net;

import java.util.function.BiConsumer;
import java.util.function.Function;

/** Writes and reads one kind of packet, like the game has from 1.20.5 on. */
public record StreamCodec<B, T>(BiConsumer<B, T> writer, Function<B, T> reader) {
    public static <B, T> StreamCodec<B, T> of(BiConsumer<B, T> writer, Function<B, T> reader) {
        return new StreamCodec<>(writer, reader);
    }

    public void encode(B to, T packet) {
        writer.accept(to, packet);
    }

    public T decode(B from) {
        return reader.apply(from);
    }
}
