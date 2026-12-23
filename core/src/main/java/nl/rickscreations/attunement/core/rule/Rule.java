package nl.rickscreations.attunement.core.rule;

import com.google.gson.*;
import java.util.*;
import nl.rickscreations.attunement.core.action.*;
import nl.rickscreations.attunement.core.charge.*;
import nl.rickscreations.attunement.core.condition.*;
import nl.rickscreations.attunement.core.data.*;
import nl.rickscreations.attunement.core.json.*;
import nl.rickscreations.attunement.core.look.*;

/** One transformation. Read from JSON by {@link RuleParser}. Immutable. */
public final class Rule {
    public record Feed(
            IdSpec item, int count, boolean required, double speed, int ticks, boolean hand, boolean dropped) {}

    public record Stage(double at, OutputSpec.Option block, Effects effects, Effects.Sound sound) {}

    public record Multiplier(Condition when, double multiply) {}

    public record After(String mode, int delay, int duration, String chain, boolean repeat) {
        static final After STAY = new After("stay", 0, 0, null, false);
    }

    public record Fail(double chance, OutputSpec.Option output, List<Action> actions) {}
    /** @param drops normal, input, output, nothing or items */
    public record Break(String drops, List<Drop> items, double after, boolean silkTouch, IdSpec tool) {
        static final Break NORMAL = new Break("normal", List.of(), 0, false, null);
    }

    public record Drop(String item, int count) {}

    public record Limits(int perChunk, int perPlayer, int cooldown, int maxUses, String scope) {
        static final Limits NONE = new Limits(0, 0, 0, 0, "world");

        public boolean any() {
            return perChunk > 0 || perPlayer > 0 || cooldown > 0 || maxUses > 0;
        }

        /** Whether uses are counted, over all dimensions and also while a chunk is not loaded. */
        public boolean countsUses() {
            return cooldown > 0 || maxUses > 0;
        }
    }

    public final String id;
    /** The JSON it came from. Sent to clients as is. */
    public final JsonObject source;

    public final BlockSpec input;
    public final OutputSpec output;
    public final int priority;
    public final Condition when;
    public final boolean playerPlacedOnly, fakePlayers, machines;
    public final int duration;
    public final double variation;
    public final Easing easing;
    public final boolean randomTick;
    public final int randomSteps;
    public final List<Multiplier> multipliers;
    public final List<Feed> feed;
    public final String interrupted;
    public final double decaySpeed;
    public final boolean catchUp;
    public final List<Stage> stages;
    public final Limits limits;
    public final Fail fail;
    public final Break onBreak;
    public final After after;
    /** False when the shared booster files do not count for this rule. */
    public final boolean sharedBoosters;
    /** Boosters written inside this rule. */
    public final List<Booster> ownBoosters;
    /** Boosters never make it faster than this. */
    public final double maxBoost;
    /** Who cannot break it while it charges: none, machines or all. */
    public final String protect;

    public final List<Action> onStart, onFinish;
    public final Effects effects;

    Rule(String id, JsonView v) {
        IdCheck ids = v.ids;
        this.id = id;
        source = v.json;
        v.has("id");
        input = RuleParser.required(v, "input", e -> BlockSpec.parse(e, "input", ids));
        output = RuleParser.required(v, "output", e -> OutputSpec.parse(e, "output", ids));
        priority = v.integer("priority", 0, -1_000_000, 1_000_000);
        when = v.read("when", Conditions.ALWAYS, e -> Conditions.parse(e, "when", ids));

        playerPlacedOnly = v.bool("player_placed_only", true);
        fakePlayers = v.bool("fake_players", true);
        machines = v.bool("machines", false);

        duration = Math.max(1, v.ticks("duration", 200));
        variation = v.number("variation", 0, 0, 0.95);
        easing = Easing.byId(v.choice("easing", "linear", Easing.NAMES));
        randomTick = v.choice("mode", "timed", "timed", "random_tick").equals("random_tick");
        randomSteps = v.integer("random_steps", 1, 1, 100);
        multipliers = v.read("speed", List.of(), e -> RuleParser.multipliers(e, ids));
        feed = v.read("feed", List.of(), e -> RuleParser.feeds(e, ids));
        interrupted = v.choice("interrupted", "pause", "pause", "reset", "decay");
        decaySpeed = v.number("decay_speed", 1, 0.01, 1000);
        catchUp = v.choice("unloaded", "pause", "pause", "catch_up").equals("catch_up");

        boolean flag = v.has("boosters") && JsonView.isBool(v.get("boosters"));
        sharedBoosters = !flag || v.bool("boosters", true);
        ownBoosters = flag ? List.of() : v.read("boosters", List.of(), e -> RuleParser.boosters(id, e, ids));
        maxBoost = v.number("max_boost", 16, 1, 1000);

        effects = v.read("effects", Effects.DEFAULT, e -> Effects.parse(e, "effects", ids, Effects.DEFAULT));
        stages = v.read("stages", List.of(), e -> RuleParser.stages(e, ids, effects));
        limits = v.read("limits", Limits.NONE, e -> RuleParser.limits(e, ids));
        fail = v.read("fail", null, e -> RuleParser.fail(e, ids));
        protect = v.choice("protect", "machines", "none", "machines", "all");
        onBreak = v.read("on_break", Break.NORMAL, e -> RuleParser.onBreak(e, ids));
        after = v.read("after", After.STAY, e -> RuleParser.after(e, ids));
        onStart = v.read("on_start", List.of(), e -> Actions.parse(e, "on_start", ids));
        onFinish = v.read("on_finish", List.of(), e -> Actions.parse(e, "on_finish", ids));
        calm = !randomTick
                && feed.isEmpty()
                && when.changes() != Condition.Changes.ANY_TIME
                && multipliers.stream().allMatch(m -> m.when().changes() != Condition.Changes.ANY_TIME);
    }

    public boolean accepts(Placement.Source s) {
        return switch (s) {
            case PLAYER -> true;
            case FAKE_PLAYER -> !playerPlacedOnly || fakePlayers;
            case MACHINE -> !playerPlacedOnly || machines;
            case NATURAL -> !playerPlacedOnly;
        };
    }

    /** Only a change right next to the block can matter, and the engine sees those, so there is no need to keep looking. */
    public final boolean calm;

    /** False when a condition that can never change already fails. */
    public boolean possible(WorldView w) {
        return !(when instanceof Conditions.All a) || a.possible(w);
    }

    /** Index of the stage at this eased progress, or -1 before the first. */
    public int stageAt(double eased) {
        int s = -1;
        for (int i = 0; i < stages.size(); i++) if (eased >= stages.get(i).at - 1e-9) s = i;
        return s;
    }

    public Effects effectsAt(double eased) {
        int s = stageAt(eased);
        return s < 0 ? effects : stages.get(s).effects;
    }

    /** Start and end of the part of the charge during which the shown block stays the same. */
    public double[] segment(double eased) {
        double from = 0, to = 1;
        for (Stage s : stages)
            if (s.block != null) {
                if (eased >= s.at - 1e-9) from = s.at;
                else {
                    to = s.at;
                    break;
                }
            }
        return new double[] {from, to};
    }

    @Override
    public String toString() {
        return id;
    }
}
