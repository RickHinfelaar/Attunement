package nl.rickscreations.attunement.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import nl.rickscreations.attunement.engine.ChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Saves charging blocks with their chunk. The game first copies a chunk and writes the copy in the background, and reads it
 * the same way, so the copy carries them.
 */
@Mixin(SerializableChunkData.class)
abstract class ChunkDataMixin {
    @Unique
    private CompoundTag attunement$charges;

    @Inject(method = "copyOf", at = @At("RETURN"))
    private static void attunement$copy(
            ServerLevel level, ChunkAccess chunk, CallbackInfoReturnable<SerializableChunkData> cir) {
        if (chunk instanceof LevelChunk c)
            ((ChunkDataMixin) (Object) cir.getReturnValue()).attunement$charges = ChunkData.save(c, level);
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void attunement$write(CallbackInfoReturnable<CompoundTag> cir) {
        if (attunement$charges != null) cir.getReturnValue().put(ChunkData.KEY, attunement$charges);
    }

    @Inject(method = "parse", at = @At("RETURN"))
    private static void attunement$parse(
            LevelHeightAccessor height,
            PalettedContainerFactory containers,
            CompoundTag tag,
            CallbackInfoReturnable<SerializableChunkData> cir) {
        if (cir.getReturnValue() != null)
            ((ChunkDataMixin) (Object) cir.getReturnValue()).attunement$charges =
                    tag.getCompound(ChunkData.KEY).orElse(null);
    }

    @Inject(method = "read", at = @At("RETURN"))
    private void attunement$read(
            ServerLevel level,
            PoiManager poi,
            RegionStorageInfo info,
            ChunkPos pos,
            CallbackInfoReturnable<ProtoChunk> cir) {
        if (attunement$charges != null && cir.getReturnValue() instanceof ImposterProtoChunk full)
            ChunkData.load(full.getWrapped(), attunement$charges, level);
    }
}
