package nl.rickscreations.attunement.core.condition;

import com.google.gson.JsonElement;
import java.util.List;
import java.util.function.Predicate;
import nl.rickscreations.attunement.core.data.IdCheck;
import nl.rickscreations.attunement.core.data.Text;
import nl.rickscreations.attunement.core.scene.Need;

/** One requirement. Add a new kind with {@link Conditions#register}. */
public interface Condition {
    boolean test(WorldView w);

    Text describe();

    /** When the answer can change for a block that stays where it is. */
    enum Changes {
        /** Lets the engine drop hopeless blocks. */
        NEVER,
        /** Only when one of the six blocks around it changes. The engine sees that by itself, so nobody has to ask again. */
        WITH_NEIGHBORS,
        /** At any time, so the engine keeps asking. */
        ANY_TIME;

        static Changes most(List<Condition> parts) {
            Changes most = NEVER;
            for (Condition c : parts) if (c.changes().compareTo(most) > 0) most = c.changes();
            return most;
        }
    }

    default Changes changes() {
        return Changes.ANY_TIME;
    }

    default boolean fixed() {
        return changes() == Changes.NEVER;
    }

    /** More specific rules win when priority is equal. */
    default int weight() {
        return 1;
    }

    /** What has to be around the block, for recipe viewers. Empty when there is nothing to show. */
    default List<Need> needs() {
        return List.of();
    }

    interface Parser {
        Condition parse(JsonElement value, String path, IdCheck ids);
    }

    static Condition of(boolean fixed, Text text, Predicate<WorldView> test) {
        return around(fixed ? Changes.NEVER : Changes.ANY_TIME, text, List.of(), test);
    }

    static Condition around(Changes changes, Text text, List<Need> needs, Predicate<WorldView> test) {
        return new Simple(changes, text, needs, test);
    }

    record Simple(Changes changes, Text describe, List<Need> needs, Predicate<WorldView> check) implements Condition {
        @Override
        public boolean test(WorldView w) {
            return check.test(w);
        }
    }
}
