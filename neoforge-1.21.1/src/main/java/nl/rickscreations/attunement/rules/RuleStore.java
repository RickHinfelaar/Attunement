package nl.rickscreations.attunement.rules;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.fml.loading.FMLPaths;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.config.CommonConfig;
import nl.rickscreations.attunement.core.data.Ids;
import nl.rickscreations.attunement.core.json.JsonLimits;
import nl.rickscreations.attunement.core.json.JsonView;
import nl.rickscreations.attunement.core.json.RuleException;
import nl.rickscreations.attunement.core.rule.Booster;
import nl.rickscreations.attunement.core.rule.Parsed;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.core.rule.RuleBook;
import nl.rickscreations.attunement.core.rule.RuleParser;
import nl.rickscreations.attunement.world.JsonFiles;
import nl.rickscreations.attunement.world.States;

/** Loads rules from data packs and config/attunement, and keeps the result of the last load. */
public final class RuleStore extends SimplePreparableReloadListener<Map<String, RuleStore.Source>> {
    private static final FileToIdConverter FILES = FileToIdConverter.json("attunement");
    public static final String DEFAULTS = "attunement:defaults/",
            BOOSTERS = "attunement:boosters/",
            FALLBACK = "attunement:defaults/fallback";

    /** @param json null when the file is not valid JSON, then error says why */
    public record Source(String file, JsonElement json, String error) {}

    /** @param file where it came from */
    public record Problem(String file, String rule, String message, boolean error) {}

    /** One place that says something about an id. */
    public record Definition(String file, JsonElement json) {}

    /** The outcome of one load. */
    public static final class Loaded {
        public final List<Rule> rules = new ArrayList<>();
        public final List<Booster> boosters = new ArrayList<>();
        public final List<Problem> problems = new ArrayList<>();
        /** Rule id to the reason it is not active. Not errors. */
        public final Map<String, String> skipped = new LinkedHashMap<>();
        /** Everything the files say about an id, also when it is wrong or off. The last one counts. */
        public final Map<String, List<Definition>> definitions = new LinkedHashMap<>();

        public long errors() {
            return problems.stream().filter(Problem::error).count();
        }

        public long badFiles() {
            return problems.stream()
                    .filter(Problem::error)
                    .map(Problem::file)
                    .distinct()
                    .count();
        }

        public long warnings() {
            return problems.stream().filter(p -> !p.error).count();
        }
    }

    private static volatile RuleBook book = RuleBook.EMPTY;
    private static volatile Loaded loaded = new Loaded();
    private static volatile Map<String, Source> sources = Map.of();
    private static volatile int version;

    public static RuleBook book() {
        return book;
    }

    /** Goes up whenever a rule or tag may have changed, for whoever remembers something about them. */
    public static int version() {
        return version;
    }

    public static void tagsChanged() {
        book.tagsChanged();
        version++;
    }

    public static Loaded loaded() {
        return loaded;
    }

    /** The files behind the current rules. */
    static Map<String, Source> sources() {
        return sources;
    }

    @Override
    protected Map<String, Source> prepare(ResourceManager manager, ProfilerFiller profiler) {
        return readAll(manager, FMLPaths.CONFIGDIR.get().resolve("attunement"));
    }

    static Map<String, Source> readAll(ResourceManager manager, Path folder) {
        Map<String, Source> out = new LinkedHashMap<>();
        FILES.listMatchingResources(manager).forEach((file, res) -> {
            ResourceLocation id = FILES.fileToId(file);
            String name = "data pack '" + res.sourcePackId() + "' " + file;
            try (Reader r = res.openAsReader()) {
                out.put(id.toString(), new Source(name, JsonFiles.read(r), null));
            } catch (IOException | JsonParseException e) {
                out.put(id.toString(), new Source(name, null, reason(e)));
            }
        });
        out.putAll(readFolder(folder));
        return out;
    }

    /** Every .json file below a folder. Creates the folder with a short note, so people can find it. */
    public static Map<String, Source> readFolder(Path dir) {
        Map<String, Source> out = new LinkedHashMap<>();
        try {
            if (Files.notExists(dir)) {
                Files.createDirectories(dir);
                Files.writeString(
                        dir.resolve("README.txt"),
                        "Put rule files (.json) here. They use the same format as data packs. Run /reload to apply changes.\nCommands write to the folder 'edited'. Those files win from the others.\n\nSmallest rule:\n{\n  \"input\": \"minecraft:cobblestone\",\n  \"output\": \"minecraft:stone\"\n}\n");
            }
            Map<String, Source> edited = new LinkedHashMap<>();
            for (Path f : JsonFiles.in(dir)) {
                String rel = dir.relativize(f).toString().replace('\\', '/');
                Map<String, Source> to = rel.startsWith(RuleFiles.FOLDER) ? edited : out;
                String id = "config:"
                        + rel.substring(0, rel.length() - 5)
                                .toLowerCase(Locale.ROOT)
                                .replaceAll("[^a-z0-9_./-]", "_");
                try (Reader r = Files.newBufferedReader(f)) {
                    to.put(id, new Source("config/attunement/" + rel, JsonFiles.read(r), null));
                } catch (IOException | JsonParseException e) {
                    to.put(id, new Source("config/attunement/" + rel, null, reason(e)));
                }
            }
            out.putAll(edited);
        } catch (IOException e) {
            Attunement.LOG.error("Could not read {}: {}", dir, e.toString());
        }
        return out;
    }

    private static String reason(Exception e) {
        Throwable t = e.getCause() != null ? e.getCause() : e;
        return "not valid JSON: "
                + String.valueOf(t.getMessage())
                        .replaceAll("\\s*See https?://\\S+", "")
                        .replace('\n', ' ');
    }

    /** Pure: turns files into rules and problems. One bad rule never stops the others. */
    public static Loaded parse(Map<String, Source> files) {
        Loaded out = new Loaded();
        Map<String, Rule> rules = new LinkedHashMap<>();
        files.forEach((id, src) -> {
            if (src.json == null) {
                out.problems.add(new Problem(src.file, id, src.error, true));
                return;
            }
            if (src.json.isJsonArray()) {
                int i = 0;
                for (JsonElement e : src.json.getAsJsonArray())
                    one(id + "/" + i++, src.file + " entry " + i, e, rules, out);
            } else one(id, src.file, src.json, rules, out);
        });
        out.rules.addAll(rules.values());
        return out;
    }

    private static void one(String id, String file, JsonElement written, Map<String, Rule> rules, Loaded out) {
        JsonElement json = written;
        try {
            JsonLimits.check(json);
        } catch (RuleException e) {
            out.problems.add(new Problem(file, id, e.getMessage(), true));
            return;
        }
        // A config file may take the place of any other rule by using its id.
        if (json.isJsonObject() && json.getAsJsonObject().has("id")) {
            JsonElement own = json.getAsJsonObject().get("id");
            if (!own.isJsonPrimitive() || !Ids.valid(own.getAsString())) {
                String text = own.toString();
                out.problems.add(new Problem(
                        file,
                        id,
                        "field 'id': " + (text.length() > 60 ? text.substring(0, 60) + "..." : text)
                                + " is not a valid id",
                        true));
                return;
            }
            id = Ids.full(own.getAsString());
        }
        // Ids go over the network, so one made from a long path cannot be used.
        if (!Ids.valid(id)) {
            out.problems.add(new Problem(
                    file,
                    id,
                    id.length() > Ids.MAX_LENGTH
                            ? "the path is longer than " + Ids.MAX_LENGTH + " characters, give the rule a short 'id'"
                            : "the path does not make a valid id, give the rule an 'id'",
                    true));
            return;
        }
        out.definitions.computeIfAbsent(id, x -> new ArrayList<>()).add(new Definition(file, written));
        if (id.startsWith(DEFAULTS) && file.startsWith("data pack")) {
            if (!CommonConfig.DEFAULTS.get() || id.equals(FALLBACK) && !CommonConfig.FALLBACK.get()) {
                out.skipped.put(id, "switched off in the config");
                return;
            }
            if (id.equals(FALLBACK)
                    && json.isJsonObject()
                    && !CommonConfig.FALLBACK_OUTPUT.get().equals(CommonConfig.FALLBACK_OUTPUT.getDefault())) {
                JsonObject o = json.getAsJsonObject().deepCopy();
                o.addProperty("output", CommonConfig.FALLBACK_OUTPUT.get());
                json = o;
            }
        }
        if (id.startsWith(DEFAULTS) && file.startsWith("data pack")) json = paced(json);
        String key = id;
        if (RuleParser.isBooster(json)) {
            if (id.startsWith(BOOSTERS) && file.startsWith("data pack") && !CommonConfig.DEFAULT_BOOSTERS.get()) {
                out.skipped.put(id, "switched off in the config");
                return;
            }
            Parsed<Booster> b = RuleParser.booster(id, json, States.IDS);
            for (String m : b.log().errors) out.problems.add(new Problem(file, id, m, true));
            for (String m : b.log().warnings) out.problems.add(new Problem(file, id, m, false));
            if (b.skipped() != null || b.value() != null) out.boosters.removeIf(x -> x.id.equals(key));
            if (b.skipped() != null) out.skipped.put(id, b.skipped());
            else if (b.value() != null) {
                out.boosters.add(b.value());
                out.skipped.remove(id);
                rules.remove(id);
            }
            return;
        }
        // Switching a booster off needs only its id.
        if (json.isJsonObject()
                && json.getAsJsonObject().has("enabled")
                && json.getAsJsonObject().get("enabled").toString().equals("false")
                && out.boosters.removeIf(x -> x.id.equals(key))) {
            out.skipped.put(id, "disabled");
            return;
        }
        Parsed<Rule> r = RuleParser.rule(id, json, States.IDS);
        for (String m : r.log().errors) out.problems.add(new Problem(file, id, m, true));
        for (String m : r.log().warnings) out.problems.add(new Problem(file, id, m, false));
        if (r.skipped() != null) {
            out.skipped.put(id, r.skipped());
            rules.remove(id);
        } else if (r.value() != null) {
            rules.put(id, r.value());
            out.skipped.remove(id);
            out.boosters.removeIf(x -> x.id.equals(key));
        }
    }

    /** The built-in rules at the pace of the config. */
    private static JsonElement paced(JsonElement json) {
        double factor = CommonConfig.PACE.get().factor;
        if (factor == 1 || !json.isJsonObject() || !json.getAsJsonObject().has("duration")) return json;
        JsonObject o = json.getAsJsonObject().deepCopy();
        try {
            o.addProperty("duration", Math.max(1, Math.round(JsonView.ticks(o.get("duration"), "duration") * factor)));
        } catch (RuleException e) {
            // The parser reports it, together with everything else that is wrong.
            return json;
        }
        return o;
    }

    @Override
    protected void apply(Map<String, Source> files, ResourceManager manager, ProfilerFiller profiler) {
        load(files);
    }

    static void load(Map<String, Source> files) {
        sources = files;
        use(parse(files));
    }

    /** After a small change. Says nothing about problems that were there before. */
    static void replace(Loaded l, Map<String, Source> files) {
        sources = files;
        swap(l);
    }

    private static void swap(Loaded l) {
        RuleBook b = new RuleBook(l.rules, l.boosters);
        for (String w : b.crossCheck()) {
            int c = w.indexOf(": ");
            l.problems.add(new Problem(w.substring(0, c), w.substring(0, c), w.substring(c + 2), false));
        }
        book = b;
        version++;
        loaded = l;
    }

    public static void use(Loaded l) {
        swap(l);
        for (Problem p : l.problems) {
            String m = "Rule " + p.rule + " (" + p.file + "): " + p.message;
            if (p.error) Attunement.LOG.error(m);
            else Attunement.LOG.warn(m);
        }
        Attunement.LOG.info(
                "Loaded {} rules and {} boosters, {} files with errors, {} inactive, {} warnings",
                l.rules.size(),
                l.boosters.size(),
                l.badFiles(),
                l.skipped.size(),
                l.warnings());
    }

    /** Adds rules on top of the current ones. For tests. */
    public static synchronized void add(Rule... extra) {
        Map<String, Rule> m = new LinkedHashMap<>();
        for (Rule r : book.all()) m.put(r.id, r);
        for (Rule r : extra) m.put(r.id, r);
        replace(new RuleBook(m.values(), book.boosters()));
    }

    /** Adds a booster on top of the current ones. For tests. */
    public static synchronized void add(Booster extra) {
        List<Booster> l = new ArrayList<>(book.boosters());
        l.add(extra);
        replace(new RuleBook(book.all(), l));
    }

    /** Rules that were switched off stay off. */
    private static void replace(RuleBook next) {
        for (Rule r : book.all()) if (book.isBroken(r.id)) next.disable(r.id);
        book = next;
        version++;
    }
}
