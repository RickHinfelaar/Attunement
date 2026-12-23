package nl.rickscreations.attunement.command;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.nio.file.Path;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import nl.rickscreations.attunement.rules.EditException;
import nl.rickscreations.attunement.rules.RuleEdits;
import nl.rickscreations.attunement.rules.RuleReport;
import nl.rickscreations.attunement.rules.RuleStore;
import nl.rickscreations.attunement.rules.RuleSync;

/** Making and changing rules and boosters. */
final class EditCommands {
    private EditCommands() {}

    static void addTo(LiteralArgumentBuilder<CommandSourceStack> root, CommandBuildContext context) {
        var newId = Commands.argument("id", ResourceLocationArgument.id());
        Args.addBlock(
                newId,
                "input",
                context,
                true,
                input -> Args.addBlock(
                        input,
                        "output",
                        context,
                        false,
                        output -> output.executes(Say.edit(c -> add(c, false, false)))
                                .then(Commands.argument("duration", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                                new String[] {"5s", "10s", "30s", "1m"}, b))
                                        .executes(Say.edit(c -> add(c, true, false)))
                                        .then(options().executes(Say.edit(c -> add(c, true, true)))))));
        newId.then(Commands.literal("json").then(options().executes(Say.edit(EditCommands::addJson))));
        root.then(literal("add").then(newId));

        var boosterId = Commands.argument("id", ResourceLocationArgument.id());
        Args.addBlock(
                boosterId,
                "block",
                context,
                true,
                block -> block.then(Commands.argument("speed", DoubleArgumentType.doubleArg(0, 100))
                        .executes(Say.edit(c -> booster(c, false)))
                        .then(options().executes(Say.edit(c -> booster(c, true))))));
        root.then(literal("booster").then(boosterId));

        root.then(literal("set")
                .then(Args.rule()
                        .then(Commands.argument("field", StringArgumentType.word())
                                .suggests(Args::suggestFields)
                                .then(Commands.argument("value", StringArgumentType.greedyString())
                                        .suggests(Args::suggestValues)
                                        .executes(Say.edit(EditCommands::set))))));
        root.then(literal("unset")
                .then(Args.rule()
                        .then(Commands.argument("field", StringArgumentType.word())
                                .suggests(Args::suggestPresent)
                                .executes(Say.edit(EditCommands::unset)))));
        root.then(literal("copy").then(Args.rule().then(newName().executes(Say.edit(EditCommands::copy)))));
        root.then(literal("rename").then(Args.rule().then(newName().executes(Say.edit(EditCommands::rename)))));
        root.then(literal("enable").then(Args.rule().executes(Say.edit(c -> enable(c, true)))));
        root.then(literal("disable").then(Args.rule().executes(Say.edit(c -> enable(c, false)))));
        root.then(literal("remove").then(Args.rule().executes(Say.edit(EditCommands::remove))));
        root.then(literal("undo").executes(Say.edit(EditCommands::undo)));
        root.then(literal("reload").executes(EditCommands::reload));
        root.then(literal("export").then(fileName().executes(Say.edit(EditCommands::export))));
        root.then(literal("import")
                .then(fileName()
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(RuleEdits.exported(), b))
                        .executes(Say.edit(EditCommands::importFile))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> literal(String name) {
        return Commands.literal(name).requires(Access::edit);
    }

    private static ArgumentBuilder<CommandSourceStack, ?> options() {
        return Commands.argument("options", StringArgumentType.greedyString());
    }

    private static ArgumentBuilder<CommandSourceStack, ?> newName() {
        return Commands.argument("new_id", ResourceLocationArgument.id());
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> fileName() {
        return Commands.argument("name", StringArgumentType.word());
    }

    // ---- new ----

    private static int add(CommandContext<CommandSourceStack> c, boolean duration, boolean options)
            throws EditException, CommandSyntaxException {
        JsonObject rule = new JsonObject();
        rule.addProperty("input", Args.block(c, 3));
        rule.addProperty("output", Args.block(c, 4));
        if (duration) rule.add("duration", Args.duration(c, "duration"));
        return create(c, rule, options);
    }

    private static int booster(CommandContext<CommandSourceStack> c, boolean options)
            throws EditException, CommandSyntaxException {
        JsonObject booster = new JsonObject();
        booster.addProperty("type", "booster");
        booster.addProperty("block", Args.block(c, 3));
        booster.addProperty("speed", DoubleArgumentType.getDouble(c, "speed"));
        return create(c, booster, options);
    }

    private static int addJson(CommandContext<CommandSourceStack> c) throws EditException {
        return create(c, new JsonObject(), true);
    }

    private static int create(CommandContext<CommandSourceStack> c, JsonObject rule, boolean options)
            throws EditException {
        if (options) Args.object(c, "options").entrySet().forEach(e -> rule.add(e.getKey(), e.getValue()));
        String id = Args.id(c, "id");
        RuleEdits.add(c.getSource().getServer(), id, rule);
        return done(c, id, Component.translatable("attunement.edit.added", id));
    }

    // ---- change ----

    private static int set(CommandContext<CommandSourceStack> c) throws EditException, CommandSyntaxException {
        String id = Args.id(c, "id"), field = StringArgumentType.getString(c, "field");
        var value = Args.fieldValue(c);
        RuleEdits.set(c.getSource().getServer(), id, field, value);
        return done(c, id, Component.translatable("attunement.edit.set", id, field, value.toString()));
    }

    private static int unset(CommandContext<CommandSourceStack> c) throws EditException {
        String id = Args.id(c, "id"), field = StringArgumentType.getString(c, "field");
        RuleEdits.set(c.getSource().getServer(), id, field, null);
        return done(c, id, Component.translatable("attunement.edit.unset", id, field));
    }

    private static int copy(CommandContext<CommandSourceStack> c) throws EditException {
        String from = Args.id(c, "id"), to = Args.id(c, "new_id");
        RuleEdits.copy(c.getSource().getServer(), from, to);
        return done(c, to, Component.translatable("attunement.edit.copied", from, to));
    }

    private static int rename(CommandContext<CommandSourceStack> c) throws EditException {
        String from = Args.id(c, "id"), to = Args.id(c, "new_id");
        RuleEdits.rename(c.getSource().getServer(), from, to);
        return done(c, to, Component.translatable("attunement.edit.renamed", from, to));
    }

    private static int enable(CommandContext<CommandSourceStack> c, boolean on) throws EditException {
        String id = Args.id(c, "id");
        RuleEdits.enable(c.getSource().getServer(), id, on);
        return done(c, id, Component.translatable(on ? "attunement.edit.enabled" : "attunement.edit.disabled", id));
    }

    private static int remove(CommandContext<CommandSourceStack> c) throws EditException {
        String id = Args.id(c, "id");
        boolean restored = RuleEdits.remove(c.getSource().getServer(), id);
        return Say.changed(
                c,
                Component.translatable(restored ? "attunement.edit.restored" : "attunement.edit.removed", id)
                        .append(undoLink()));
    }

    private static int undo(CommandContext<CommandSourceStack> c) throws EditException {
        return Say.changed(
                c,
                Component.translatable(
                        "attunement.edit.undone", RuleEdits.undo(c.getSource().getServer())));
    }

    private static MutableComponent undoLink() {
        return Component.literal(" ").append(Say.suggest("attunement.edit.undo_link", "/attunement undo"));
    }

    /** Tells what happened, with a way back, and any warning about this rule. */
    private static int done(CommandContext<CommandSourceStack> c, String id, MutableComponent text) {
        Say.changed(c, text.append(undoLink()));
        for (RuleStore.Problem p : RuleStore.loaded().problems)
            if (p.rule().equals(id))
                Say.info(c, Component.literal("  " + p.message()).withStyle(ChatFormatting.YELLOW));
        return 1;
    }

    // ---- files ----

    private static int reload(CommandContext<CommandSourceStack> c) {
        RuleSync.reload(c.getSource().getServer());
        return Say.changed(c, RuleReport.summary());
    }

    private static int export(CommandContext<CommandSourceStack> c) throws EditException {
        Path file = RuleEdits.export(StringArgumentType.getString(c, "name"));
        return Say.changed(
                c,
                Component.translatable(
                        "attunement.edit.exported",
                        "config/" + file.getParent().getFileName() + "/" + file.getFileName()));
    }

    private static int importFile(CommandContext<CommandSourceStack> c) throws EditException {
        String name = StringArgumentType.getString(c, "name");
        int n = RuleEdits.importFile(c.getSource().getServer(), name);
        Say.changed(
                c, Component.translatable("attunement.edit.imported", n, name).append(undoLink()));
        return n;
    }
}
