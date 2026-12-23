package nl.rickscreations.attunement;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.Tags;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.Names;

/** Names a player knows, for the ids in rules. What the game has no name for is made readable. */
public final class IdNames {
    /** More than this many are not listed one by one. */
    private static final int MOST = 6;

    private IdNames() {}

    public static MutableComponent of(Names names) {
        List<String> ids = names.ids();
        MutableComponent all = Component.empty();
        for (int i = 0; i < Math.min(MOST, ids.size()); i++) {
            if (i > 0) all.append(" / ");
            all.append(of(names.kind(), ids.get(i)));
        }
        return ids.size() > MOST ? all.append(" / ...") : all;
    }

    public static MutableComponent of(String kind, String id) {
        if (id.startsWith("#")) return tag(kind, id.substring(1));
        return switch (kind) {
            case "block" -> block(BlockRef.parse(id));
            case "item" -> known(BuiltInRegistries.ITEM, id, i -> i.getDescription());
            case "fluid" ->
                known(BuiltInRegistries.FLUID, id, f -> f.getFluidType().getDescription());
            case "entity" -> known(BuiltInRegistries.ENTITY_TYPE, id, e -> e.getDescription());
            case "effect" -> known(BuiltInRegistries.MOB_EFFECT, id, e -> e.getDisplayName());
            case "biome", "dimension", "structure" -> translated(kind, id);
            case "mod" ->
                Component.literal(ModList.get()
                        .getModContainerById(id)
                        .map(m -> m.getModInfo().getDisplayName())
                        .orElse(readable(id)));
            case "difficulty" -> Component.translatable("options.difficulty." + id);
            case "game_mode" -> Component.translatable("selectWorld.gameMode." + id);
            case "side", "weather" -> Component.translatable("attunement." + kind + "." + id);
            case "game_rule" -> gameRule(id);
            default -> Component.literal(readable(id));
        };
    }

    private interface Namer<T> {
        Component name(T thing);
    }

    private static <T> MutableComponent known(Registry<T> registry, String id, Namer<T> namer) {
        return registry.getOptional(ResourceLocation.parse(id))
                .map(x -> namer.name(x).copy())
                .orElseGet(() -> Component.literal(readable(id)));
    }

    private static MutableComponent block(BlockRef block) {
        MutableComponent name = known(BuiltInRegistries.BLOCK, block.id(), b -> b.getName());
        if (block.props().isEmpty()) return name;
        String state = block.props().entrySet().stream()
                .map(e -> e.getKey().replace('_', ' ') + ": " + e.getValue().replace('_', ' '))
                .collect(Collectors.joining(", "));
        return name.append(" (" + state + ")");
    }

    private static MutableComponent tag(String kind, String id) {
        ResourceLocation at = ResourceLocation.parse(id);
        String key = Tags.getTagTranslationKey(
                kind.equals("block")
                        ? TagKey.create(Registries.BLOCK, at)
                        : kind.equals("fluid")
                                ? TagKey.create(Registries.FLUID, at)
                                : TagKey.create(Registries.ITEM, at));
        return Component.translatable("attunement.tag", Component.translatableWithFallback(key, readable(id)));
    }

    /** The usual key, such as biome.minecraft.plains. Many mods name their dimensions like this too. */
    private static MutableComponent translated(String kind, String id) {
        return Component.translatableWithFallback(ResourceLocation.parse(id).toLanguageKey(kind), readable(id));
    }

    private static MutableComponent gameRule(String rule) {
        int is = rule.indexOf('=');
        String name = is < 0 ? rule : rule.substring(0, is);
        return Component.translatableWithFallback("gamerule." + name, name)
                .append(is < 0 ? "" : ": " + rule.substring(is + 1));
    }

    /** minecraft:the_nether becomes The Nether, c:ingots/iron becomes Iron Ingots. */
    public static String readable(String id) {
        List<String> parts =
                new ArrayList<>(List.of(id.substring(id.indexOf(':') + 1).split("/")));
        return parts.reversed().stream()
                .flatMap(p -> Arrays.stream(p.split("_")))
                .filter(w -> !w.isEmpty())
                .map(w -> Character.toUpperCase(w.charAt(0)) + w.substring(1))
                .collect(Collectors.joining(" "));
    }
}
