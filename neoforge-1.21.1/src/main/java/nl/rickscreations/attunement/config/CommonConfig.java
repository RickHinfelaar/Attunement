package nl.rickscreations.attunement.config;

import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;
import nl.rickscreations.attunement.core.data.Ids;

/** Server and rule settings, in config/attunement-common.toml. */
public final class CommonConfig {
    public static final ModConfigSpec SPEC;

    /** Multiplies the time of the built-in rules of Attuned Stone. */
    public enum Pace {
        FAST(0.5),
        NORMAL(1),
        SLOW(4),
        VERY_SLOW(20);

        public final double factor;

        Pace(double factor) {
            this.factor = factor;
        }
    }

    public static final ModConfigSpec.EnumValue<Preset> PRESET;
    public static final ModConfigSpec.EnumValue<Pace> PACE;
    public static final ModConfigSpec.DoubleValue SPEED, MAX_BOOST, SOUND_VOLUME;
    public static final ModConfigSpec.IntValue MAX_PER_CHUNK, MAX_PER_PLAYER, COMMAND_LEVEL;
    public static final Tuned MAX_MS, STEPS_PER_TICK, SOUNDS_PER_TICK, CHECK_INTERVAL;
    /** The ones that follow the preset. */
    static final List<Tuned> TUNED;

    public static final ModConfigSpec.BooleanValue MACHINES_ARE_PLAYERS,
            DEFAULTS,
            DEFAULT_BOOSTERS,
            FALLBACK,
            COMMAND_BLOCKS,
            DEBUG;
    public static final ModConfigSpec.ConfigValue<String> FALLBACK_OUTPUT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> DIMENSIONS, DISABLED_DIMENSIONS;

    private CommonConfig() {}

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        PRESET = b.comment(
                        "How much work the server may do. It never changes what a block becomes, only how soon changes are noticed.",
                        "QUALITY: reacts fastest. BALANCED: fine for nearly everyone. PERFORMANCE: for busy servers.",
                        "MINIMAL: the least work, conditions may be noticed up to 4 seconds late.",
                        "Settings below that are not -1 win from the preset.")
                .defineEnum("preset", Preset.BALANCED);
        SPEED = b.comment("Speed of every transformation. 2 is twice as fast, 0 stops them all.")
                .defineInRange("speed_multiplier", 1.0, 0, 1000);
        DIMENSIONS = b.comment("Dimensions where blocks may transform. \"*\" means all of them.")
                .defineList(
                        "enabled_dimensions",
                        List.of("*"),
                        () -> "minecraft:overworld",
                        o -> o instanceof String s && (s.equals("*") || Ids.valid(s)));
        DISABLED_DIMENSIONS = b.comment("Dimensions where nothing transforms, even if they are enabled above.")
                .defineList(
                        "disabled_dimensions",
                        List.of(),
                        () -> "minecraft:the_end",
                        o -> o instanceof String s && Ids.valid(s));
        MAX_PER_CHUNK = b.comment("How many blocks may charge at once in one chunk. Others wait for a free spot.")
                .defineInRange("max_per_chunk", 1024, 1, 65536);
        MAX_PER_PLAYER = b.comment(
                        "How many blocks of one player may charge at once in one dimension. 0 means no limit.")
                .defineInRange("max_per_player", 0, 0, 1_000_000);
        CHECK_INTERVAL = Tuned.positive(
                b,
                PRESET,
                "check_interval",
                200,
                "Ticks between two looks at conditions, twice that while a block waits. A change right next to a block is always seen at once.",
                5,
                10,
                20,
                40);
        STEPS_PER_TICK = Tuned.whole(
                b,
                PRESET,
                "max_steps_per_tick",
                1_000_000,
                "Most block updates the engine does per tick and dimension. The rest move to the next tick, without losing time.",
                4000,
                2000,
                1000,
                500);
        MAX_MS = Tuned.number(
                b,
                PRESET,
                "max_ms_per_tick",
                50,
                "Most time per tick and dimension, in milliseconds. A tick has 50. When it is used up, the rest moves to the next tick without losing time.",
                4,
                2,
                1,
                0.5);
        SOUNDS_PER_TICK = Tuned.whole(
                b,
                PRESET,
                "max_sounds_per_tick",
                1000,
                "Most start and finish sounds per tick and dimension.",
                32,
                16,
                8,
                2);
        SOUND_VOLUME = b.comment("Volume of start and finish sounds.").defineInRange("sound_volume", 1.0, 0, 4);
        MAX_BOOST = b.comment("Most that boosters may speed anything up, whatever the rules say.")
                .defineInRange("max_boost", 100.0, 1, 1000);
        DEFAULT_BOOSTERS = b.comment("Use the built-in boosters of Attuned Stone. Needs /reload.")
                .define("default_boosters", true);
        MACHINES_ARE_PLAYERS = b.comment(
                        "Treat every new block as if a player placed it, for all rules. Not only block placers, but any",
                        "change not made by a player: pistons, commands, cobblestone generators, grass spread and growth.",
                        "To let in block placers only, use fake_players in a rule, which is on by default.")
                .define("machines_count_as_players", false);
        DEFAULTS = b.comment("Use the built-in outcomes of Attuned Stone. Needs /reload.")
                .define("default_outcomes", true);
        PACE = b.comment(
                        "How long the built-in rules of Attuned Stone take: FAST half, SLOW 4 times, VERY_SLOW 20 times as long as NORMAL. Needs /reload.")
                .defineEnum("default_pace", Pace.NORMAL);
        FALLBACK = b.comment("Let Attuned Stone also work in dimensions without a built-in outcome. Needs /reload.")
                .define("fallback_outcome", true);
        FALLBACK_OUTPUT = b.comment("What Attuned Stone becomes in those dimensions. Needs /reload.")
                .define("fallback_output", "minecraft:amethyst_block");
        COMMAND_LEVEL = b.comment(
                        "Permission level for /attunement. 2 is an operator, or a player in a singleplayer world with cheats.",
                        "Permission mods can use attunement.command and attunement.edit instead. A rule can run commands, so only give",
                        "attunement.edit to people you would make an operator.")
                .defineInRange("command_level", 2, 1, 4);
        COMMAND_BLOCKS = b.comment(
                        "Let command blocks and functions change rules and settings too. They then write files on the server.")
                .define("edit_from_command_blocks", false);
        DEBUG = b.comment("Write every start, finish and stop to the log.").define("debug_log", false);
        SPEC = b.build();
        TUNED = List.of(CHECK_INTERVAL, STEPS_PER_TICK, MAX_MS, SOUNDS_PER_TICK);
    }

    public static boolean dimensionAllowed(String id) {
        List<? extends String> on = DIMENSIONS.get();
        return !DISABLED_DIMENSIONS.get().contains(id) && (on.contains("*") || on.contains(id));
    }
}
