package nl.rickscreations.attunement.mixin.optional;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import nl.rickscreations.attunement.client.ClientCharges;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Does for Embeddium, and Sodium of this version, what {@code ChunkRebuildMixin} does for the game's own chunks. Skipped
 * when it is not there or changed: it has a mixin config of its own that is not required.
 */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask", remap = false)
abstract class EmbeddiumMeshingMixin {
    /** One task runs on one thread. */
    @Unique
    private final BlockPos.MutableBlockPos attunement$at = new BlockPos.MutableBlockPos();

    @Redirect(
            method = "execute*",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lme/jellysquid/mods/sodium/client/world/WorldSlice;getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;",
                            remap = false),
            require = 0,
            remap = false)
    private BlockState attunement$hide(@Coerce Object slice, int x, int y, int z) {
        BlockState s = ((BlockGetter) slice).getBlockState(attunement$at.set(x, y, z));
        return ClientCharges.isHidden(BlockPos.asLong(x, y, z))
                ? s.getFluidState().createLegacyBlock()
                : s;
    }
}
