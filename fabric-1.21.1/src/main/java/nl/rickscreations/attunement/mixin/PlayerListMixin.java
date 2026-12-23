package nl.rickscreations.attunement.mixin;

import net.minecraft.server.players.PlayerList;
import nl.rickscreations.attunement.event.LifecycleEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Right after a reload, also when nobody is online. The events of Fabric come later, or once for every player. */
@Mixin(PlayerList.class)
abstract class PlayerListMixin {
    @Inject(method = "reloadResources", at = @At("RETURN"))
    private void attunement$reloaded(CallbackInfo ci) {
        LifecycleEvents.reloaded((PlayerList) (Object) this);
    }
}
