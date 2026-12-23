package nl.rickscreations.attunement.command;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/** /attunement and everything below it. */
public final class AttunementCommand {
    private AttunementCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d, CommandBuildContext context) {
        var root = Commands.literal("attunement").requires(Access::use).executes(c -> HelpCommand.show(c, ""));
        HelpCommand.addTo(root);
        ViewCommands.addTo(root, context);
        EditCommands.addTo(root, context);
        BlockCommands.addTo(root);
        ConfigCommand.SERVER.addTo(root);
        d.register(root);
    }
}
