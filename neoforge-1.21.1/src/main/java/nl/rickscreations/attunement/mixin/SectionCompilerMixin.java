package nl.rickscreations.attunement.mixin;

import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import nl.rickscreations.attunement.client.ClientCharges;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Leaves out plants, slabs and other partial blocks while they transform, because the overlay draws both halves itself.
 * Optional: with an unknown chunk renderer the old block simply stays visible underneath.
 */
@Mixin(SectionCompiler.class)
abstract class SectionCompilerMixin {
    @Redirect(
            method =
                    "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),
            require = 0)
    private BlockState attunement$hide(RenderChunkRegion region, BlockPos pos) {
        BlockState s = region.getBlockState(pos);
        return ClientCharges.isHidden(pos.asLong()) ? s.getFluidState().createLegacyBlock() : s;
    }
}
