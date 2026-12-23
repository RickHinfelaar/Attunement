package nl.rickscreations.attunement.core.rule;

import com.google.gson.JsonElement;
import java.util.function.Function;
import nl.rickscreations.attunement.core.data.IdCheck;
import nl.rickscreations.attunement.core.json.*;

/**
 * The outcome of reading one file.
 *
 * @param value   null when there were errors or the file is not active
 * @param skipped why it is not active, or null. Not an error
 */
public record Parsed<T>(T value, String skipped, ParseLog log) {
    static <T> Parsed<T> read(JsonElement json, IdCheck ids, Function<JsonView, T> reader) {
        ParseLog log = new ParseLog(ids);
        try {
            JsonLimits.check(json);
            JsonView view = JsonView.of(json, "", log);
            // Checked first, so files for missing mods do not complain about that mod's blocks.
            String skipped = RuleParser.header(view);
            if (skipped != null) return new Parsed<>(null, skipped, log);
            T value = reader.apply(view);
            return new Parsed<>(log.errors.isEmpty() ? value : null, null, log);
        } catch (RuleException e) {
            log.error(e);
        } catch (RuntimeException e) {
            log.error(new RuleException("", "could not be read: " + e));
        }
        return new Parsed<>(null, null, log);
    }
}
