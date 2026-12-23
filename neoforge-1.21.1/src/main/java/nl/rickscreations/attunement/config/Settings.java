package nl.rickscreations.attunement.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Settings by name, for the commands.
 *
 * @param fileOnly these cannot be read or changed by command
 */
public record Settings(
        ModConfigSpec file, ModConfigSpec.EnumValue<Preset> preset, List<Tuned> tuned, Set<String> fileOnly) {
    /** Who may change rules is decided in the file, by whoever runs the server. */
    public static final Settings SERVER = new Settings(
            CommonConfig.SPEC,
            CommonConfig.PRESET,
            CommonConfig.TUNED,
            Set.of("command_level", "edit_from_command_blocks"));

    public static final Settings CLIENT =
            new Settings(ClientConfig.SPEC, ClientConfig.PRESET, ClientConfig.TUNED, Set.of());

    private ModConfigSpec.ConfigValue<Object> value(String name) {
        return file.getValues().get(name);
    }

    private ModConfigSpec.ValueSpec spec(String name) {
        return file.getSpec().get(name);
    }

    public List<String> names() {
        return file.getValues().valueMap().keySet().stream()
                .filter(n -> !fileOnly.contains(n))
                .sorted()
                .toList();
    }

    public boolean isDefault(String name) {
        return value(name).get().equals(value(name).getDefault());
    }

    /** The value, and what it means when it comes from the preset. */
    public String show(String name) {
        for (Tuned t : tuned)
            if (t.name().equals(name) && !t.isOwn())
                return Tuned.text(t.get()) + " (preset " + preset.get().name().toLowerCase(Locale.ROOT) + ")";
        return text(value(name).get());
    }

    private static String text(Object o) {
        if (o instanceof Enum<?> e) return e.name().toLowerCase(Locale.ROOT);
        if (o instanceof List<?> l)
            return l.isEmpty()
                    ? "none"
                    : String.join(" ", l.stream().map(String::valueOf).toList());
        return o instanceof Double d ? Tuned.text(d) : String.valueOf(o);
    }

    /** The comment of the file, without the lines about ranges that the game adds. */
    public String about(String name) {
        String s = spec(name).getComment();
        return s == null
                ? ""
                : String.join(
                        "\n",
                        Arrays.stream(s.split("\n"))
                                .map(String::strip)
                                .filter(l -> !l.startsWith("Default:") && !l.startsWith("Allowed Values:"))
                                .toList());
    }

    public List<String> suggestions(String name) {
        if (!names().contains(name)) return List.of();
        List<String> out = new ArrayList<>(List.of("default"));
        Object def = value(name).getDefault();
        if (def instanceof Boolean) out.addAll(List.of("true", "false"));
        else if (def instanceof Enum<?> e) for (Object o : e.getDeclaringClass().getEnumConstants()) out.add(text(o));
        else out.add(text(value(name).get()));
        return out;
    }

    /** Returns false, and changes nothing, when the value does not fit. "default" goes back to the default. */
    public boolean set(String name, String text) {
        if (!names().contains(name)) return false;
        ModConfigSpec.ConfigValue<Object> value = value(name);
        Object now = text.equals("default") ? value.getDefault() : parse(value.getDefault(), text);
        if (now == null || !spec(name).test(now)) return false;
        if (name.equals("fallback_output")
                && !nl.rickscreations.attunement.world.States.IDS.exists("block", (String) now)) return false;
        value.set(now);
        value.save();
        return true;
    }

    private static Object parse(Object like, String text) {
        try {
            if (like instanceof Boolean)
                return text.equals("true") ? Boolean.TRUE : text.equals("false") ? false : null;
            if (like instanceof Integer) return Integer.valueOf(text);
            if (like instanceof Double) return Double.valueOf(text);
            if (like instanceof Enum<?> e) {
                for (Object o : e.getDeclaringClass().getEnumConstants()) if (text(o).equalsIgnoreCase(text)) return o;
                return null;
            }
            if (like instanceof List<?>) return text.equals("none") ? List.of() : List.of(text.split("[\\s,]+"));
            return text;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
