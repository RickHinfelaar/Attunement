package nl.rickscreations.attunement.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.chunk.LevelChunk;
import nl.rickscreations.attunement.engine.LevelCharges;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sends the charging blocks of a chunk right after the chunk itself. */
@Mixin(PlayerChunkSender.class)
abstract class ChunkSenderMixin {
    @Inject(method = "sendChunk", at = @At("RETURN"))
    private static void attunement$sent(
            ServerGamePacketListenerImpl to, ServerLevel level, LevelChunk chunk, CallbackInfo ci) {
        LevelCharges.of(level).sendChunk(to.player, chunk);
    }
}
