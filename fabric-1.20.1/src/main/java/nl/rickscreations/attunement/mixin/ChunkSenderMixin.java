package nl.rickscreations.attunement.mixin;

import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import nl.rickscreations.attunement.engine.LevelCharges;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sends the charging blocks of a chunk right after the chunk itself. */
@Mixin(ChunkMap.class)
abstract class ChunkSenderMixin {
    @Shadow
    @Final
    ServerLevel level;

    @Inject(method = "playerLoadedChunk", at = @At("RETURN"))
    private void attunement$sent(
            ServerPlayer to,
            MutableObject<ClientboundLevelChunkWithLightPacket> packet,
            LevelChunk chunk,
            CallbackInfo ci) {
        LevelCharges.of(level).sendChunk(to, chunk);
    }
}
