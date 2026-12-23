package nl.rickscreations.attunement.core.charge;

import nl.rickscreations.attunement.core.action.Action;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.IdCheck;
import nl.rickscreations.attunement.core.data.IdSpec;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.core.rule.RuleBook;

/** What the state machine needs from the game for one block. */
public interface ChargeHost extends Action.Host {
    RuleBook rules();

    IdCheck blocks();
    /** Null when it cannot be read. */
    BlockRef current();
    /** Returns false when the game refused. The old block is still there in that case. */
    boolean setBlock(BlockRef to);
    /** Removes up to max matching dropped items from around the block and returns how many. */
    int takeDropped(IdSpec item, int max);
    /** Rate, rule, stage or progress changed in a way clients cannot predict. */
    void changed(Charge c);
    /** The visible block was just replaced by the result. */
    void finished(Charge c, Rule rule);
    /** True when limits and server caps let this rule start here now. */
    boolean mayStart(Charge c, Rule rule);

    void used(Charge c, Rule rule);

    double globalSpeed();
    /** Most that boosters may do on this server. */
    default double maxBoost() {
        return Double.MAX_VALUE;
    }
    /** Ticks a block may go without a step when nothing around it matters. */
    default int longStep(Rule rule) {
        return ChargeMachine.SLEEP;
    }
    /** Ticks between two looks at conditions that can change at any time. Twice as long while a block waits. */
    default int checkInterval() {
        return 10;
    }
    /** Chance per tick that a random tick hits this block. */
    double randomTickChance();
    /** Called once per failing rule. The rule is already switched off. */
    void ruleFailed(Rule rule, Throwable error);
}
