package nl.rickscreations.attunement.command;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import nl.rickscreations.attunement.IdNames;
import nl.rickscreations.attunement.Texts;
import nl.rickscreations.attunement.core.charge.Charge;
import nl.rickscreations.attunement.core.charge.Placement;
import nl.rickscreations.attunement.core.condition.Condition;
import nl.rickscreations.attunement.core.condition.Conditions;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.engine.BlockHost;
import nl.rickscreations.attunement.engine.LevelCharges;
import nl.rickscreations.attunement.rules.RuleStore;
import nl.rickscreations.attunement.world.States;

/** Looking at blocks in the world, and moving them along by hand. */
final class BlockCommands {
    /** The same as /fill. */
    private static final int MAX_AREA = 32_768;

    private BlockCommands() {}

    static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("inspect")
                .executes(c -> inspect(c, Args.looking(c)))
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(c -> inspect(c, BlockPosArgument.getLoadedBlockPos(c, "pos")))));
        root.then(Commands.literal("stats").executes(BlockCommands::stats));
        root.then(Commands.literal("speed")
                .executes(BlockCommands::speed)
                .then(Commands.argument("multiplier", DoubleArgumentType.doubleArg(0, 1000))
                        .executes(BlockCommands::setSpeed)));
        root.then(area(Commands.literal("start"), "attunement.command.no_match", BlockCommands::start));
        root.then(area(
                Commands.literal("finish"),
                "attunement.command.not_charging",
                (c, p) -> charges(c).progress(p, 1)));
        root.then(area(
                Commands.literal("reset"),
                "attunement.command.not_charging",
                (c, p) -> charges(c).reset(p)));
        root.then(Commands.literal("progress")
                .then(area(
                        Commands.argument("percent", DoubleArgumentType.doubleArg(0, 100)),
                        "attunement.command.not_charging",
                        (c, p) -> charges(c).progress(p, DoubleArgumentType.getDouble(c, "percent") / 100))));
    }

    private static LevelCharges charges(CommandContext<CommandSourceStack> c) {
        return LevelCharges.of(c.getSource().getLevel());
    }

    /** Works on the block someone looks at, on one position, or on everything between two. */
    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T area(
            T command, String nothing, BiPredicate<CommandContext<CommandSourceStack>, BlockPos> change) {
        return command.executes(c -> {
                    BlockPos p = Args.looking(c);
                    return each(c, p, p, nothing, change);
                })
                .then(Commands.argument("from", BlockPosArgument.blockPos())
                        .executes(c -> {
                            BlockPos p = BlockPosArgument.getLoadedBlockPos(c, "from");
                            return each(c, p, p, nothing, change);
                        })
                        .then(Commands.argument("to", BlockPosArgument.blockPos())
                                .executes(c -> each(
                                        c,
                                        BlockPosArgument.getLoadedBlockPos(c, "from"),
                                        BlockPosArgument.getLoadedBlockPos(c, "to"),
                                        nothing,
                                        change))));
    }

    private static int each(
            CommandContext<CommandSourceStack> c,
            BlockPos from,
            BlockPos to,
            String nothing,
            BiPredicate<CommandContext<CommandSourceStack>, BlockPos> change) {
        BoundingBox box = BoundingBox.fromCorners(from, to);
        long size = (long) box.getXSpan() * box.getYSpan() * box.getZSpan();
        if (size > MAX_AREA) return Say.fail(c, "attunement.command.too_large", MAX_AREA, size);
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(from, to))
            if (c.getSource().getLevel().isLoaded(p) && change.test(c, p.immutable())) n++;
        if (n == 0) return Say.fail(c, nothing);
        Say.info(c, "attunement.command.blocks", n);
        return n;
    }

    /** As if whoever runs the command placed it. */
    private static boolean start(CommandContext<CommandSourceStack> c, BlockPos p) {
        ServerPlayer player = c.getSource().getPlayer();
        LevelCharges l = charges(c);
        l.placedBy(
                p,
                new Placement(
                        Placement.Source.PLAYER,
                        Dir.UP,
                        States.ref(c.getSource().getLevel().getBlockState(p.below())),
                        player == null ? null : player.getUUID().toString(),
                        false));
        return l.get(p) != null;
    }

    private static int speed(CommandContext<CommandSourceStack> c) {
        return Say.info(c, "attunement.command.speed", Texts.number(LevelCharges.testSpeed));
    }

    private static int setSpeed(CommandContext<CommandSourceStack> c) {
        LevelCharges.testSpeed = DoubleArgumentType.getDouble(c, "multiplier");
        c.getSource().getServer().getAllLevels().forEach(l -> LevelCharges.of(l).resendAll());
        return speed(c);
    }

    private static int stats(CommandContext<CommandSourceStack> c) {
        LevelCharges l = charges(c);
        return Say.info(
                c,
                "attunement.command.stats",
                l.size(),
                l.lastSteps,
                String.format(Locale.ROOT, "%.3f", l.lastNanos / 1e6));
    }

    // ---- inspect ----

    private static int inspect(CommandContext<CommandSourceStack> c, BlockPos pos) {
        LevelCharges charges = charges(c);
        Charge charge = charges.get(pos);
        BlockHost host = charges.host(pos, charge);
        BlockRef block = host.current();
        // A tracked block may already show a stage. Its rules belong to the block it started as.
        BlockRef base = charge != null && charge.original != null ? charge.original : block;
        Say.info(c, "attunement.command.block", IdNames.of("block", block.toString()), pos.toShortString());
        if (charge == null) Say.info(c, "attunement.command.not_tracked");
        else state(c, charge, charges);
        List<Rule> rules = RuleStore.book().forBlock(base.id(), States::blockHasTag);
        for (Rule r : rules) Say.info(c, verdict(r, base, charge, host));
        if (rules.isEmpty()) Say.info(c, "attunement.command.no_rules");
        return rules.size();
    }

    /** Where it came from and how far it is. */
    private static void state(CommandContext<CommandSourceStack> c, Charge charge, LevelCharges charges) {
        Placement p = charge.placement;
        Say.info(
                c,
                "attunement.command.placed",
                Component.translatable("attunement.source." + p.source().name().toLowerCase(Locale.ROOT)),
                p.face() == null ? "-" : IdNames.of("side", p.face().id()),
                p.against() == null ? "-" : IdNames.of("block", p.against().id()));
        if (charge.rule != null) {
            boolean waiting = charge.phase == Charge.Phase.CHARGING && charge.rate <= 0;
            double done = charge.progressAt(c.getSource().getLevel().getGameTime(), charges.speed()) / charge.total;
            Say.info(
                    c,
                    "attunement.command.progress",
                    charge.rule,
                    Math.round(done * 100),
                    Component.translatable("attunement.phase."
                            + (waiting ? "waiting" : charge.phase.name().toLowerCase(Locale.ROOT))));
        }
        if (charge.boosted != 1) Say.info(c, "attunement.command.boosted", Texts.number(charge.boosted));
    }

    /** Whether a rule fits here, with a line for everything that decides it. */
    private static Component verdict(Rule r, BlockRef base, Charge charge, BlockHost host) {
        MutableComponent why = Component.empty();
        boolean input = r.input.test(base, host), source = charge == null || r.accepts(charge.placement.source());
        if (!input)
            why.append("\n   ")
                    .append(Component.translatable("attunement.command.wrong_state", IdNames.of(r.input.names())));
        if (!source) why.append("\n   ").append(Component.translatable("attunement.command.wrong_source"));
        boolean ok = input && source;
        if (r.when instanceof Conditions.All all)
            for (Condition x : all.parts()) {
                boolean holds = holds(x, host);
                ok &= holds;
                why.append("\n   ")
                        .append(Component.literal(holds ? "+ " : "- ")
                                .append(Texts.of(x.describe()))
                                .withStyle(holds ? ChatFormatting.DARK_GREEN : ChatFormatting.RED));
            }
        return Component.literal((ok ? "[yes] " : "[no] ") + r.id + " -> ")
                .append(ViewCommands.outputs(r))
                .withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.GRAY)
                .append(why);
    }

    private static boolean holds(Condition x, BlockHost host) {
        try {
            return x.test(host);
        } catch (RuntimeException e) {
            // A condition of another mod may fail. The engine switches such a rule off.
            return false;
        }
    }
}
