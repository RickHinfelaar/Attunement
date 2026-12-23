package nl.rickscreations.attunement.loader;

import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** What the loader knows: installed mods and folders. */
public final class Mods {
    private Mods() {}

    public static boolean isLoaded(String id) {
        return FabricLoader.getInstance().isModLoaded(id);
    }

    /** The name in the mod list, or the other one when it is not there. */
    public static String name(String id, String otherwise) {
        return FabricLoader.getInstance()
                .getModContainer(id)
                .map(m -> m.getMetadata().getName())
                .orElse(otherwise);
    }

    public static Path configFolder() {
        return FabricLoader.getInstance().getConfigDir();
    }

    public static Path gameFolder() {
        return FabricLoader.getInstance().getGameDir();
    }
}
