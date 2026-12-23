package nl.rickscreations.attunement.core.data;

import java.util.List;
import java.util.Map;
import nl.rickscreations.attunement.core.json.JsonView;
import nl.rickscreations.attunement.core.json.RuleException;

/** What the platform can tell the parser about registered things, so typos are reported when a file loads. */
public interface IdCheck {
    /** Kinds: block, item, entity, fluid, sound, particle, effect. */
    boolean exists(String kind, String id);

    /** Every known id of a kind, only used to suggest a fix for a typo. */
    default List<String> all(String kind) {
        return List.of();
    }

    default RuleException unknown(String kind, String id, String field) {
        return new RuleException(field, "there is no " + kind + " '" + id + "'" + JsonView.hint(id, all(kind)));
    }

    /** Property name to allowed values, or null when the block is unknown. */
    Map<String, List<String>> properties(String blockId);

    boolean modLoaded(String modId);

    /**
     * Hears about every field that is read, for suggestions and for checking the documentation.
     *
     * @param kind what belongs in it, such as number, time or block, or null when only its name is known
     * @param values the only possible values, empty when there are too many
     * @param normal the value it has when it is left out, or null
     */
    default void field(String path, String kind, List<String> values, Object normal) {}

    /** The full default state of a block. */
    default BlockRef defaultState(String blockId) {
        return new BlockRef(blockId, Map.of());
    }

    IdCheck ANYTHING = new IdCheck() {
        @Override
        public boolean exists(String kind, String id) {
            return true;
        }

        @Override
        public Map<String, List<String>> properties(String blockId) {
            return null;
        }

        @Override
        public boolean modLoaded(String modId) {
            return modId.equals("minecraft");
        }
    };
}
