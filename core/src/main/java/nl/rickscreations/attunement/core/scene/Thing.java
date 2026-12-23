package nl.rickscreations.attunement.core.scene;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import nl.rickscreations.attunement.core.data.BlockSpec;
import nl.rickscreations.attunement.core.data.IdSpec;

/** Something that stands around the charging block. With several options, any one of them is fine. */
public sealed interface Thing {
    /** Ids and tags, to compare two things. */
    List<String> options();

    /** True when everything this can be is also good enough for the other. */
    default boolean fits(Thing other) {
        if (other.getClass() != getClass()) return false;
        Set<String> all = new HashSet<>(other.options());
        return all.containsAll(options());
    }

    record Blocks(BlockSpec spec) implements Thing {
        @Override
        public List<String> options() {
            return spec.names().ids();
        }
    }

    record Fluid(IdSpec spec) implements Thing {
        @Override
        public List<String> options() {
            return spec.entries();
        }
    }

    /** Any block will do. */
    record AnyBlock() implements Thing {
        @Override
        public List<String> options() {
            return List.of();
        }
    }
}
