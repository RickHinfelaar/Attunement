package nl.rickscreations.attunement.core.charge;

import java.util.List;
import nl.rickscreations.attunement.core.action.Action;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.IdCheck;
import nl.rickscreations.attunement.core.data.IdSpec;
import nl.rickscreations.attunement.core.look.Easing;
import nl.rickscreations.attunement.core.look.Effects;
import nl.rickscreations.attunement.core.rule.Booster;
import nl.rickscreations.attunement.core.rule.OutputSpec;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.core.rule.RuleBook;

/** Moves one charge forward. All game access goes through the host, so this runs in plain unit tests. */
public final class ChargeMachine {
    /** Longest time without a step, also when nothing around the block matters. */
    public static final int SLEEP = 100;
    /** Returned when the block no longer needs tracking. */
    public static final int REMOVE = -1;

    private ChargeMachine() {}

    /** Returns the ticks until the next step, or REMOVE. A rule that throws is switched off and the block stays as it is. */
    public static int step(Charge c, ChargeHost h, long now) {
        Rule rule = h.rules().get(c.rule);
        try {
            return run(c, h, now);
        } catch (Throwable t) {
            Rule at = h.rules().get(c.rule);
            if (at == null) at = rule;
            if (at != null && h.rules().disable(at.id)) h.ruleFailed(at, t);
            else if (at == null) return REMOVE;
            return restore(c, h);
        }
    }

    /** Puts an intermediate stage block back to what the player placed. */
    private static int restore(Charge c, ChargeHost h) {
        try {
            if (c.phase == Charge.Phase.CHARGING
                    && c.original != null
                    && !c.original.id().equals(c.block)) swap(c, h, c.original);
            c.clearRule();
            h.changed(c);
        } catch (Throwable ignored) {
            /* the world itself refuses: leave it alone */
        }
        return REMOVE;
    }

    private static boolean swap(Charge c, ChargeHost h, BlockRef to) {
        String before = c.block;
        c.block = to.id();
        if (h.setBlock(to)) return true;
        c.block = before;
        return false;
    }

    private static int run(Charge c, ChargeHost h, long now) {
        double dt = Math.max(0, now - c.last) * h.globalSpeed();
        long ticks = Math.max(0, now - c.last);
        c.last = now;
        BlockRef cur = h.current();
        if (cur == null) return 2 * h.checkInterval();
        if (!cur.id().equals(c.block)) return REMOVE;
        return switch (c.phase) {
            case CHARGING -> charge(c, h, cur, dt, ticks);
            case HOLDING -> hold(c, h, dt);
            case REVERTING -> revert(c, h, dt);
        };
    }

    private static int charge(Charge c, ChargeHost h, BlockRef cur, double dt, long ticks) {
        Rule rule = h.rules().get(c.rule);
        if (c.rule != null && rule == null) {
            // The rule was removed while it was running: give the original block back.
            if (c.original != null && !c.original.id().equals(c.block) && !swap(c, h, c.original)) return REMOVE;
            c.clearRule();
            h.changed(c);
            cur = h.current();
        }
        // The stored progress is from the last step, which may be a while ago.
        if (c.progress + c.rate * dt <= 0 && !c.fedAnything()) {
            RuleBook.Selection s = h.rules().select(cur, h.view(), c.forced, h::ruleFailed);
            if (!s.possible()) {
                if (c.rule != null) {
                    c.clearRule();
                    h.changed(c);
                }
                return REMOVE;
            }
            if (s.rule() == null) {
                if (c.rule != null) {
                    c.clearRule();
                    h.changed(c);
                }
                return s.calm() ? SLEEP : 2 * h.checkInterval();
            }
            if (!s.rule().id.equals(c.rule)) {
                rule = s.rule();
                c.clearRule();
                c.output = rule.output.pick(h.view(), h.random());
                if (c.output == null) return 2 * h.checkInterval();
                c.rule = rule.id;
                c.original = cur;
                c.total = Math.max(1, rule.duration * (1 + (h.random() * 2 - 1) * rule.variation));
                c.fed = new int[rule.feed.size()];
                h.changed(c);
            }
        }
        if (c.output == null) resumeOutput(c, h, rule);
        if (c.fed.length != rule.feed.size()) c.fed = java.util.Arrays.copyOf(c.fed, rule.feed.size());

        double before = c.progress, oldRate = c.rate;
        c.progress = clamp(c.progress + c.rate * dt, 0, c.total);
        if (c.rate > 0 && c.boost > 0) c.boost = Math.max(0, c.boost - dt);

        boolean ok = rule.when.test(h.view());
        if (ok)
            for (int i = 0; i < rule.feed.size(); i++) {
                Rule.Feed f = rule.feed.get(i);
                int want = f.dropped() ? wants(c, rule, i) : 0;
                if (want > 0) fed(c, rule, i, h.takeDropped(f.item(), want));
            }
        boolean ready = ok;
        for (int i = 0; i < rule.feed.size() && ready; i++)
            if (rule.feed.get(i).required() && c.fed[i] < rule.feed.get(i).count()) ready = false;
        if (ready && !c.started) {
            if (h.mayStart(c, rule)) {
                c.started = true;
                sound(h, rule.effects.start());
                for (Action a : rule.onStart) a.run(h);
                if (!still(c, h)) return REMOVE;
                h.changed(c);
            } else ready = false;
        }

        boolean jumped = false;
        if (ready) {
            double speed = c.boost > 0 ? c.boostSpeed : 1;
            for (Rule.Multiplier m : rule.multipliers) if (m.when().test(h.view())) speed *= m.multiply();
            List<Booster> around = h.rules().boosters(rule);
            if (!around.isEmpty()) {
                if (c.last >= c.lookAgain) {
                    c.boosted = Math.min(Booster.speed(around, h.view()), Math.min(rule.maxBoost, h.maxBoost()));
                    c.lookAgain = c.last + Booster.interval(around);
                }
                speed *= c.boosted;
            }
            if (rule.randomTick) {
                c.rate = 0;
                double chance = 1 - Math.pow(1 - clamp(h.randomTickChance() * speed * h.globalSpeed(), 0, 1), ticks);
                if (h.random() < chance) {
                    c.progress = Math.min(c.total, c.progress + c.total / rule.randomSteps);
                    jumped = true;
                }
            } else c.rate = speed;
        } else if (!ok && c.progress > 0)
            switch (rule.interrupted) {
                case "reset" -> {
                    c.progress = 0;
                    c.rate = 0;
                    c.started = false;
                    jumped = true;
                }
                case "decay" -> {
                    c.rate = -rule.decaySpeed;
                    if (c.progress <= 0) c.started = false;
                }
                default -> c.rate = 0;
            }
        else {
            c.rate = 0;
            if (!ok) c.started = false;
        }

        double eased = rule.easing.apply(c.progress / c.total);
        int stage = rule.stageAt(eased);
        if (stage != c.stage) {
            if (stage > c.stage && stage >= 0 && c.started)
                sound(h, rule.stages.get(stage).sound());
            c.stage = stage;
            jumped = true;
            BlockRef want = shown(c, rule, h);
            if (!want.id().equals(c.block) && !swap(c, h, want)) return restore(c, h);
        }
        if (ready && c.progress >= c.total - 1e-6) return complete(c, h, rule);
        if (jumped || Math.abs(oldRate - c.rate) > 1e-9 || before > 0 && c.progress <= 0) h.changed(c);

        int look = h.checkInterval();
        // While the conditions fail only a neighbour can help. A limit that is full can clear at any time.
        if (c.rate == 0) return !ok && h.rules().calm(rule) ? SLEEP : ready || c.started ? look : 2 * look;
        double left = c.rate > 0 ? nextMark(rule, eased, c) : c.progress / -c.rate;
        if (c.rate > 0 && c.boost > 0) left = Math.min(left, c.boost);
        int longest = look;
        if (h.rules().calm(rule)) {
            longest = h.longStep(rule);
            if (!h.rules().boosters(rule).isEmpty()) longest = (int) clamp(c.lookAgain - c.last, 1, longest);
        }
        return (int) clamp(Math.ceil(left / Math.max(1e-6, h.globalSpeed()) - 1e-6), 1, longest);
    }

    private static boolean still(Charge c, ChargeHost h) {
        BlockRef b = h.current();
        return b != null && b.id().equals(c.block);
    }

    /** Ticks of progress until the end or the next stage. */
    private static double nextMark(Rule rule, double eased, Charge c) {
        double left = (c.total - c.progress) / c.rate;
        // Easing curves have no cheap inverse, so just look more often when a stage is ahead.
        for (Rule.Stage s : rule.stages)
            if (s.at() > eased)
                return rule.easing == Easing.LINEAR
                        ? Math.min(left, (s.at() * c.total - c.progress) / c.rate + 1e-4)
                        : Math.min(left, 2);
        return left;
    }

    /** The block that should be visible in the world at the current stage. */
    private static BlockRef shown(Charge c, Rule rule, ChargeHost h) {
        for (int i = c.stage; i >= 0; i--)
            if (rule.stages.get(i).block() != null)
                return rule.stages.get(i).block().resolve(c.original, h.blocks());
        return c.original;
    }

    /** What the current part of the charge is turning into. */
    public static BlockRef target(Charge c, Rule rule, IdCheck blocks) {
        if (c.phase == Charge.Phase.REVERTING) return c.original;
        for (int i = c.stage + 1; i < rule.stages.size(); i++)
            if (rule.stages.get(i).block() != null)
                return rule.stages.get(i).block().resolve(c.original, blocks);
        return c.output == null ? c.original : c.output.resolve(c.original, blocks);
    }

    /** After loading, find the saved output in the rule again. A changed rule picks a new one. */
    private static void resumeOutput(Charge c, ChargeHost h, Rule rule) {
        if (c.savedOutput != null)
            for (OutputSpec.Option o : rule.output.all())
                if (o.block().equals(c.savedOutput.id()) && new BlockRef(o.block(), o.state()).equals(c.savedOutput)) {
                    c.output = o;
                    break;
                }
        if (c.output == null) c.output = rule.output.pick(h.view(), h.random());
        if (c.output == null) c.output = rule.output.all().get(0);
        c.stage = rule.stageAt(rule.easing.apply(c.progress / c.total));
        h.changed(c);
    }

    private static int complete(Charge c, ChargeHost h, Rule rule) {
        BlockRef in = c.original;
        boolean failed = rule.fail != null && h.random() < rule.fail.chance();
        BlockRef out = failed
                ? rule.fail.output() == null ? in : rule.fail.output().resolve(in, h.blocks())
                : c.output.resolve(in, h.blocks());
        // Refused by the game: keep the player's block and stop.
        if (!swap(c, h, out)) return restore(c, h);
        h.used(c, rule);
        h.finished(c, rule);
        for (Effects.Sound s : rule.effects.finish()) h.play(s);
        for (Action a : failed ? rule.fail.actions() : rule.onFinish) a.run(h);
        // An action may have changed or removed the block.
        if (failed || !still(c, h) || out.isAir()) return REMOVE;
        switch (rule.after.mode()) {
            case "revert" -> {
                c.phase = Charge.Phase.HOLDING;
                c.progress = 0;
                c.total = rule.after.delay();
                c.rate = 1;
                c.stage = -1;
                c.boost = 0;
                return (int) clamp(c.total / Math.max(1e-6, h.globalSpeed()), 1, 100);
            }
            case "chain" -> {
                String next = rule.after.chain();
                if (!next.equals("any") && h.rules().get(next) == null) return REMOVE;
                c.clearRule();
                c.forced = next;
                return 1;
            }
            default -> {
                return REMOVE;
            }
        }
    }

    private static int hold(Charge c, ChargeHost h, double dt) {
        Rule rule = h.rules().get(c.rule);
        if (rule == null) return REMOVE;
        c.progress += dt;
        if (c.progress < c.total)
            return (int) clamp(Math.ceil((c.total - c.progress) / Math.max(1e-6, h.globalSpeed())), 1, 100);
        c.phase = Charge.Phase.REVERTING;
        c.progress = 0;
        c.total = Math.max(1, rule.after.duration());
        c.rate = 1;
        h.changed(c);
        return (int) clamp(Math.ceil(c.total / Math.max(1e-6, h.globalSpeed())), 1, SLEEP);
    }

    private static int revert(Charge c, ChargeHost h, double dt) {
        Rule rule = h.rules().get(c.rule);
        c.progress += dt;
        if (c.progress < c.total)
            return (int) clamp(Math.ceil((c.total - c.progress) / Math.max(1e-6, h.globalSpeed())), 1, SLEEP);
        if (!swap(c, h, c.original)) return REMOVE;
        if (rule != null) h.finished(c, rule);
        if (rule == null || !rule.after.repeat()) return REMOVE;
        c.phase = Charge.Phase.CHARGING;
        c.clearRule();
        return 1;
    }

    // ---- feeding ----

    /** How many items feed i can still take. */
    public static int wants(Charge c, Rule rule, int i) {
        Rule.Feed f = rule.feed.get(i);
        if (c.phase != Charge.Phase.CHARGING || i >= c.fed.length) return 0;
        if (f.required()) return Math.max(0, f.count() - c.fed[i]);
        // Boosts wait for the required items, and top up to one running boost at a time.
        for (int j = 0; j < rule.feed.size(); j++)
            if (rule.feed.get(j).required() && c.fed[j] < rule.feed.get(j).count()) return 0;
        return c.boost > 0 ? 0 : f.count() - c.fed[i];
    }

    public static void fed(Charge c, Rule rule, int i, int count) {
        if (count <= 0) return;
        Rule.Feed f = rule.feed.get(i);
        c.fed[i] += count;
        if (!f.required() && c.fed[i] >= f.count()) {
            c.fed[i] = 0;
            c.boost = f.ticks();
            c.boostSpeed = f.speed();
        }
    }

    private static void sound(ChargeHost h, Effects.Sound s) {
        if (s != null) h.play(s);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** What breaking the block now should drop: null for the normal drops. */
    public static List<Rule.Drop> breakDrops(
            Charge c, Rule rule, IdCheck blocks, boolean silkTouch, java.util.function.Predicate<IdSpec> tool) {
        Rule.Break b = rule.onBreak;
        if (c.phase != Charge.Phase.CHARGING || b.drops().equals("normal") || c.progress / c.total < b.after())
            return null;
        if (b.silkTouch() && !silkTouch || b.tool() != null && !tool.test(b.tool())) return null;
        return switch (b.drops()) {
            case "nothing" -> List.of();
            case "input" -> List.of(new Rule.Drop(c.original.id(), 1));
            case "output" -> List.of(new Rule.Drop(c.output == null ? c.original.id() : c.output.block(), 1));
            default -> b.items();
        };
    }
}
