package nl.rickscreations.attunement.command;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.rcon.RconConsoleSource;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.config.CommonConfig;

/** Who may use the commands. Changing rules writes files on the server, so that asks for more than an operator level alone. */
public final class Access {
    public static final PermissionNode<Boolean> USE = node("command"), EDIT = node("edit");

    private Access() {}

    private static PermissionNode<Boolean> node(String name) {
        return new PermissionNode<>(
                Attunement.ID,
                name,
                PermissionTypes.BOOLEAN,
                (player, id, context) -> player != null && player.hasPermissions(level()));
    }

    private static int level() {
        return CommonConfig.COMMAND_LEVEL.get();
    }

    /** Looking around, and starting or finishing blocks. */
    public static boolean use(CommandSourceStack s) {
        return s.source instanceof ServerPlayer p ? may(p, USE) : s.hasPermission(level());
    }

    /**
     * Changing rules and settings. Command blocks, signs and functions have an operator level too, and some act in the name
     * of a player, so this looks at where the command really came from.
     */
    public static boolean edit(CommandSourceStack s) {
        if (s.source instanceof ServerPlayer p && !s.isSilent()) return may(p, EDIT);
        boolean console =
                (s.source instanceof MinecraftServer || s.source instanceof RconConsoleSource) && !s.isSilent();
        return s.hasPermission(level()) && (console || CommonConfig.COMMAND_BLOCKS.get());
    }

    private static boolean may(ServerPlayer p, PermissionNode<Boolean> node) {
        return PermissionAPI.getActivePermissionHandler() == null
                ? p.hasPermissions(level())
                : PermissionAPI.getPermission(p, node);
    }
}
