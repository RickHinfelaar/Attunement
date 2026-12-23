package nl.rickscreations.attunement.loader;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.io.IndentStyle;
import com.electronwill.nightconfig.core.io.ParsingException;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import nl.rickscreations.attunement.Attunement;

/**
 * A settings file with comments. Fabric has none of its own. The file is the same as the one that other loaders make, so
 * it can go from one to the other.
 */
public final class ModConfigSpec {
    private final Map<String, ConfigValue<Object>> values;
    private Path file;
    private FileTime seen;

    private ModConfigSpec(Map<String, ConfigValue<Object>> values) {
        this.values = Collections.unmodifiableMap(values);
        values.values().forEach(v -> v.owner = this);
    }

    public boolean isLoaded() {
        return file != null;
    }

    /** By name: for each setting its value, or its {@link ValueSpec}. */
    public static final class Entries<V> {
        private final Map<String, V> all;

        private Entries(Map<String, V> all) {
            this.all = all;
        }

        @SuppressWarnings("unchecked")
        public <T> T get(String name) {
            return (T) all.get(name);
        }

        public Map<String, V> valueMap() {
            return all;
        }
    }

    public Entries<ConfigValue<Object>> getValues() {
        return new Entries<>(values);
    }

    public Entries<ValueSpec> getSpec() {
        Map<String, ValueSpec> m = new LinkedHashMap<>();
        values.forEach((k, v) -> m.put(k, v.spec));
        return new Entries<>(m);
    }

    // ---- the file ----

    /** Reads the file, or makes it. What is wrong in it goes back to its default. */
    public synchronized void load(Path at) {
        file = at;
        CommentedConfig read = CommentedConfig.inMemory();
        boolean write = Files.notExists(at);
        if (!write)
            try (Reader r = Files.newBufferedReader(at)) {
                read = new TomlParser().parse(r);
            } catch (IOException | ParsingException e) {
                Attunement.LOG.error("Could not read {}, using the defaults: {}", at, e.toString());
                keep(at);
                write = true;
            }
        for (var e : values.entrySet()) {
            Object raw = read.get(List.of(e.getKey()));
            Object v = raw == null ? null : e.getValue().spec.read.apply(raw);
            if (v == null || !e.getValue().spec.test(v)) {
                if (raw != null)
                    Attunement.LOG.warn(
                            "{}: {} cannot be {}, using {}",
                            at.getFileName(),
                            e.getKey(),
                            raw,
                            e.getValue().getDefault());
                write = true;
                v = e.getValue().getDefault();
            }
            e.getValue().value = v;
        }
        if (write) save();
        else seen = changedAt();
    }

    /** Someone may have worked on it, so it is never just thrown away. */
    private static void keep(Path at) {
        try {
            Files.move(at, at.resolveSibling(at.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Attunement.LOG.error("Could not keep a copy of {}: {}", at, e.toString());
        }
    }

    private FileTime changedAt() {
        try {
            return Files.getLastModifiedTime(file);
        } catch (IOException e) {
            return null;
        }
    }

    /** Reads the file again when someone changed it. Returns whether that happened. */
    public synchronized boolean reload() {
        if (file == null) return false;
        FileTime now = changedAt();
        if (now == null || now.equals(seen)) return false;
        load(file);
        return true;
    }

    private synchronized void save() {
        if (file == null) return;
        CommentedConfig out = TomlFormat.newConfig(LinkedHashMap::new);
        values.forEach((name, v) -> {
            Object x = v.value;
            out.set(List.of(name), x instanceof Enum<?> e ? e.name() : x);
            if (v.spec.comment != null) out.setComment(List.of(name), v.spec.comment);
        });
        StringWriter text = new StringWriter();
        TomlWriter w = new TomlWriter();
        w.setIndent(IndentStyle.NONE);
        w.write(out, text);
        try {
            Files.createDirectories(file.getParent());
            // First next to it, so a crash cannot leave half a file.
            Path half = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(half, text.toString());
            Files.move(half, file, StandardCopyOption.REPLACE_EXISTING);
            seen = changedAt();
        } catch (IOException e) {
            Attunement.LOG.error("Could not write {}: {}", file, e.toString());
        }
    }

    // ---- the settings ----

    /** What a setting is about and what it may be. */
    public static final class ValueSpec {
        private final String comment;
        private final Function<Object, Object> read;
        private final Predicate<Object> fits;

        private ValueSpec(String comment, Function<Object, Object> read, Predicate<Object> fits) {
            this.comment = comment;
            this.read = read;
            this.fits = fits;
        }

        public String getComment() {
            return comment;
        }

        public boolean test(Object value) {
            return value != null && fits.test(value);
        }
    }

    public static class ConfigValue<T> implements Supplier<T> {
        private final String name;
        private final T normal;
        private final ValueSpec spec;
        private ModConfigSpec owner;
        private volatile Object value;

        private ConfigValue(String name, T normal, ValueSpec spec) {
            this.name = name;
            this.normal = normal;
            this.spec = spec;
            value = normal;
        }

        @Override
        @SuppressWarnings("unchecked")
        public T get() {
            return (T) value;
        }

        public T getDefault() {
            return normal;
        }

        public List<String> getPath() {
            return List.of(name);
        }

        /** Not in the file until {@link #save}. */
        public void set(T v) {
            value = v;
        }

        public void save() {
            owner.save();
        }
    }

    public static final class BooleanValue extends ConfigValue<Boolean> {
        private BooleanValue(String name, Boolean normal, ValueSpec spec) {
            super(name, normal, spec);
        }
    }

    public static final class IntValue extends ConfigValue<Integer> {
        private IntValue(String name, Integer normal, ValueSpec spec) {
            super(name, normal, spec);
        }
    }

    public static final class DoubleValue extends ConfigValue<Double> {
        private DoubleValue(String name, Double normal, ValueSpec spec) {
            super(name, normal, spec);
        }
    }

    public static final class EnumValue<E extends Enum<E>> extends ConfigValue<E> {
        private EnumValue(String name, E normal, ValueSpec spec) {
            super(name, normal, spec);
        }
    }

    public static final class Builder {
        private final Map<String, ConfigValue<Object>> all = new LinkedHashMap<>();
        private final List<String> comment = new ArrayList<>();

        public Builder comment(String... lines) {
            comment.addAll(Arrays.asList(lines));
            return this;
        }

        private String takeComment() {
            String s = comment.isEmpty() ? null : String.join("\n", comment);
            comment.clear();
            return s;
        }

        @SuppressWarnings("unchecked")
        private <V extends ConfigValue<?>> V add(V v) {
            all.put(v.getPath().get(0), (ConfigValue<Object>) v);
            return v;
        }

        public BooleanValue define(String name, boolean normal) {
            return add(new BooleanValue(
                    name,
                    normal,
                    new ValueSpec(takeComment(), x -> x instanceof Boolean ? x : null, x -> x instanceof Boolean)));
        }

        public ConfigValue<String> define(String name, String normal) {
            return add(new ConfigValue<>(
                    name,
                    normal,
                    new ValueSpec(takeComment(), x -> x instanceof String ? x : null, x -> x instanceof String)));
        }

        public ConfigValue<Integer> define(String name, Integer normal, Predicate<Object> fits) {
            return add(new ConfigValue<>(name, normal, new ValueSpec(takeComment(), Builder::whole, fits)));
        }

        public IntValue defineInRange(String name, int normal, int min, int max) {
            comment("Range: " + min + " ~ " + max);
            return add(new IntValue(
                    name,
                    normal,
                    new ValueSpec(takeComment(), Builder::whole, x -> x instanceof Integer i && i >= min && i <= max)));
        }

        public DoubleValue defineInRange(String name, double normal, double min, double max) {
            comment("Range: " + min + " ~ " + max);
            return add(new DoubleValue(
                    name,
                    normal,
                    new ValueSpec(
                            takeComment(),
                            x -> x instanceof Number n ? (Object) n.doubleValue() : null,
                            x -> x instanceof Double d && d >= min && d <= max)));
        }

        /** Whole numbers come out of the file as an int or a long. */
        private static Object whole(Object x) {
            return x instanceof Integer || x instanceof Long && ((Long) x).intValue() == (Long) x
                    ? (Object) ((Number) x).intValue()
                    : null;
        }

        public <E extends Enum<E>> EnumValue<E> defineEnum(String name, E normal) {
            E[] choices = normal.getDeclaringClass().getEnumConstants();
            comment("Allowed Values: "
                    + String.join(", ", Arrays.stream(choices).map(Enum::name).toList()));
            return add(new EnumValue<>(
                    name,
                    normal,
                    new ValueSpec(
                            takeComment(),
                            x -> Arrays.stream(choices)
                                    .filter(e -> e.name().equalsIgnoreCase(String.valueOf(x)))
                                    .findFirst()
                                    .orElse(null),
                            x -> normal.getDeclaringClass().isInstance(x))));
        }

        /** A list where every entry has to fit. The third one is for screens that add an entry. */
        public ConfigValue<List<? extends String>> defineList(
                String name, List<? extends String> normal, Supplier<String> example, Predicate<Object> entry) {
            return add(new ConfigValue<List<? extends String>>(
                    name,
                    normal,
                    new ValueSpec(
                            takeComment(),
                            x -> x instanceof List<?> l ? List.copyOf(l) : null,
                            x -> x instanceof List<?> l && l.stream().allMatch(entry))));
        }

        public ModConfigSpec build() {
            return new ModConfigSpec(all);
        }
    }
}
