package nl.rickscreations.attunement.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.level.Level;
import nl.rickscreations.attunement.event.PlacementEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lily pads and frogspawn. The game places those in another way than all other blocks, for which no loader has an event. */
@Mixin(PlaceOnWaterBlockItem.class)
abstract class PlaceOnWaterMixin {
    @Inject(method = "use", at = @At("HEAD"))
    private void attunement$start(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<?> cir) {
        if (level instanceof ServerLevel) PlacementEvents.expect();
    }

    @Inject(method = "use", at = @At("RETURN"))
    private void attunement$placed(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<?> cir) {
        if (level instanceof ServerLevel s) PlacementEvents.placedWithoutEvent(s, player);
    }
}
