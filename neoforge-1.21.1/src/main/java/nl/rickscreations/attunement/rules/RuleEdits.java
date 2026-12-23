package nl.rickscreations.attunement.rules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.loading.FMLPaths;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.core.data.Ids;
import nl.rickscreations.attunement.core.json.JsonPath;
import nl.rickscreations.attunement.core.json.RuleException;
import nl.rickscreations.attunement.rules.RuleStore.Definition;
import nl.rickscreations.attunement.rules.RuleStore.Source;

/**
 * Changes rules while the game runs. Every change is checked by the parser first, then written, then used at once. A rule
 * from a data pack or a file someone wrote by hand is never touched: the change becomes an override. Server thread only.
 */
public final class RuleEdits {
    public static final int MAX_FILES = 2000, MAX_UNDO = 50;

    /** @param before what the files had, null when there was none */
    private record Change(Component what, Map<String, JsonObject> before) {}

    private static final Deque<Change> UNDO = new ArrayDeque<>();
    /** Tests use another one. */
    static Path root = FMLPaths.CONFIGDIR.get().resolve("attunement");

    private RuleEdits() {}

    /** Forgets what can be undone, when another world opens. */
    public static void clearUndo() {
        UNDO.clear();
    }

    private static Path exports() {
        return root.resolveSibling(root.getFileName() + "_exports");
    }

    // ---- what is there ----

    /** Everything known about an id, the version in use last. Fails when there is nothing. */
    public static List<Definition> definitions(String id) throws EditException {
        List<Definition> all = RuleStore.loaded().definitions.get(id);
        if (all == null)
            throw new EditException(Component.translatable("attunement.edit.unknown", id)
                    .append(nl.rickscreations.attunement.core.json.JsonView.hint(
                            id, RuleStore.loaded().definitions.keySet())));
        return all;
    }

    private static Definition last(List<Definition> all) {
        return all.get(all.size() - 1);
    }

    private static boolean onlySwitch(JsonObject o) {
        return o.keySet().stream().allMatch(k -> k.equals("id") || k.equals("enabled") || k.equals("format_version"));
    }

    /** The whole rule, also when the file in use only switches it off. */
    public static JsonObject full(String id) throws EditException {
        List<Definition> all = definitions(id);
        for (int i = all.size() - 1; i >= 0; i--)
            if (all.get(i).json() instanceof JsonObject o && !onlySwitch(o)) return withId(o, id);
        throw new EditException("attunement.edit.unknown", id);
    }

    /** What this command system wrote for an id, or null. */
    private static JsonObject own(String id) {
        List<Definition> all = RuleStore.loaded().definitions.get(id);
        if (all == null || !isOwn(id, last(all))) return null;
        return last(all).json() instanceof JsonObject o ? o : null;
    }

    public static boolean isOwn(String id, Definition d) {
        return d.file().equals(RuleFiles.name(id));
    }

    /** A copy with the id in front, so the file says itself what it is. */
    private static JsonObject withId(JsonObject o, String id) {
        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        for (var e : o.entrySet())
            if (!e.getKey().equals("id")) out.add(e.getKey(), e.getValue().deepCopy());
        return out;
    }

    // ---- changes ----

    public static void add(MinecraftServer server, String id, JsonObject rule) throws EditException {
        if (RuleStore.loaded().definitions.containsKey(id)) throw new EditException("attunement.edit.exists", id);
        change(server, Component.translatable("attunement.edit.added", id), one(id, withId(rule, id)));
    }

    /** @param value null takes the field out */
    public static void set(MinecraftServer server, String id, String field, JsonElement value) throws EditException {
        JsonObject rule = full(id);
        try {
            JsonPath path = JsonPath.of(field);
            if (path.steps().get(0).equals("id")) throw new EditException("attunement.edit.use_rename");
            if (value != null) path.set(rule, value.deepCopy());
            else if (!path.remove(rule)) throw new EditException("attunement.edit.no_field", id, field);
        } catch (RuleException e) {
            throw new EditException(Component.literal(e.getMessage()));
        }
        Component what = value == null
                ? Component.translatable("attunement.edit.unset", id, field)
                : Component.translatable("attunement.edit.set", id, field, value.toString());
        change(server, what, one(id, rule));
    }

    public static void copy(MinecraftServer server, String from, String to) throws EditException {
        if (RuleStore.loaded().definitions.containsKey(to)) throw new EditException("attunement.edit.exists", to);
        change(server, Component.translatable("attunement.edit.copied", from, to), one(to, withId(full(from), to)));
    }

    public static void rename(MinecraftServer server, String from, String to) throws EditException {
        if (RuleStore.loaded().definitions.containsKey(to)) throw new EditException("attunement.edit.exists", to);
        Map<String, JsonObject> files = one(to, withId(full(from), to));
        // Something below our own file would come back, so that has to be switched off.
        files.put(from, own(from) != null && definitions(from).size() == 1 ? null : off(from));
        change(server, Component.translatable("attunement.edit.renamed", from, to), files);
    }

    private static JsonObject off(String id) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("enabled", false);
        return o;
    }

    public static void enable(MinecraftServer server, String id, boolean on) throws EditException {
        List<Definition> all = definitions(id);
        boolean isOn = !(last(all).json() instanceof JsonObject o)
                || !o.has("enabled")
                || !o.get("enabled").toString().equals("false");
        if (on == isOn) throw new EditException(on ? "attunement.edit.already_on" : "attunement.edit.already_off", id);
        JsonObject own = own(id), file;
        if (own != null && !onlySwitch(own)) {
            file = own.deepCopy();
            if (on) file.remove("enabled");
            else file.addProperty("enabled", false);
        } else if (!on) file = off(id);
        else {
            JsonObject whole = full(id);
            // Without our switch the original is on again, unless its own file says otherwise.
            boolean plain = own != null && !whole.has("enabled");
            whole.remove("enabled");
            file = plain ? null : whole;
        }
        change(
                server,
                Component.translatable(on ? "attunement.edit.enabled" : "attunement.edit.disabled", id),
                one(id, file));
    }

    /** Only takes away what commands wrote. Returns whether an original came back. */
    public static boolean remove(MinecraftServer server, String id) throws EditException {
        List<Definition> all = definitions(id);
        if (own(id) == null)
            throw new EditException("attunement.edit.not_ours", id, last(all).file());
        boolean restored = all.size() > 1;
        change(
                server,
                Component.translatable(restored ? "attunement.edit.restored" : "attunement.edit.removed", id),
                one(id, null));
        return restored;
    }

    /** Takes back the last change. Returns what it was. */
    public static Component undo(MinecraftServer server) throws EditException {
        Change c = UNDO.peek();
        if (c == null) throw new EditException("attunement.edit.no_undo");
        write(server, c.before);
        UNDO.pop();
        return c.what;
    }

    // ---- export and import ----

    /** Writes everything commands made to one file. It also works in config/attunement and in a data pack. */
    public static Path export(String name) throws EditException {
        JsonArray all = new JsonArray();
        RuleStore.loaded().definitions.forEach((id, list) -> {
            JsonObject own = own(id);
            if (own != null) all.add(own);
        });
        if (all.isEmpty()) throw new EditException("attunement.edit.nothing_to_export");
        Path file = exports().resolve(RuleFiles.plainName(name) + ".json");
        try {
            RuleFiles.write(exports(), file, all);
        } catch (IOException e) {
            throw failed(e);
        }
        return file;
    }

    /** Adds every rule of an exported file, or none. */
    public static int importFile(MinecraftServer server, String name) throws EditException {
        Path file = exports().resolve(RuleFiles.plainName(name) + ".json");
        if (Files.notExists(file)) throw new EditException("attunement.edit.no_export", name);
        JsonElement json;
        try {
            json = RuleFiles.read(exports(), file);
        } catch (IOException | JsonParseException e) {
            throw failed(e);
        }
        Map<String, JsonObject> files = new LinkedHashMap<>();
        for (JsonElement e : nl.rickscreations.attunement.core.json.JsonView.list(json)) {
            if (!(e instanceof JsonObject o)
                    || !o.has("id")
                    || !o.get("id").isJsonPrimitive()
                    || !Ids.valid(o.get("id").getAsString())) throw new EditException("attunement.edit.import_id");
            String id = Ids.full(o.get("id").getAsString());
            files.put(id, withId(o, id));
        }
        if (files.isEmpty()) throw new EditException("attunement.edit.nothing_to_export");
        change(server, Component.translatable("attunement.edit.imported", files.size(), name), files);
        return files.size();
    }

    public static List<String> exported() {
        try (var files = Files.list(exports())) {
            return files.map(f -> f.getFileName().toString())
                    .filter(f -> f.endsWith(".json"))
                    .map(f -> f.substring(0, f.length() - 5))
                    .limit(200)
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    // ---- writing ----

    private static Map<String, JsonObject> one(String id, JsonObject file) {
        Map<String, JsonObject> files = new LinkedHashMap<>();
        files.put(id, file);
        return files;
    }

    private static void change(MinecraftServer server, Component what, Map<String, JsonObject> files)
            throws EditException {
        Map<String, JsonObject> before = write(server, files);
        UNDO.push(new Change(what, before));
        if (UNDO.size() > MAX_UNDO) UNDO.removeLast();
    }

    /** Checks, writes and uses files. Null deletes one. Returns what they had before. */
    private static Map<String, JsonObject> write(MinecraftServer server, Map<String, JsonObject> files)
            throws EditException {
        Map<String, Path> paths = new HashMap<>();
        Map<String, Source> sources = new LinkedHashMap<>(RuleStore.sources());
        for (var e : files.entrySet()) {
            String id = e.getKey(), key = RuleFiles.key(id);
            paths.put(id, RuleFiles.path(root, id));
            sources.remove(key);
            if (e.getValue() != null) sources.put(key, new Source(RuleFiles.name(id), e.getValue(), null));
        }
        long count = sources.keySet().stream()
                .filter(k -> k.startsWith("config:" + RuleFiles.FOLDER))
                .count();
        if (count > MAX_FILES) throw new EditException("attunement.edit.too_many", MAX_FILES);

        RuleStore.Loaded result = RuleStore.parse(sources);
        MutableComponent wrong = null;
        for (RuleStore.Problem p : result.problems)
            if (p.error() && files.get(p.rule()) != null)
                wrong = (wrong == null ? Component.translatable("attunement.edit.invalid") : wrong)
                        .append("\n  ")
                        .append(Component.literal(p.message()).withStyle(ChatFormatting.RED));
        if (wrong != null) throw new EditException(wrong);

        Map<String, JsonObject> before = new LinkedHashMap<>();
        files.keySet().forEach(id -> before.put(id, own(id)));
        List<String> done = new ArrayList<>();
        try {
            for (var e : files.entrySet()) {
                done.add(e.getKey());
                store(paths.get(e.getKey()), e.getValue());
            }
        } catch (IOException e) {
            Collections.reverse(done);
            for (String id : done)
                try {
                    store(paths.get(id), before.get(id));
                } catch (IOException again) {
                    Attunement.LOG.error("Could not put back {}: {}", RuleFiles.name(id), again.toString());
                }
            throw failed(e);
        }
        RuleStore.replace(result, sources);
        RuleSync.all(server);
        return before;
    }

    private static void store(Path file, JsonObject json) throws IOException {
        if (json == null) RuleFiles.delete(root, file);
        else RuleFiles.write(root, file, json);
    }

    private static EditException failed(Exception e) {
        Attunement.LOG.error("Could not use a rule file", e);
        return new EditException("attunement.edit.file_failed", e.getClass().getSimpleName());
    }
}
