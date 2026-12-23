package nl.rickscreations.attunement.loader;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.server.level.ServerLevel;

/** Players that machines use, or that stand in for someone who is offline. */
public final class FakePlayerFactory {
    private FakePlayerFactory() {}

    public static FakePlayer get(ServerLevel level, GameProfile profile) {
        return FakePlayer.get(level, profile);
    }

    public static FakePlayer getMinecraft(ServerLevel level) {
        return FakePlayer.get(level);
    }
}
