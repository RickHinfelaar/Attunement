package nl.rickscreations.attunement.core.look;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.core.data.IdCheck;
import nl.rickscreations.attunement.core.data.Ids;
import nl.rickscreations.attunement.core.json.JsonView;
import nl.rickscreations.attunement.core.json.RuleException;

/**
 * Look and sound of a rule or a stage.
 *
 * @param from  contact, opposite, or a fixed side
 * @param color RGB, or null to take it from the output texture
 * @param glow  strength of the glow, 0 to 1
 * @param light light level while fully charged, 0 to 15
 * @param softness how gradually one pixel melts into the next look, as a share of the whole change
 * @param flash    strength of the shine at the end
 * @param progress soft sound that repeats while charging, or null
 * @param finish   played together at the end
 */
public record Effects(
        String style,
        String from,
        Integer color,
        double glow,
        int light,
        boolean showProgress,
        double softness,
        double flash,
        Particles particles,
        Sound start,
        Sound progress,
        List<Sound> finish) {
    /**
     * @param options particle id plus its own options, or null for chips of the output block
     * @param rate    amount while charging; @param burst amount at the end
     * @param glints  amount of the second, sparkling particle; @param glint which one, null for the default
     * @param speed   how fast they fly; @param spread how far from the block they start
     */
    public record Particles(
            JsonObject options, double rate, int burst, double glints, JsonObject glint, double speed, double spread) {
        public static Particles parse(JsonElement e, String path, IdCheck ids, Particles d) {
            if (JsonView.isBool(e)) return e.getAsBoolean() ? d : new Particles(null, 0, 0, 0, null, 1, 1);
            if (JsonView.isString(e))
                return new Particles(
                        options(e.getAsString(), path, ids), d.rate, d.burst, 0, d.glint, d.speed, d.spread);
            JsonView v = JsonView.of(e, path, ids);
            ids.field(v.at("type"), "particle", List.of(), null);
            ids.field(v.at("glint_type"), "particle", List.of(), null);
            JsonObject o = d.options;
            if (v.has("options"))
                o = JsonView.of(v.get("options"), v.at("options"), ids).json.deepCopy();
            if (v.has("type")) {
                JsonObject t = options(JsonView.string(v.get("type"), v.at("type")), v.at("type"), ids);
                if (o != null) for (var x : o.entrySet()) t.add(x.getKey(), x.getValue());
                o = t;
            }
            // Own particles come without the default sparkle, unless asked for.
            double glints = v.number("glints", v.has("type") ? 0 : d.glints, 0, 20);
            JsonObject glint = v.read(
                    "glint_type",
                    d.glint,
                    x -> options(JsonView.string(x, v.at("glint_type")), v.at("glint_type"), ids));
            Particles p = new Particles(
                    o,
                    v.number("rate", d.rate, 0, 20),
                    v.integer("burst", d.burst, 0, 200),
                    glints,
                    glint,
                    v.number("speed", d.speed, 0, 20),
                    v.number("spread", d.spread, 0, 4));
            v.finish();
            return p;
        }

        private static JsonObject options(String id, String path, IdCheck ids) {
            String full = Ids.check(id, path);
            if (!ids.exists("particle", full)) throw ids.unknown("particle", full, path);
            return type(full);
        }

        public static JsonObject type(String id) {
            JsonObject o = new JsonObject();
            o.add("type", new JsonPrimitive(id));
            return o;
        }
    }

    public record Sound(String id, double volume, double pitch) {}

    public static final Effects DEFAULT = new Effects(
            "sweep",
            "contact",
            null,
            0.6,
            0,
            true,
            0.22,
            1,
            new Particles(null, 1, 24, 1, null, 1, 1),
            new Sound("minecraft:block.amethyst_block.chime", 0.5, 0.8),
            new Sound("minecraft:block.gravel.step", 0.16, 0.7),
            List.of(
                    new Sound("minecraft:entity.generic.splash", 0.35, 1.5),
                    new Sound("minecraft:block.amethyst_cluster.break", 0.9, 1),
                    new Sound("minecraft:block.amethyst_block.resonate", 0.6, 1.2)));

    public Dir origin(Dir contact) {
        return switch (from) {
            case "contact" -> contact;
            case "opposite" -> contact.opposite();
            default -> Dir.byId(from);
        };
    }

    public static Effects parse(JsonElement e, String path, IdCheck ids, Effects d) {
        JsonView v = JsonView.of(e, path, ids);
        String style = v.choice("style", d.style, Reveal.ids().toArray(new String[0]));
        String from = v.choice("from", d.from, "contact", "opposite", "down", "up", "north", "south", "west", "east");
        Integer color = v.read("color", d.color, x -> color(x, v.at("color")));
        double glow = v.number("glow", d.glow, 0, 1);
        int light = v.integer("light", d.light, 0, 15);
        boolean show = v.bool("show_progress", d.showProgress);
        double softness = v.number("softness", d.softness, 0.02, 1), flash = v.number("flash", d.flash, 0, 2);
        Particles p = v.read("particles", d.particles, x -> Particles.parse(x, v.at("particles"), ids, d.particles));
        Sound start = v.read("start_sound", d.start, x -> sound(x, v.at("start_sound"), ids));
        Sound progress = v.read("progress_sound", d.progress, x -> sound(x, v.at("progress_sound"), ids));
        List<Sound> finish = v.read("finish_sound", d.finish, x -> {
            List<Sound> l = new ArrayList<>();
            int i = 0;
            for (JsonElement y : JsonView.list(x)) {
                Sound s = sound(y, v.at("finish_sound") + (x.isJsonArray() ? "[" + i++ + "]" : ""), ids);
                if (s != null) l.add(s);
            }
            return List.copyOf(l);
        });
        v.finish();
        return new Effects(style, from, color, glow, light, show, softness, flash, p, start, progress, finish);
    }

    private static Integer color(JsonElement e, String path) {
        String s = JsonView.string(e, path);
        if (s.equals("auto")) return null;
        if (!s.matches("#[0-9a-fA-F]{6}"))
            throw new RuleException(path, "expected \"auto\" or a colour such as \"#7FE0FF\" but got " + e);
        return Integer.parseInt(s.substring(1), 16);
    }

    /** Null means silent. */
    public static Sound sound(JsonElement e, String path, IdCheck ids) {
        ids.field(path, "sound", List.of(), null);
        if (JsonView.isBool(e) && !e.getAsBoolean()) return null;
        if (e.isJsonObject()) {
            JsonView v = JsonView.of(e, path, ids);
            Sound s = new Sound(
                    soundId(v.need("id"), v.at("id"), ids), v.number("volume", 1, 0, 10), v.number("pitch", 1, 0.5, 2));
            v.finish();
            return s;
        }
        return new Sound(soundId(e, path, ids), 1, 1);
    }

    private static String soundId(JsonElement e, String path, IdCheck ids) {
        ids.field(path, "sound", List.of(), null);
        String id = Ids.check(JsonView.string(e, path), path);
        if (!ids.exists("sound", id)) throw ids.unknown("sound", id, path);
        return id;
    }
}
