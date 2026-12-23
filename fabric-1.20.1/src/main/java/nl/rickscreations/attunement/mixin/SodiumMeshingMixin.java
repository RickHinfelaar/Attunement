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

/** Does for Sodium what {@link ChunkRebuildMixin} does for the game's own chunks. Skipped when Sodium is not there or changed. */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask", remap = false)
abstract class SodiumMeshingMixin {
    // Players have other names for the classes of the game than development, so the target does not have them.
    @WrapOperation(
            method = "execute*",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lme/jellysquid/mods/sodium/client/world/WorldSlice;getBlockState",
                            remap = false),
            require = 0,
            remap = false)
    private BlockState attunement$hide(@Coerce Object slice, int x, int y, int z, Operation<BlockState> original) {
        BlockState s = original.call(slice, x, y, z);
        return ClientCharges.isHidden(BlockPos.asLong(x, y, z))
                ? s.getFluidState().createLegacyBlock()
                : s;
    }
}
