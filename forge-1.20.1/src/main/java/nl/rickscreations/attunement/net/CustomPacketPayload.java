package nl.rickscreations.attunement.net;

import net.minecraft.resources.ResourceLocation;

/** A packet that knows its own name, like the game has from 1.20.2 on. */
public interface CustomPacketPayload {
    record Type<T>(ResourceLocation id) {}

    Type<? extends CustomPacketPayload> type();
}
