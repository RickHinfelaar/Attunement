package nl.rickscreations.attunement.event;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;
import nl.rickscreations.attunement.core.charge.Placement;

/** Asks other mods, such as land claims, whether a rule may change a block next to the one that was placed. */
public final class Permission {
    /** While asking, our own listener must not think that a block was placed. */
    private static boolean asking;

    private Permission() {}

    static boolean isAsking() {
        return asking;
    }

    /** On behalf of whoever placed the charging block, also when they are offline. */
    public static boolean mayChange(ServerLevel level, BlockPos pos, Placement placement) {
        ServerPlayer who = null;
        if (placement.player() != null) {
            UUID id = UUID.fromString(placement.player());
            who = level.getServer().getPlayerList().getPlayer(id);
            if (who == null) who = FakePlayerFactory.get(level, new GameProfile(id, "[Attunement]"));
        }
        if (who == null) who = FakePlayerFactory.getMinecraft(level);
        boolean before = asking;
        asking = true;
        try {
            return !EventHooks.onBlockPlace(who, BlockSnapshot.create(level.dimension(), level, pos), Direction.UP);
        } finally {
            asking = before;
        }
    }
}
