package nl.rickscreations.attunement.mixin;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import nl.rickscreations.attunement.world.LightMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets a charging block give light without replacing it by a different block. */
@SuppressWarnings({"rawtypes", "unchecked"})
@Mixin(BlockLightEngine.class)
abstract class BlockLightEngineMixin extends LightEngine {
    private BlockLightEngineMixin() {
        super(null, null);
    }

    @Inject(method = "getEmission", at = @At("RETURN"), cancellable = true)
    private void attunement$light(long pos, BlockState state, CallbackInfoReturnable<Integer> cir) {
        int extra = LightMap.get(chunkSource.getLevel(), pos);
        if (extra > cir.getReturnValueI()) cir.setReturnValue(extra);
    }
}
