package nl.rickscreations.attunement.mixin;

import net.minecraft.world.level.chunk.LevelChunk;
import nl.rickscreations.attunement.engine.ChunkCharges;
import nl.rickscreations.attunement.engine.ChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Gives every chunk a place for its charging blocks. */
@Mixin(LevelChunk.class)
abstract class ChunkChargesMixin implements ChunkData.Holder {
    @Unique
    private ChunkCharges attunement$charges;

    @Override
    public ChunkCharges attunement$charges() {
        return attunement$charges;
    }

    @Override
    public void attunement$charges(ChunkCharges c) {
        attunement$charges = c;
    }
}
