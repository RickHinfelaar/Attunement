package nl.rickscreations.attunement.world;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

/** Tag keys by name. Making one takes longer than asking it something. */
final class Tags {
    private static final Map<ResourceKey<?>, Map<String, TagKey<?>>> KEYS = new ConcurrentHashMap<>();

    private Tags() {}

    @SuppressWarnings("unchecked")
    static <T> TagKey<T> of(ResourceKey<? extends Registry<T>> registry, String id) {
        return (TagKey<T>) KEYS.computeIfAbsent(registry, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(id, k -> TagKey.create(registry, ResourceLocation.parse(k)));
    }
}
