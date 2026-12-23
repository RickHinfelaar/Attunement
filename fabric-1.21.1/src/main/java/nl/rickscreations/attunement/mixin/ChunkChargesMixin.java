package nl.rickscreations.attunement.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import nl.rickscreations.attunement.engine.ChunkCharges;
import nl.rickscreations.attunement.engine.ChunkData;
import nl.rickscreations.attunement.engine.LevelCharges;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives every chunk a place for its charging blocks. */
@Mixin(LevelChunk.class)
abstract class ChunkChargesMixin implements ChunkData.Holder {
    @Shadow
    @Final
    Level level;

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

    /** The unload event of Fabric comes after the chunk was saved, which is too late to mark it as changed. */
    @Inject(method = "setLoaded", at = @At("HEAD"))
    private void attunement$unload(boolean loaded, CallbackInfo ci) {
        if (!loaded && level instanceof ServerLevel s) LevelCharges.of(s).unload((LevelChunk) (Object) this);
    }
}
