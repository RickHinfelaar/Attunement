package nl.rickscreations.attunement.core.charge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.core.rule.OutputSpec;

/** One block being tracked. Saved as JSON so every Minecraft version stores the same thing. */
public final class Charge {
    public static final int DATA_VERSION = 1;

    public enum Phase {
        CHARGING,
        HOLDING,
        REVERTING
    }

    public final Placement placement;
    /** Block id expected in the world. Anything else there means the block is gone. */
    public String block;

    public Phase phase = Phase.CHARGING;
    /** Null while no rule applies. */
    public String rule;
    /** Set for chains and spreading. */
    public String forced;
    /** The block the current rule started with. */
    public BlockRef original;

    public OutputSpec.Option output;
    BlockRef savedOutput;
    public double progress, total = 1;
    public int[] fed = {};
    public double boost, boostSpeed = 1;
    public boolean started;
    public int generations = -1;

    /** Progress per tick, before the speed settings of the server. */
    public double rate;

    // Not saved
    /** Speed from blocks around it, and when to look again. */
    public double boosted = 1;

    public long lookAgain;
    public long last, next;
    public int stage = -1;

    public Charge(Placement placement, String block, long now) {
        this.placement = placement;
        this.block = block;
        last = now;
        next = now;
    }

    void clearRule() {
        rule = null;
        original = null;
        output = null;
        savedOutput = null;
        progress = 0;
        fed = new int[0];
        boost = 0;
        started = false;
        rate = 0;
        stage = -1;
        boosted = 1;
        lookAgain = 0;
    }

    /** Progress right now. The stored value is from the last step. */
    public double progressAt(long now, double globalSpeed) {
        return Math.max(0, Math.min(total, progress + rate * Math.max(0, now - last) * globalSpeed));
    }

    boolean fedAnything() {
        for (int f : fed) if (f > 0) return true;
        return false;
    }

    /** @param now the game time that belongs to this save */
    public JsonObject save(long now) {
        JsonObject o = new JsonObject();
        o.addProperty("v", DATA_VERSION);
        o.addProperty("block", block);
        o.addProperty("source", placement.source().name());
        if (placement.face() != null) o.addProperty("face", placement.face().id());
        if (placement.against() != null)
            o.addProperty("against", placement.against().toString());
        if (placement.player() != null) o.addProperty("player", placement.player());
        if (placement.sneaking()) o.addProperty("sneaking", true);
        if (phase != Phase.CHARGING) o.addProperty("phase", phase.name());
        if (forced != null) o.addProperty("forced", forced);
        if (generations >= 0) o.addProperty("generations", generations);
        if (rule == null) return o;
        o.addProperty("rule", rule);
        if (original != null) o.addProperty("original", original.toString());
        BlockRef out = output != null ? new BlockRef(output.block(), output.state()) : savedOutput;
        if (out != null) o.addProperty("output", out.toString());
        o.addProperty("progress", progress);
        o.addProperty("total", total);
        // Progress is from the last step, so remember how long ago that was.
        if (now > last) o.addProperty("ago", now - last);
        if (rate != 0) o.addProperty("rate", rate);
        if (started) o.addProperty("started", true);
        if (fedAnything()) {
            JsonArray a = new JsonArray();
            for (int f : fed) a.add(f);
            o.add("fed", a);
        }
        if (boost > 0) {
            o.addProperty("boost", boost);
            o.addProperty("boost_speed", boostSpeed);
        }
        return o;
    }

    /** Throws an IllegalArgumentException with a readable reason when the data is unusable. */
    public static Charge load(JsonElement e, long now) {
        try {
            JsonObject o = e.getAsJsonObject();
            int v = o.has("v") ? o.get("v").getAsInt() : 1;
            if (v > DATA_VERSION) throw new IllegalArgumentException("saved by a newer version (" + v + ")");
            Placement p = new Placement(
                    Placement.Source.valueOf(o.get("source").getAsString()),
                    o.has("face") ? Dir.byId(o.get("face").getAsString()) : null,
                    o.has("against") ? BlockRef.parse(o.get("against").getAsString()) : null,
                    o.has("player") ? o.get("player").getAsString() : null,
                    o.has("sneaking"));
            // Used as a UUID later on, where a wrong one would look like a broken rule.
            if (p.player() != null) java.util.UUID.fromString(p.player());
            Charge c = new Charge(p, o.get("block").getAsString(), now);
            if (o.has("phase")) c.phase = Phase.valueOf(o.get("phase").getAsString());
            if (o.has("forced")) c.forced = o.get("forced").getAsString();
            if (o.has("generations")) c.generations = o.get("generations").getAsInt();
            if (o.has("rule")) {
                c.rule = o.get("rule").getAsString();
                c.original = BlockRef.parse(o.get("original").getAsString());
                if (o.has("output"))
                    c.savedOutput = BlockRef.parse(o.get("output").getAsString());
                c.progress = o.get("progress").getAsDouble();
                c.total = o.get("total").getAsDouble();
                if (!(c.total >= 1)
                        || !(c.progress >= 0)
                        || Double.isInfinite(c.total)
                        || Double.isInfinite(c.progress))
                    throw new IllegalArgumentException("progress " + c.progress + " of " + c.total);
                if (o.has("ago")) c.last = now - Math.max(0, o.get("ago").getAsLong());
                if (o.has("rate")) c.rate = o.get("rate").getAsDouble();
                if (!(Math.abs(c.rate) <= 1e9)) throw new IllegalArgumentException("rate " + c.rate);
                c.started = o.has("started");
                if (o.has("fed")) {
                    JsonArray a = o.getAsJsonArray("fed");
                    if (a.size() > 1000) throw new IllegalArgumentException(a.size() + " kinds of food");
                    c.fed = new int[a.size()];
                    for (int i = 0; i < c.fed.length; i++)
                        c.fed[i] = Math.max(0, a.get(i).getAsInt());
                }
                if (o.has("boost")) {
                    c.boost = o.get("boost").getAsDouble();
                    c.boostSpeed = o.get("boost_speed").getAsDouble();
                    if (!(c.boost >= 0 && c.boost <= 1e9 && c.boostSpeed >= 0 && c.boostSpeed <= 1e6))
                        throw new IllegalArgumentException("boost " + c.boost + " at " + c.boostSpeed);
                }
            }
            return c;
        } catch (IllegalArgumentException x) {
            throw x;
        } catch (RuntimeException x) {
            throw new IllegalArgumentException("unreadable (" + x + ")", x);
        }
    }
}
