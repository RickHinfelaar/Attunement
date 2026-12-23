package nl.rickscreations.attunement.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import nl.rickscreations.attunement.config.Preset;
import nl.rickscreations.attunement.config.Settings;
import nl.rickscreations.attunement.rules.EditException;
import nl.rickscreations.attunement.rules.RuleSync;

/**
 * Reading and changing a settings file.
 *
 * @param root the command these belong to
 * @param may who can change something
 * @param changed what else has to happen then
 */
public record ConfigCommand(
        String root,
        Settings settings,
        Predicate<CommandSourceStack> may,
        Consumer<CommandContext<CommandSourceStack>> changed) {
    static final ConfigCommand SERVER = new ConfigCommand("attunement", Settings.SERVER, Access::edit, c -> {
        RuleSync.settingsChanged(c.getSource().getServer());
        Say.log(c);
    });

    public void addTo(LiteralArgumentBuilder<CommandSourceStack> to) {
        to.then(Commands.literal("config")
                .executes(this::list)
                .then(Commands.argument("setting", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(settings.names(), b))
                        .executes(Say.edit(this::show))
                        .then(Commands.argument("value", StringArgumentType.greedyString())
                                .requires(may)
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        settings.suggestions(StringArgumentType.getString(c, "setting")), b))
                                .executes(Say.edit(c -> set(
                                        c,
                                        StringArgumentType.getString(c, "setting"),
                                        StringArgumentType.getString(c, "value")))))));
        var preset = Commands.literal("preset").requires(may);
        for (Preset p : Preset.values()) {
            String name = p.name().toLowerCase(Locale.ROOT);
            preset.then(Commands.literal(name).executes(Say.edit(c -> set(c, "preset", name))));
        }
        to.then(preset);
    }

    private int list(CommandContext<CommandSourceStack> c) {
        List<String> names = settings.names();
        for (String name : names)
            Say.info(
                    c,
                    Say.hover(
                                    Say.click(
                                            Component.literal(name),
                                            ClickEvent.Action.SUGGEST_COMMAND,
                                            "/" + root + " config " + name + " "),
                                    Component.literal(settings.about(name)))
                            .append(Component.literal(" = " + settings.show(name))
                                    .withStyle(settings.isDefault(name) ? ChatFormatting.GRAY : ChatFormatting.WHITE)));
        return names.size();
    }

    private int show(CommandContext<CommandSourceStack> c) throws EditException {
        String name = StringArgumentType.getString(c, "setting");
        check(name);
        Say.info(c, Component.literal(name + " = " + settings.show(name)));
        return Say.info(c, Component.literal(settings.about(name)).withStyle(ChatFormatting.GRAY));
    }

    private void check(String name) throws EditException {
        if (!settings.names().contains(name)) throw new EditException("attunement.config.unknown", name);
    }

    private int set(CommandContext<CommandSourceStack> c, String name, String value) throws EditException {
        check(name);
        if (!settings.set(name, value.strip()))
            throw new EditException("attunement.config.bad_value", value, name, settings.about(name));
        changed.accept(c);
        c.getSource()
                .sendSuccess(() -> Component.translatable("attunement.config.set", name, settings.show(name)), true);
        return 1;
    }
}
