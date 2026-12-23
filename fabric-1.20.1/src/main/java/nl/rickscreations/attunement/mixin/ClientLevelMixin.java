package nl.rickscreations.attunement.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import nl.rickscreations.attunement.client.AttunementClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The client goes to another world. Fabric has no event for that in this version. */
@Mixin(Minecraft.class)
abstract class ClientLevelMixin {
    @Inject(method = "updateLevelInEngines", at = @At("RETURN"))
    private void attunement$changed(ClientLevel now, CallbackInfo ci) {
        AttunementClient.changed(now);
    }
}
