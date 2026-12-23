package nl.rickscreations.attunement.command;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import nl.rickscreations.attunement.IdNames;
import nl.rickscreations.attunement.Texts;
import nl.rickscreations.attunement.core.data.Names;
import nl.rickscreations.attunement.core.rule.Booster;
import nl.rickscreations.attunement.core.rule.OutputSpec;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.rules.EditException;
import nl.rickscreations.attunement.rules.RuleEdits;
import nl.rickscreations.attunement.rules.RuleStore;
import nl.rickscreations.attunement.world.States;

/** Finding and reading rules. */
final class ViewCommands {
    private static final int MAX_LINES = 60;

    private ViewCommands() {}

    static void addTo(LiteralArgumentBuilder<CommandSourceStack> root, CommandBuildContext context) {
        root.then(Commands.literal("list")
                .executes(c -> list(c, 1))
                .then(page().executes(c -> list(c, IntegerArgumentType.getInteger(c, "page")))));
        root.then(Commands.literal("errors")
                .executes(c -> errors(c, 1))
                .then(page().executes(c -> errors(c, IntegerArgumentType.getInteger(c, "page")))));
        root.then(Commands.literal("info").then(Args.rule().executes(Say.edit(ViewCommands::info))));
        var find = Commands.literal("find");
        Args.addBlock(find, "block", context, false, block -> block.executes(Say.edit(ViewCommands::find)));
        root.then(find);
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Integer> page() {
        return Commands.argument("page", IntegerArgumentType.integer(1));
    }

    private static int list(CommandContext<CommandSourceStack> c, int page) {
        List<Component> lines = new ArrayList<>();
        for (Rule r : RuleStore.book().all()) lines.add(line(r));
        for (Booster b : RuleStore.book().boosters()) lines.add(line(b));
        return Say.page(c, "list", page, lines, l -> l);
    }

    /** One rule. Clicking it shows everything about it. */
    static Component line(Rule r) {
        MutableComponent tip = Component.literal(r.id);
        Texts.details(r).forEach(t -> tip.append("\n").append(t));
        MutableComponent text = IdNames.of(r.input.names()).append(" -> ").append(outputs(r));
        text.withStyle(RuleStore.book().isBroken(r.id) ? ChatFormatting.RED : ChatFormatting.WHITE);
        return entry(text, r.id, tip);
    }

    private static Component line(Booster b) {
        MutableComponent tip = Component.literal(b.id);
        Texts.details(b).forEach(t -> tip.append("\n").append(t));
        return entry(
                Component.translatable(
                        "attunement.command.booster", IdNames.of(b.block.names()), Texts.number(b.speed)),
                b.id,
                tip);
    }

    private static Component entry(MutableComponent text, String id, Component tip) {
        text.append(Component.literal("  " + id).withStyle(ChatFormatting.DARK_GRAY));
        return Say.hover(text, tip)
                .withStyle(
                        s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/attunement info " + id)));
    }

    static Component outputs(Rule r) {
        return IdNames.of(new Names(
                "block",
                r.output.all().stream().map(OutputSpec.Option::block).distinct().toList()));
    }

    /** Rules that start with a block, make it, or are made faster by it. */
    private static int find(CommandContext<CommandSourceStack> c) throws EditException, CommandSyntaxException {
        String id = Args.block(c, 2).replaceAll("[\\[{].*", "");
        String block = id.indexOf(':') < 0 ? "minecraft:" + id : id;
        List<Component> lines = new ArrayList<>();
        for (Rule r : RuleStore.book().all())
            if (r.input.testBlock(block, States::blockHasTag)
                    || r.output.all().stream().anyMatch(o -> o.block().equals(block))) lines.add(line(r));
        for (Booster b : RuleStore.book().boosters())
            if (b.block.testBlock(block, States::blockHasTag)) lines.add(line(b));
        if (lines.isEmpty()) return Say.fail(c, "attunement.command.no_rules");
        Say.info(c, "attunement.command.found", lines.size(), IdNames.of("block", block));
        lines.forEach(l -> Say.info(c, l));
        return lines.size();
    }

    private static int info(CommandContext<CommandSourceStack> c) throws EditException {
        String id = Args.id(c, "id");
        List<RuleStore.Definition> all = RuleEdits.definitions(id);
        RuleStore.Definition last = all.get(all.size() - 1);
        JsonObject full = RuleEdits.full(id);
        Say.info(c, Component.literal(id).withStyle(ChatFormatting.BOLD));
        Say.info(c, Component.literal(last.file()).withStyle(ChatFormatting.GRAY));
        if (all.size() > 1)
            Say.info(
                    c,
                    Component.translatable(
                                    "attunement.command.replaces",
                                    all.get(all.size() - 2).file())
                            .withStyle(ChatFormatting.GRAY));
        String why = RuleStore.loaded().skipped.get(id);
        boolean off = "disabled".equals(why);
        if (why != null)
            Say.info(c, Component.translatable("attunement.command.off", why).withStyle(ChatFormatting.YELLOW));
        if (RuleStore.book().isBroken(id))
            Say.info(c, Component.translatable("attunement.command.broken").withStyle(ChatFormatting.RED));
        for (RuleStore.Problem p : RuleStore.loaded().problems)
            if (p.rule().equals(id))
                Say.info(
                        c,
                        Component.literal(p.message())
                                .withStyle(p.error() ? ChatFormatting.RED : ChatFormatting.YELLOW));
        String json = new GsonBuilder()
                .setPrettyPrinting()
                .disableHtmlEscaping()
                .create()
                .toJson(full);
        String[] lines = json.split("\n");
        Say.info(
                c,
                Component.literal(
                        lines.length <= MAX_LINES
                                ? json
                                : String.join("\n", List.of(lines).subList(0, MAX_LINES)) + "\n..."));
        MutableComponent buttons = Say.click(
                Component.translatable("attunement.command.copy_json"), ClickEvent.Action.COPY_TO_CLIPBOARD, json);
        if (Access.edit(c.getSource())) {
            buttons.append(" ").append(Say.suggest("attunement.command.change", "/attunement set " + id + " "));
            buttons.append(" ")
                    .append(Say.suggest(
                            off ? "attunement.command.enable" : "attunement.command.disable",
                            "/attunement " + (off ? "enable " : "disable ") + id));
            if (RuleEdits.isOwn(id, last))
                buttons.append(" ").append(Say.suggest("attunement.command.remove", "/attunement remove " + id));
        }
        return Say.info(c, buttons);
    }

    private static int errors(CommandContext<CommandSourceStack> c, int page) {
        RuleStore.Loaded l = RuleStore.loaded();
        if (l.problems.isEmpty() && l.skipped.isEmpty()) return Say.info(c, "attunement.command.no_errors");
        if (page == 1 && !l.skipped.isEmpty()) {
            MutableComponent tip = Component.empty();
            l.skipped.entrySet().stream().limit(40).forEach(e -> tip.append(e.getKey() + ": " + e.getValue() + "\n"));
            Say.info(
                    c,
                    Say.hover(
                            Component.translatable("attunement.command.inactive", l.skipped.size())
                                    .withStyle(ChatFormatting.DARK_GRAY),
                            tip));
        }
        return Say.page(
                c,
                "errors",
                page,
                l.problems,
                p -> Component.literal(p.file())
                        .withStyle(ChatFormatting.GRAY)
                        .append("\n  ")
                        .append(Component.literal(p.message())
                                .withStyle(p.error() ? ChatFormatting.RED : ChatFormatting.YELLOW)));
    }
}
