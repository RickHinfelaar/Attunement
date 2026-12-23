package nl.rickscreations.attunement.core.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import nl.rickscreations.attunement.core.json.JsonView;
import nl.rickscreations.attunement.core.json.RuleException;

/** {@code 5} (exactly), {@code [1, 5]}, or {@code {"min": 1, "max": 5}} with either side optional. */
public record Range(double min, double max) {
    public static final Range AT_LEAST_ONE = new Range(1, Double.POSITIVE_INFINITY);

    public boolean test(double v) {
        return v >= min && v <= max;
    }

    private static Range exactly(double v) {
        return new Range(v, v);
    }

    public static Range parse(JsonElement e, String path, IdCheck ids) {
        Range r;
        if (JsonView.isNumber(e)) r = exactly(JsonView.number(e, path));
        else if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            if (a.size() != 2) throw new RuleException(path, "expected [min, max] but got " + e);
            r = new Range(JsonView.number(a.get(0), path + "[0]"), JsonView.number(a.get(1), path + "[1]"));
        } else {
            JsonView v = JsonView.of(e, path, ids);
            r = new Range(
                    v.number("min", Double.NEGATIVE_INFINITY, -1e18, 1e18),
                    v.number("max", Double.POSITIVE_INFINITY, -1e18, 1e18));
            v.finish();
        }
        if (r.min > r.max)
            throw new RuleException(
                    path, "min " + JsonView.trim(r.min) + " is higher than max " + JsonView.trim(r.max));
        return r;
    }

    /** Like parse, but a bare number means "at least". Used for counts and levels. */
    public static Range atLeast(JsonElement e, String path, IdCheck ids) {
        return JsonView.isNumber(e)
                ? new Range(JsonView.number(e, path), Double.POSITIVE_INFINITY)
                : parse(e, path, ids);
    }

    public Text text() {
        if (min == max) return Text.of("attunement.range.exact", JsonView.trim(min));
        if (Double.isInfinite(max)) return Text.of("attunement.range.min", JsonView.trim(min));
        if (Double.isInfinite(min)) return Text.of("attunement.range.max", JsonView.trim(max));
        return Text.of("attunement.range.between", JsonView.trim(min), JsonView.trim(max));
    }
}
