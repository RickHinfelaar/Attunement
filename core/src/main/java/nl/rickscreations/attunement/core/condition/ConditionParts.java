package nl.rickscreations.attunement.core.condition;

import static nl.rickscreations.attunement.core.condition.Conditions.register;

import com.google.gson.*;
import java.util.*;
import nl.rickscreations.attunement.core.data.*;
import nl.rickscreations.attunement.core.json.*;

/** Building blocks shared by the condition groups. */
final class ConditionParts {
    private ConditionParts() {}

    static Text t(String key, Object... args) {
        return Text.of("attunement.condition." + key, args);
    }

    /** Adds how many and on which side, but only when it is not simply "at least one, anywhere". */
    static Text around(Text text, Range count, List<String> sides) {
        Text detail = count.equals(Range.AT_LEAST_ONE) ? null : count.text();
        if (!sides.equals(List.of("any"))) {
            Text side = Text.of("attunement.names", new Names("side", sides));
            detail = detail == null ? side : Text.of("attunement.join", detail, side);
        }
        return detail == null ? text : Text.of("attunement.detail", text, detail);
    }

    interface ViewNumber {
        double get(WorldView w);
    }

    static void number(String key, boolean fixed, boolean atLeast, ViewNumber get) {
        register(key, (e, p, ids) -> {
            Range r = atLeast ? Range.atLeast(e, p, ids) : Range.parse(e, p, ids);
            return Condition.of(fixed, t(key, r.text()), w -> r.test(get.get(w)));
        });
    }

    interface ViewFlag {
        boolean get(WorldView w);
    }

    static void flag(String key, boolean fixed, ViewFlag get) {
        register(key, (e, p, ids) -> {
            if (!JsonView.isBool(e)) throw new RuleException(p, "expected true or false but got " + e);
            boolean want = e.getAsBoolean();
            return Condition.of(fixed, t(key + (want ? "" : ".not")), w -> get.get(w) == want);
        });
    }

    static boolean matches(WorldView w, BlockSpec spec, int dx, int dy, int dz) {
        BlockRef b = w.block(dx, dy, dz);
        return b != null && spec.test(b, w);
    }

    static Range minMax(JsonView v) {
        double min = v.number("min", Double.NEGATIVE_INFINITY, -1e9, 1e9),
                max = v.number("max", Double.POSITIVE_INFINITY, -1e9, 1e9);
        if (min > max)
            throw new RuleException(v.path, "min " + JsonView.trim(min) + " is higher than max " + JsonView.trim(max));
        return new Range(min, max);
    }
}
