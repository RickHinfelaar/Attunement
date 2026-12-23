package nl.rickscreations.attunement.config;

import java.util.function.Supplier;
import net.neoforged.neoforge.common.ModConfigSpec;

/** A number that comes from the preset until someone gives it a value. */
public final class Tuned {
    /** In the file: take the value of the preset. */
    public static final int FROM_PRESET = -1;

    public final ModConfigSpec.ConfigValue<? extends Number> own;
    private final Supplier<Preset> preset;
    private final double[] values;

    private Tuned(ModConfigSpec.ConfigValue<? extends Number> own, Supplier<Preset> preset, double[] values) {
        this.own = own;
        this.preset = preset;
        this.values = values;
    }

    /** @param values one for each preset */
    static Tuned whole(
            ModConfigSpec.Builder b, Supplier<Preset> p, String name, int max, String about, double... values) {
        return new Tuned(comment(b, about, values).defineInRange(name, FROM_PRESET, FROM_PRESET, max), p, values);
    }

    /** Like {@link #whole}, for a number that makes no sense as zero. */
    static Tuned positive(
            ModConfigSpec.Builder b, Supplier<Preset> p, String name, int max, String about, double... values) {
        return new Tuned(
                comment(b, about + " From 1 to " + max + ".", values)
                        .define(
                                name,
                                (Integer) FROM_PRESET,
                                o -> o instanceof Integer i && (i == FROM_PRESET || i >= 1 && i <= max)),
                p,
                values);
    }

    static Tuned number(
            ModConfigSpec.Builder b, Supplier<Preset> p, String name, double max, String about, double... values) {
        return new Tuned(
                comment(b, about, values).defineInRange(name, (double) FROM_PRESET, FROM_PRESET, max), p, values);
    }

    private static ModConfigSpec.Builder comment(ModConfigSpec.Builder b, String about, double[] values) {
        StringBuilder s = new StringBuilder("-1 takes it from the preset:");
        for (Preset p : Preset.values())
            s.append(p.ordinal() == 0 ? " " : ", ")
                    .append(p.name().toLowerCase(java.util.Locale.ROOT))
                    .append(' ')
                    .append(text(values[p.ordinal()]));
        return b.comment(about, s.toString());
    }

    static String text(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    public String name() {
        return own.getPath().get(own.getPath().size() - 1);
    }

    public boolean isOwn() {
        return own.get().doubleValue() >= 0;
    }

    public double get() {
        double v = own.get().doubleValue();
        return v >= 0 ? v : of(preset.get());
    }

    @SuppressWarnings("unchecked")
    public void set(double v) {
        if (own.getDefault() instanceof Integer) ((ModConfigSpec.ConfigValue<Integer>) own).set((int) v);
        else ((ModConfigSpec.ConfigValue<Double>) own).set(v);
    }

    public int getAsInt() {
        return (int) get();
    }

    public double of(Preset p) {
        return values[p.ordinal()];
    }
}
