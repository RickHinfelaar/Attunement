package nl.rickscreations.attunement.loader;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.resources.ResourceLocation;

/** Suggests ids. The game only finds its own ones when someone leaves out the part before the colon, this finds all. */
public final class Suggest {
    private Suggest() {}

    public static CompletableFuture<Suggestions> ids(Iterable<ResourceLocation> ids, SuggestionsBuilder b) {
        return ids(ids, b, "");
    }

    public static CompletableFuture<Suggestions> ids(Stream<ResourceLocation> ids, SuggestionsBuilder b) {
        return ids(ids::iterator, b, "");
    }

    public static CompletableFuture<Suggestions> ids(
            Stream<ResourceLocation> ids, SuggestionsBuilder b, String prefix) {
        return ids(ids::iterator, b, prefix);
    }

    private static CompletableFuture<Suggestions> ids(
            Iterable<ResourceLocation> ids, SuggestionsBuilder b, String prefix) {
        String typed = b.getRemaining().toLowerCase(Locale.ROOT);
        String start = typed.startsWith(prefix) ? typed.substring(prefix.length()) : typed;
        // Something else was typed than what these begin with.
        if (!typed.isEmpty() && !typed.startsWith(prefix)) return b.buildFuture();
        for (ResourceLocation id : ids)
            if (start.isEmpty()
                    || SharedSuggestionProvider.matchesSubStr(start, id.toString())
                    || start.indexOf(':') < 0 && SharedSuggestionProvider.matchesSubStr(start, id.getPath()))
                b.suggest(prefix + id);
        return b.buildFuture();
    }
}
