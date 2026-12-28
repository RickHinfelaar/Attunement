package nl.rickscreations.attunement.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import nl.rickscreations.attunement.engine.LevelCharges;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sees every block change in a running world: players, pistons, explosions, commands and other mods. World generation does not come through here. */
@Mixin(LevelChunk.class)
abstract class LevelChunkMixin {
    @Shadow
    @Final
    Level level;

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void attunement$changed(
            BlockPos pos, BlockState state, boolean moving, CallbackInfoReturnable<BlockState> cir) {
        // Null means nothing changed.
        if (cir.getReturnValue() != null
                && level instanceof ServerLevel s
                && s.getServer().isSameThread())
            LevelCharges.of(s).blockChanged((LevelChunk) (Object) this, pos, cir.getReturnValue(), state);
    }

    /**
     * Just before the chunk is saved for the last time. The events for this come after that save. A chunk that is marked as
     * changed so late can be saved once more, while its light is already being cleared.
     */
    @Inject(method = "setLoaded", at = @At("HEAD"))
    private void attunement$unload(boolean loaded, CallbackInfo ci) {
        if (!loaded && level instanceof ServerLevel s) LevelCharges.of(s).unload((LevelChunk) (Object) this);
    }
}
