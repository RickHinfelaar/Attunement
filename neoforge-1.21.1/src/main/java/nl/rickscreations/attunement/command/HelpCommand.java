package nl.rickscreations.attunement.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** /attunement help, by subject. Every line can be clicked to try it. */
public final class HelpCommand {
    /** Subject to examples. Each has a text at attunement.help.subject.number. */
    public static final Map<String, List<String>> SUBJECTS = new LinkedHashMap<>();

    static {
        SUBJECTS.put(
                "rules",
                List.of(
                        "add my_rule minecraft:dirt minecraft:clay 20s",
                        "add my_rule look hand",
                        "booster my_boost minecraft:gold_block 2",
                        "copy my_rule other_rule",
                        "disable attunement:defaults/overworld",
                        "remove my_rule",
                        "undo"));
        SUBJECTS.put(
                "fields",
                List.of(
                        "set my_rule duration 1m",
                        "set my_rule when.time night",
                        "set my_rule feed {item:'diamond',count:2}",
                        "set my_rule on_finish.+ {type:'xp',amount:5}",
                        "unset my_rule when.time"));
        SUBJECTS.put("look", List.of("list", "find look", "info my_rule", "inspect", "errors", "stats"));
        SUBJECTS.put("blocks", List.of("start", "progress 50", "finish", "reset", "speed 10"));
        SUBJECTS.put(
                "settings",
                List.of(
                        "preset performance",
                        "config",
                        "config speed_multiplier 2",
                        "config speed_multiplier default"));
        SUBJECTS.put("files", List.of("export my_pack", "import my_pack", "reload"));
    }

    private HelpCommand() {}

    static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        var help = Commands.literal("help").executes(c -> show(c, ""));
        for (String s : SUBJECTS.keySet()) help.then(Commands.literal(s).executes(c -> show(c, s)));
        root.then(help);
    }

    static int show(CommandContext<CommandSourceStack> c, String subject) {
        if (subject.isEmpty()) {
            Say.info(c, "attunement.help.title");
            for (String s : SUBJECTS.keySet())
                Say.info(
                        c,
                        Say.run(Component.literal("  " + s), "/attunement help " + s)
                                .append(Component.literal("  ")
                                        .append(Component.translatable("attunement.help." + s))
                                        .withStyle(ChatFormatting.GRAY)));
            return SUBJECTS.size();
        }
        Say.info(c, Component.translatable("attunement.help." + subject).withStyle(ChatFormatting.BOLD));
        int i = 0;
        for (String example : SUBJECTS.get(subject)) {
            String command = "/attunement " + example;
            Say.info(
                    c,
                    Say.click(
                                    Component.literal(command),
                                    net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND,
                                    command)
                            .append(Component.literal("\n    ")
                                    .append(Component.translatable("attunement.help." + subject + "." + i++))
                                    .withStyle(ChatFormatting.GRAY)));
        }
        return i;
    }
}
