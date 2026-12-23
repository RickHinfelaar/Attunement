package nl.rickscreations.attunement.rules;

import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.loading.FMLPaths;
import nl.rickscreations.attunement.engine.LevelCharges;
import nl.rickscreations.attunement.net.Net;

/** Tells everyone that the rules are different now. */
public final class RuleSync {
    private RuleSync() {}

    public static void all(MinecraftServer server) {
        RuleReport.checkDimensions(server);
        server.getPlayerList().getPlayers().forEach(Net::sendRules);
        server.getAllLevels().forEach(l -> LevelCharges.of(l).rulesChanged());
    }

    /** Uses the files as they are on disk now, without reloading anything else in the game. */
    public static void reload(MinecraftServer server) {
        RuleStore.load(RuleStore.readAll(
                server.getResourceManager(), FMLPaths.CONFIGDIR.get().resolve("attunement")));
        all(server);
    }

    /** Reads the same files again after a setting changed. */
    public static void settingsChanged(MinecraftServer server) {
        RuleStore.load(RuleStore.sources());
        all(server);
    }
}
