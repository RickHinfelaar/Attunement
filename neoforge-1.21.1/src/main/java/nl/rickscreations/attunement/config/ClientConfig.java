package nl.rickscreations.attunement.config;

import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Looks and sounds, in config/attunement-client.toml. */
public final class ClientConfig {
    public enum Quality {
        PRESET,
        OFF,
        LOW,
        HIGH
    }

    private static final Quality[] QUALITIES = {Quality.HIGH, Quality.HIGH, Quality.LOW, Quality.OFF};

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.EnumValue<Preset> PRESET;
    public static final ModConfigSpec.EnumValue<Quality> QUALITY;
    public static final Tuned DISTANCE, MAX_RENDERED, MAX_PARTICLES, PARTICLE_DISTANCE, SOUND_DISTANCE;
    public static final Tuned PARTICLES, GLINTS, BURST, BOOSTER_PARTICLES, PROGRESS_VOLUME;
    public static final ModConfigSpec.DoubleValue GLOW;
    static final List<Tuned> TUNED;

    private ClientConfig() {}

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        PRESET = b.comment(
                        "How much you see. QUALITY: far and full. BALANCED: the normal look. PERFORMANCE: coarser, nearer, fewer particles.",
                        "MINIMAL: nothing moves, a block just changes when it is done.",
                        "Settings below that are not PRESET or -1 win from the preset.")
                .defineEnum("preset", Preset.BALANCED);
        QUALITY = b.comment(
                        "HIGH reveals the new block pixel by pixel. LOW uses larger steps. OFF shows no transformation, only particles.",
                        "PRESET takes it from the preset: quality high, balanced high, performance low, minimal off")
                .defineEnum("effect_quality", Quality.PRESET);
        DISTANCE = Tuned.whole(
                b, PRESET, "effect_distance", 256, "How far away transformations are drawn, in blocks.", 96, 48, 24, 0);
        MAX_RENDERED = Tuned.whole(
                b,
                PRESET,
                "max_rendered",
                8192,
                "Most transformations drawn at once. The nearest go first.",
                1024,
                256,
                96,
                0);
        PARTICLES = Tuned.number(
                b,
                PRESET,
                "particle_amount",
                10,
                "Amount of block chips, or the rule's own particle, while a block changes.",
                1,
                1,
                0.4,
                0);
        GLINTS = Tuned.number(b, PRESET, "glint_amount", 10, "Amount of the small purple-white glints.", 1, 1, 0.4, 0);
        BURST = Tuned.number(
                b, PRESET, "finish_particle_amount", 10, "Amount of particles when a block is done.", 1, 1, 0.4, 0);
        BOOSTER_PARTICLES = Tuned.number(
                b,
                PRESET,
                "booster_particle_amount",
                10,
                "Amount of particles that fly from boosters to the block.",
                1,
                1,
                0.4,
                0);
        MAX_PARTICLES = Tuned.whole(
                b,
                PRESET,
                "max_particles_per_tick",
                5000,
                "Most particles this mod adds per tick, whatever the settings above.",
                300,
                150,
                40,
                0);
        PARTICLE_DISTANCE = Tuned.whole(
                b, PRESET, "particle_distance", 128, "How far away particles show, in blocks.", 48, 32, 16, 0);
        PROGRESS_VOLUME = Tuned.number(
                b, PRESET, "progress_sound_volume", 4, "Volume of the soft sound while a block changes.", 1, 1, 1, 0);
        SOUND_DISTANCE = Tuned.whole(
                b, PRESET, "progress_sound_distance", 64, "How far away that sound plays, in blocks.", 16, 12, 8, 0);
        GLOW = b.comment("Strength of the glow.").defineInRange("glow_strength", 1.0, 0, 3);
        TUNED = List.of(
                DISTANCE,
                MAX_RENDERED,
                PARTICLES,
                GLINTS,
                BURST,
                BOOSTER_PARTICLES,
                MAX_PARTICLES,
                PARTICLE_DISTANCE,
                PROGRESS_VOLUME,
                SOUND_DISTANCE);
        SPEC = b.build();
    }

    /** Never PRESET. */
    public static Quality quality() {
        Quality q = QUALITY.get();
        return q == Quality.PRESET ? QUALITIES[PRESET.get().ordinal()] : q;
    }
}
