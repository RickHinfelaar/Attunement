package nl.rickscreations.attunement.command;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ParsedCommandNode;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.blocks.BlockPredicateArgument;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import nl.rickscreations.attunement.core.json.JsonPath;
import nl.rickscreations.attunement.core.json.JsonView;
import nl.rickscreations.attunement.core.json.RuleException;
import nl.rickscreations.attunement.core.rule.Fields;
import nl.rickscreations.attunement.rules.EditException;
import nl.rickscreations.attunement.rules.RuleEdits;
import nl.rickscreations.attunement.rules.RuleStore;
import nl.rickscreations.attunement.world.States;

/** What people type after a command, and what the game suggests there. */
final class Args {
    private Args() {}

    /** The text of an argument as it was typed. */
    private static String typed(CommandContext<CommandSourceStack> c, String name) {
        for (ParsedCommandNode<CommandSourceStack> n : c.getNodes())
            if (n.getNode().getName().equals(name)) return n.getRange().get(c.getInput());
        // The nodes of a redirect belong to its parent. We have none, so this does not happen.
        throw new IllegalArgumentException(name);
    }

    // ---- rule ids ----

    static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> rule() {
        return Commands.argument("id", ResourceLocationArgument.id()).suggests(Args::suggestRules);
    }

    private static CompletableFuture<Suggestions> suggestRules(
            CommandContext<CommandSourceStack> c, SuggestionsBuilder b) {
        return SharedSuggestionProvider.suggestResource(
                RuleStore.loaded().definitions.keySet().stream()
                        .map(ResourceLocation::tryParse)
                        .filter(java.util.Objects::nonNull),
                b);
    }

    /** An id without a namespace is one of the config folder. */
    static String id(CommandContext<CommandSourceStack> c, String name) {
        String id = typed(c, name);
        return id.indexOf(':') < 0 ? "config:" + id : id;
    }

    // ---- places ----

    static BlockPos looking(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        HitResult h = p.pick(8, 1, false);
        return h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK
                ? b.getBlockPos()
                : p.blockPosition().below();
    }

    // ---- blocks ----

    /** A place for a block: written out, or "hand" or "look". Tags too, when asked for. */
    static void addBlock(
            ArgumentBuilder<CommandSourceStack, ?> to,
            String name,
            CommandBuildContext context,
            boolean tags,
            Consumer<ArgumentBuilder<CommandSourceStack, ?>> next) {
        List<ArgumentBuilder<CommandSourceStack, ?>> ways = List.of(
                Commands.literal("hand"),
                Commands.literal("look"),
                tags
                        ? Commands.argument(name, BlockPredicateArgument.blockPredicate(context))
                        : Commands.argument(name, BlockStateArgument.block(context)));
        for (var way : ways) {
            next.accept(way);
            to.then(way);
        }
    }

    /** What {@link #addBlock} read, as a rule writes it. The place counts from the first word of the command. */
    static String block(CommandContext<CommandSourceStack> c, int place) throws EditException, CommandSyntaxException {
        return named(c, c.getNodes().get(place).getRange().get(c.getInput()));
    }

    private static String named(CommandContext<CommandSourceStack> c, String s)
            throws EditException, CommandSyntaxException {
        if (s.equals("look"))
            return id(c.getSource().getLevel().getBlockState(looking(c)).getBlock());
        if (!s.equals("hand")) return s;
        if (c.getSource().getPlayerOrException().getMainHandItem().getItem() instanceof BlockItem item)
            return id(item.getBlock());
        throw new EditException("attunement.edit.no_block_in_hand");
    }

    private static String id(net.minecraft.world.level.block.Block b) {
        return BuiltInRegistries.BLOCK.getKey(b).toString();
    }

    static CompletableFuture<Suggestions> suggestBlocks(SuggestionsBuilder b, boolean tags) {
        String typed = b.getRemaining();
        if (typed.startsWith("#")) return tags ? tags(b, BuiltInRegistries.BLOCK) : b.buildFuture();
        for (String s : new String[] {"hand", "look"}) if (s.startsWith(typed)) b.suggest(s);
        return SharedSuggestionProvider.suggestResource(BuiltInRegistries.BLOCK.keySet(), b);
    }

    /** The value for a field. "hand" and "look" work wherever a block or item belongs. */
    static JsonElement fieldValue(CommandContext<CommandSourceStack> c) throws EditException, CommandSyntaxException {
        JsonElement value = value(c, "value");
        if (!value.isJsonPrimitive() || !value.getAsString().matches("hand|look")) return value;
        Fields.Field f = field(c);
        if (f == null || f.kind() == null) return value;
        if (f.kind().equals("block")) return new JsonPrimitive(named(c, value.getAsString()));
        if (!f.kind().equals("item") || !value.getAsString().equals("hand")) return value;
        var item = c.getSource().getPlayerOrException().getMainHandItem();
        if (item.isEmpty()) throw new EditException("attunement.edit.no_block_in_hand");
        return new JsonPrimitive(BuiltInRegistries.ITEM.getKey(item.getItem()).toString());
    }

    private static CompletableFuture<Suggestions> tags(SuggestionsBuilder b, net.minecraft.core.Registry<?> registry) {
        return SharedSuggestionProvider.suggestResource(registry.getTagNames().map(t -> t.location()), b, "#");
    }

    // ---- fields and values ----

    static CompletableFuture<Suggestions> suggestFields(CommandContext<CommandSourceStack> c, SuggestionsBuilder b) {
        String typed = b.getRemaining();
        int dot = typed.lastIndexOf('.');
        String start = typed.substring(0, dot + 1);
        for (String name : fields(c, dot < 0 ? "" : typed.substring(0, dot)).keySet())
            if ((start + name).startsWith(typed)) b.suggest(start + name);
        return b.buildFuture();
    }

    /** Only the fields that are there. */
    static CompletableFuture<Suggestions> suggestPresent(CommandContext<CommandSourceStack> c, SuggestionsBuilder b) {
        String typed = b.getRemaining();
        int dot = typed.lastIndexOf('.');
        try {
            JsonElement at = RuleEdits.full(id(c, "id"));
            if (dot > 0) at = JsonPath.of(typed.substring(0, dot)).get(at);
            Stream<String> names = at instanceof JsonObject o
                    ? o.keySet().stream()
                    : at != null && at.isJsonArray()
                            ? Stream.iterate(0, i -> i + 1)
                                    .limit(at.getAsJsonArray().size())
                                    .map(String::valueOf)
                            : Stream.empty();
            names.map(n -> typed.substring(0, dot + 1) + n)
                    .filter(n -> n.startsWith(typed))
                    .forEach(b::suggest);
        } catch (EditException | RuleException e) {
            // Nothing to suggest for a rule that is not there.
        }
        return b.buildFuture();
    }

    private static Map<String, Fields.Field> fields(CommandContext<CommandSourceStack> c, String path) {
        try {
            return Fields.below(RuleEdits.full(id(c, "id")), path, States.IDS);
        } catch (EditException | RuleException e) {
            return Map.of();
        }
    }

    private static Fields.Field field(CommandContext<CommandSourceStack> c) {
        try {
            return Fields.at(RuleEdits.full(id(c, "id")), StringArgumentType.getString(c, "field"), States.IDS);
        } catch (EditException | RuleException e) {
            return null;
        }
    }

    static CompletableFuture<Suggestions> suggestValues(CommandContext<CommandSourceStack> c, SuggestionsBuilder b) {
        Fields.Field f = field(c);
        if (f == null) return b.buildFuture();
        if (!f.values().isEmpty()) return SharedSuggestionProvider.suggest(f.values(), b);
        if (f.kind() == null) return b.buildFuture();
        return switch (f.kind()) {
            case "block" -> suggestBlocks(b, true);
            case "item" -> ids(b, BuiltInRegistries.ITEM);
            case "entity" -> ids(b, BuiltInRegistries.ENTITY_TYPE);
            case "fluid" -> ids(b, BuiltInRegistries.FLUID);
            case "dimension" ->
                SharedSuggestionProvider.suggestResource(
                        c.getSource().levels().stream().map(k -> k.location()), b);
            case "biome" -> ids(b, c.getSource().registryAccess().registryOrThrow(Registries.BIOME));
            case "structure" -> ids(b, c.getSource().registryAccess().registryOrThrow(Registries.STRUCTURE));
            case "time" -> SharedSuggestionProvider.suggest(List.of("5s", "10s", "30s", "1m", "5m"), b);
            default ->
                SharedSuggestionProvider.suggestResource(
                        States.IDS.all(f.kind()).stream().map(ResourceLocation::parse), b);
        };
    }

    private static CompletableFuture<Suggestions> ids(SuggestionsBuilder b, net.minecraft.core.Registry<?> registry) {
        return b.getRemaining().startsWith("#")
                ? tags(b, registry)
                : SharedSuggestionProvider.suggestResource(registry.keySet(), b);
    }

    /** JSON, where quotes may be left out: 20s, #minecraft:logs and {item:'diamond'} are all fine. */
    static JsonElement value(CommandContext<CommandSourceStack> c, String name) throws EditException {
        String s = StringArgumentType.getString(c, name).strip();
        String field = s.length() > 60 ? s.substring(0, 60) + "..." : s;
        if (s.length() > 32_000) throw new EditException("attunement.edit.bad_json", field, "too long");
        boolean json = s.matches("(?s)[{\\[\"'].*|true|false|-?[0-9]+(\\.[0-9]+)?");
        if (!json) return new JsonPrimitive(s);
        try {
            return JsonParser.parseString(s);
        } catch (JsonParseException e) {
            Throwable t = e.getCause() == null ? e : e.getCause();
            throw new EditException(
                    "attunement.edit.bad_json",
                    field,
                    String.valueOf(t.getMessage()).replaceAll("(?s)\\s*(at line|See http).*", ""));
        }
    }

    static JsonObject object(CommandContext<CommandSourceStack> c, String name) throws EditException {
        if (value(c, name) instanceof JsonObject o) return o;
        throw new EditException("attunement.edit.need_object");
    }

    /** True when a text can be a duration. */
    static JsonElement duration(CommandContext<CommandSourceStack> c, String name) throws EditException {
        JsonElement e = value(c, name);
        try {
            JsonView.ticks(e, "duration");
        } catch (RuleException x) {
            throw new EditException(net.minecraft.network.chat.Component.literal(x.getMessage()));
        }
        return e;
    }
}
