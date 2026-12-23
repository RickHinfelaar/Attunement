package nl.rickscreations.attunement.core.action;

import nl.rickscreations.attunement.core.condition.WorldView;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.core.data.Text;
import nl.rickscreations.attunement.core.json.JsonView;
import nl.rickscreations.attunement.core.look.Effects;

/** Something extra that happens when a charge starts, finishes or fails. Add a kind with {@link Actions#register}. */
public interface Action {
    void run(Host h);

    Text describe();

    /** Whether this passes the rule on to other blocks. */
    default boolean spreads() {
        return false;
    }

    interface Parser {
        Action parse(JsonView v);
    }

    /** What an action can do to the world. */
    interface Host {
        WorldView view();

        double random();

        void drop(String item, int count);

        void xp(int amount);

        void function(String id);

        void command(String command);

        void play(Effects.Sound sound);

        void effect(String id, int ticks, int level, double radius);

        void setNeighbor(Dir side, BlockRef to);
        /** Starts the same rule on nearby matching blocks, when the rule is for blocks nobody placed. */
        void spread(int radius, int max, int generations);
    }
}
