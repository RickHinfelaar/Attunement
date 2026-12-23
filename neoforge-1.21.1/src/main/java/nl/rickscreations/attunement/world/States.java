package nl.rickscreations.attunement.world;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.fml.ModList;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.IdCheck;

/** Translates between game objects and the ids the core works with. */
public final class States {
    private static final Map<BlockState, BlockRef> REFS = new ConcurrentHashMap<>();

    private States() {}

    public static BlockRef ref(BlockState s) {
        return REFS.computeIfAbsent(s, States::make);
    }

    private static BlockRef make(BlockState s) {
        Map<String, String> m = new TreeMap<>();
        for (Property<?> p : s.getProperties()) m.put(p.getName(), name(s, p));
        return new BlockRef(BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString(), m);
    }

    private static <T extends Comparable<T>> String name(BlockState s, Property<T> p) {
        return p.getName(s.getValue(p));
    }

    /** Null when the block no longer exists. Unknown properties are skipped. */
    public static BlockState state(BlockRef r) {
        ResourceLocation id = ResourceLocation.tryParse(r.id());
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return null;
        Block b = BuiltInRegistries.BLOCK.get(id);
        BlockState s = b.defaultBlockState();
        for (Map.Entry<String, String> e : r.props().entrySet()) {
            Property<?> p = b.getStateDefinition().getProperty(e.getKey());
            if (p != null) s = with(s, p, e.getValue());
        }
        return s;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState s, Property<T> p, String v) {
        return p.getValue(v).map(x -> s.setValue(p, x)).orElse(s);
    }

    public static boolean blockHasTag(String block, String tag) {
        ResourceLocation b = ResourceLocation.tryParse(block);
        return b != null
                && BuiltInRegistries.BLOCK.get(b).builtInRegistryHolder().is(Tags.of(Registries.BLOCK, tag));
    }

    public static final IdCheck IDS = new IdCheck() {
        private net.minecraft.core.Registry<?> registry(String kind) {
            return switch (kind) {
                case "block" -> BuiltInRegistries.BLOCK;
                case "item" -> BuiltInRegistries.ITEM;
                case "entity" -> BuiltInRegistries.ENTITY_TYPE;
                case "fluid" -> BuiltInRegistries.FLUID;
                case "sound" -> BuiltInRegistries.SOUND_EVENT;
                case "particle" -> BuiltInRegistries.PARTICLE_TYPE;
                case "effect" -> BuiltInRegistries.MOB_EFFECT;
                default -> null;
            };
        }

        @Override
        public boolean exists(String kind, String id) {
            var r = registry(kind);
            ResourceLocation l = ResourceLocation.tryParse(id);
            return r == null || l != null && r.containsKey(l);
        }

        @Override
        public List<String> all(String kind) {
            var r = registry(kind);
            return r == null
                    ? List.of()
                    : r.keySet().stream().map(ResourceLocation::toString).toList();
        }

        @Override
        public Map<String, List<String>> properties(String id) {
            ResourceLocation l = ResourceLocation.tryParse(id);
            if (l == null || !BuiltInRegistries.BLOCK.containsKey(l)) return null;
            Map<String, List<String>> m = new HashMap<>();
            for (Property<?> p :
                    BuiltInRegistries.BLOCK.get(l).getStateDefinition().getProperties()) m.put(p.getName(), values(p));
            return m;
        }

        private <T extends Comparable<T>> List<String> values(Property<T> p) {
            return p.getPossibleValues().stream().map(p::getName).toList();
        }

        @Override
        public boolean modLoaded(String mod) {
            return ModList.get().isLoaded(mod);
        }

        @Override
        public BlockRef defaultState(String id) {
            return ref(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState());
        }
    };
}
