package nl.rickscreations.attunement.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import nl.rickscreations.attunement.client.ClientCharges;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Does for Sodium what {@link SectionCompilerMixin} does for the game's own chunks. Skipped when Sodium is not there or changed. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask")
abstract class SodiumMeshingMixin {
    @WrapOperation(
            method = "execute*",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/caffeinemc/mods/sodium/client/world/LevelSlice;getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;"),
            require = 0,
            remap = false)
    private BlockState attunement$hide(@Coerce Object slice, int x, int y, int z, Operation<BlockState> original) {
        BlockState s = original.call(slice, x, y, z);
        return ClientCharges.isHidden(BlockPos.asLong(x, y, z))
                ? s.getFluidState().createLegacyBlock()
                : s;
    }
}
