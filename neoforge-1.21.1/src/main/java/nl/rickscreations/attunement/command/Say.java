package nl.rickscreations.attunement.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.rules.EditException;

/** Answers of commands. */
final class Say {
    private static final int PAGE = 12;

    private Say() {}

    static int info(CommandContext<CommandSourceStack> c, String key, Object... values) {
        return info(c, Component.translatable(key, values));
    }

    static int info(CommandContext<CommandSourceStack> c, Component text) {
        c.getSource().sendSuccess(() -> text, false);
        return 1;
    }

    static int fail(CommandContext<CommandSourceStack> c, String key, Object... values) {
        c.getSource().sendFailure(Component.translatable(key, values));
        return 0;
    }

    /** Something changed for everyone: other operators hear it, and the log keeps who did it. */
    static int changed(CommandContext<CommandSourceStack> c, Component text) {
        log(c);
        c.getSource().sendSuccess(() -> text, true);
        return 1;
    }

    static void log(CommandContext<CommandSourceStack> c) {
        Attunement.LOG.info("{} used /{}", c.getSource().getTextName(), c.getInput());
    }

    interface Edit {
        int run(CommandContext<CommandSourceStack> c) throws EditException, CommandSyntaxException;
    }

    /** A command whose refusal is told in red. */
    static Command<CommandSourceStack> edit(Edit edit) {
        return c -> {
            try {
                return edit.run(c);
            } catch (EditException e) {
                c.getSource().sendFailure(e.text());
                return 0;
            }
        };
    }

    /** Text that puts a command in the chat box, to be finished or sent. */
    static MutableComponent suggest(String key, String command) {
        return click(Component.translatable(key), ClickEvent.Action.SUGGEST_COMMAND, command);
    }

    static MutableComponent run(MutableComponent text, String command) {
        return click(text, ClickEvent.Action.RUN_COMMAND, command);
    }

    static MutableComponent click(MutableComponent text, ClickEvent.Action action, String value) {
        return text.withStyle(s -> s.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent(action, value)));
    }

    static MutableComponent hover(MutableComponent text, Component tip) {
        return text.withStyle(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, tip)));
    }

    /** One page of a list, with a link to the next. */
    static <T> int page(
            CommandContext<CommandSourceStack> c, String command, int page, List<T> all, Function<T, Component> line) {
        int pages = Math.max(1, (all.size() + PAGE - 1) / PAGE), at = Math.min(page, pages);
        for (T t : all.subList((at - 1) * PAGE, Math.min(all.size(), at * PAGE))) info(c, line.apply(t));
        MutableComponent foot =
                Component.translatable("attunement.command.page", at, pages).withStyle(ChatFormatting.GRAY);
        if (at < pages)
            foot.append(" ")
                    .append(run(
                            Component.translatable("attunement.command.next"),
                            "/attunement " + command + " " + (at + 1)));
        info(c, foot);
        return all.size();
    }
}
