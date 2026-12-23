package nl.rickscreations.attunement.core.json;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.IdCheck;

/** Collects every problem in one file, so an author can fix them all in one go. Also answers id questions. */
public final class ParseLog implements IdCheck {
    public final List<String> errors = new ArrayList<>(), warnings = new ArrayList<>();
    private final IdCheck ids;

    public ParseLog(IdCheck ids) {
        this.ids = ids;
    }

    public void error(RuleException e) {
        if (!errors.contains(e.getMessage())) errors.add(e.getMessage());
    }

    public void warn(String field, String message) {
        warnings.add(new RuleException(field, message).getMessage());
    }

    @Override
    public boolean exists(String kind, String id) {
        return ids.exists(kind, id);
    }

    @Override
    public List<String> all(String kind) {
        return ids.all(kind);
    }

    @Override
    public Map<String, List<String>> properties(String blockId) {
        return ids.properties(blockId);
    }

    @Override
    public boolean modLoaded(String modId) {
        return ids.modLoaded(modId);
    }

    @Override
    public void field(String path, String kind, List<String> values, Object normal) {
        ids.field(path, kind, values, normal);
    }

    @Override
    public BlockRef defaultState(String blockId) {
        return ids.defaultState(blockId);
    }

    /** Records the problem and carries on with the default when a log is attached, otherwise throws. */
    public static <T> T attempt(IdCheck ids, T def, java.util.function.Supplier<T> read) {
        if (!(ids instanceof ParseLog log)) return read.get();
        try {
            return read.get();
        } catch (RuleException e) {
            log.error(e);
            return def;
        }
    }
}
