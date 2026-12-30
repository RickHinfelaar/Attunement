package nl.rickscreations.attunement.mixin;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import nl.rickscreations.attunement.event.ItemPlacing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tells which block an item placed, and against which side. */
@Mixin(BlockItem.class)
abstract class BlockItemMixin {
    @Inject(method = "place", at = @At("HEAD"))
    private void attunement$start(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        ItemPlacing.start(context);
    }

    @ModifyArg(
            method = "place",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/item/BlockItem;placeBlock(Lnet/minecraft/world/item/context/BlockPlaceContext;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private BlockPlaceContext attunement$placing(BlockPlaceContext context) {
        ItemPlacing.placing(context);
        return context;
    }

    @Inject(method = "place", at = @At("RETURN"))
    private void attunement$placed(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        ItemPlacing.end(context, cir.getReturnValue().consumesAction());
    }
}
