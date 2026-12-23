package nl.rickscreations.attunement.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import nl.rickscreations.attunement.command.ConfigCommand;
import nl.rickscreations.attunement.config.Settings;

/**
 * /attunement_client. The looks belong to each player, so it works everywhere and for everyone. Commands of a client have
 * another kind of source here, so this copies the command and lets each part of it run the real one.
 */
public final class ClientCommand {
    private static final String NAME = "attunement_client";

    private ClientCommand() {}

    static void register(CommandDispatcher<FabricClientCommandSource> to) {
        copy(own(), to);
    }

    static CommandDispatcher<CommandSourceStack> own() {
        var root = Commands.literal(NAME);
        new ConfigCommand(NAME, Settings.CLIENT, s -> true, c -> ClientCharges.refresh()).addTo(root);
        CommandDispatcher<CommandSourceStack> own = new CommandDispatcher<>();
        own.register(root);
        return own;
    }

    static void copy(CommandDispatcher<CommandSourceStack> own, CommandDispatcher<FabricClientCommandSource> to) {
        for (CommandNode<CommandSourceStack> n : own.getRoot().getChildren())
            to.getRoot().addChild(copy(own, n));
    }

    private static CommandNode<FabricClientCommandSource> copy(
            CommandDispatcher<CommandSourceStack> own, CommandNode<CommandSourceStack> node) {
        ArgumentBuilder<FabricClientCommandSource, ?> b;
        if (node instanceof LiteralCommandNode<CommandSourceStack> l) b = ClientCommandManager.literal(l.getLiteral());
        else {
            ArgumentCommandNode<CommandSourceStack, ?> a = (ArgumentCommandNode<CommandSourceStack, ?>) node;
            var argument = ClientCommandManager.argument(a.getName(), a.getType());
            SuggestionProvider<CommandSourceStack> known = a.getCustomSuggestions();
            if (known != null)
                argument.suggests((c, s) -> known.getSuggestions(
                        own.parse(input(c), source()).getContext().build(input(c)), s));
            b = argument;
        }
        if (node.getCommand() != null) b.executes(c -> own.execute(input(c), source()));
        for (CommandNode<CommandSourceStack> n : node.getChildren()) b.then(copy(own, n));
        return b.build();
    }

    private static String input(CommandContext<?> c) {
        return c.getInput().startsWith("/") ? c.getInput().substring(1) : c.getInput();
    }

    /** Answers go to the chat of this player only. */
    private static CommandSourceStack source() {
        return new CommandSourceStack(
                new CommandSource() {
                    @Override
                    public void sendSystemMessage(Component text) {
                        Minecraft.getInstance().gui.getChat().addMessage(text);
                    }

                    @Override
                    public boolean acceptsSuccess() {
                        return true;
                    }

                    @Override
                    public boolean acceptsFailure() {
                        return true;
                    }

                    @Override
                    public boolean shouldInformAdmins() {
                        return false;
                    }
                },
                Vec3.ZERO,
                Vec2.ZERO,
                null,
                4,
                NAME,
                Component.literal(NAME),
                null,
                null);
    }
}
