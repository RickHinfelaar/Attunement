package nl.rickscreations.attunement.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import nl.rickscreations.attunement.event.PlacementEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The block placer of Oritech sets the block itself, so nothing tells that it was placed. Does nothing when Oritech changes. */
@Pseudo
@Mixin(targets = "rearth.oritech.block.entity.interaction.PlacerBlockEntity", remap = false)
abstract class OritechPlacerMixin {
    @Unique
    private boolean attunement$empty;

    @Inject(method = "finishBlockWork", at = @At("HEAD"), require = 0, remap = false)
    private void attunement$before(BlockPos head, CallbackInfo ci) {
        attunement$empty = ((BlockEntity) (Object) this).getLevel() instanceof ServerLevel level
                && level.getBlockState(head.below()).isAir();
    }

    @Inject(method = "finishBlockWork", at = @At("RETURN"), require = 0, remap = false)
    private void attunement$after(BlockPos head, CallbackInfo ci) {
        BlockPos pos = head.below();
        if (attunement$empty
                && ((BlockEntity) (Object) this).getLevel() instanceof ServerLevel level
                && !level.getBlockState(pos).isAir()) PlacementEvents.placedByPlacer(level, pos);
        attunement$empty = false;
    }
}
