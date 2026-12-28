package nl.rickscreations.attunement.world;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * This version of the game has other names for its game rules. A rule file is the same for every version, so both the old
 * and the new names work. The list is the one the game uses for old worlds.
 */
final class GameRuleNames {
    private record Now(String id, boolean opposite) {}

    private static final Map<String, Now> OLD = new HashMap<>();

    static {
        same("allowEnteringNetherUsingPortals", "allow_entering_nether_using_portals");
        same("announceAdvancements", "show_advancement_messages");
        same("blockExplosionDropDecay", "block_explosion_drop_decay");
        same("commandBlockOutput", "command_block_output");
        same("enableCommandBlocks", "command_blocks_work");
        same("commandBlocksEnabled", "command_blocks_work");
        same("commandModificationBlockLimit", "max_block_modifications");
        not("disableElytraMovementCheck", "elytra_movement_check");
        not("disablePlayerMovementCheck", "player_movement_check");
        not("disableRaids", "raids");
        same("doDaylightCycle", "advance_time");
        same("doEntityDrops", "entity_drops");
        same("doImmediateRespawn", "immediate_respawn");
        same("doInsomnia", "spawn_phantoms");
        same("doLimitedCrafting", "limited_crafting");
        same("doMobLoot", "mob_drops");
        same("doMobSpawning", "spawn_mobs");
        same("doPatrolSpawning", "spawn_patrols");
        same("doTileDrops", "block_drops");
        same("doTraderSpawning", "spawn_wandering_traders");
        same("doVinesSpread", "spread_vines");
        same("doWardenSpawning", "spawn_wardens");
        same("doWeatherCycle", "advance_weather");
        same("drowningDamage", "drowning_damage");
        same("enderPearlsVanishOnDeath", "ender_pearls_vanish_on_death");
        same("fallDamage", "fall_damage");
        same("fireDamage", "fire_damage");
        same("forgiveDeadPlayers", "forgive_dead_players");
        same("freezeDamage", "freeze_damage");
        same("globalSoundEvents", "global_sound_events");
        same("keepInventory", "keep_inventory");
        same("lavaSourceConversion", "lava_source_conversion");
        same("locatorBar", "locator_bar");
        same("logAdminCommands", "log_admin_commands");
        same("maxCommandChainLength", "max_command_sequence_length");
        same("maxCommandForkCount", "max_command_forks");
        same("maxEntityCramming", "max_entity_cramming");
        same("minecartMaxSpeed", "max_minecart_speed");
        same("mobExplosionDropDecay", "mob_explosion_drop_decay");
        same("mobGriefing", "mob_griefing");
        same("naturalRegeneration", "natural_health_regeneration");
        same("playersNetherPortalCreativeDelay", "players_nether_portal_creative_delay");
        same("playersNetherPortalDefaultDelay", "players_nether_portal_default_delay");
        same("playersSleepingPercentage", "players_sleeping_percentage");
        same("projectilesCanBreakBlocks", "projectiles_can_break_blocks");
        same("pvp", "pvp");
        same("randomTickSpeed", "random_tick_speed");
        same("reducedDebugInfo", "reduced_debug_info");
        same("sendCommandFeedback", "send_command_feedback");
        same("showDeathMessages", "show_death_messages");
        same("snowAccumulationHeight", "max_snow_accumulation_height");
        same("spawnMonsters", "spawn_monsters");
        same("spawnRadius", "respawn_radius");
        same("spawnerBlocksEnabled", "spawner_blocks_work");
        same("spectatorsGenerateChunks", "spectators_generate_chunks");
        same("tntExplodes", "tnt_explodes");
        same("tntExplosionDropDecay", "tnt_explosion_drop_decay");
        same("universalAnger", "universal_anger");
        same("waterSourceConversion", "water_source_conversion");
    }

    private GameRuleNames() {}

    private static void same(String old, String now) {
        OLD.put(old, new Now(now, false));
    }

    private static void not(String old, String now) {
        OLD.put(old, new Now(now, true));
    }

    /** Null when there is no such game rule. */
    static String value(GameRules rules, String name) {
        // These two became one number: how far from a player fire spreads, with -1 for everywhere.
        if (name.equals("doFireTick"))
            return String.valueOf(rules.get(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER) != 0);
        if (name.equals("allowFireTicksAwayFromPlayer"))
            return String.valueOf(rules.get(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER) < 0);
        Now now = OLD.get(name);
        Identifier id = Identifier.tryParse(now == null ? name : now.id);
        GameRule<?> rule = id == null ? null : BuiltInRegistries.GAME_RULE.getValue(id);
        if (rule == null) return null;
        String value = rules.getAsString(rule);
        return now != null && now.opposite ? String.valueOf(!Boolean.parseBoolean(value)) : value;
    }
}
