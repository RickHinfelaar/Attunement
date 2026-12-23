package nl.rickscreations.attunement.core.rule;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import nl.rickscreations.attunement.core.charge.Placement;
import nl.rickscreations.attunement.core.condition.Condition;
import nl.rickscreations.attunement.core.condition.WorldView;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.BlockSpec;
import nl.rickscreations.attunement.core.json.JsonView;

/** All active rules, in a fixed order: priority, then number of conditions, then id. */
public final class RuleBook {
    public static final RuleBook EMPTY = new RuleBook(List.of());

    private final Map<String, Rule> byId = new LinkedHashMap<>();
    private final Map<String, List<Rule>> byBlock = new HashMap<>();
    /** Rules that threw. They stay off until the next reload. */
    private final Set<String> broken = new HashSet<>();

    public final boolean anyMachine, anyNatural;

    private final List<Booster> boosters;
    private final Map<String, List<Booster>> boostersOf = new HashMap<>();
    /** Rules that only a change next to the block can wake or slow down. */
    private final Set<String> calm = new HashSet<>();

    public RuleBook(Collection<Rule> rules) {
        this(rules, List.of());
    }

    public RuleBook(Collection<Rule> rules, Collection<Booster> boosters) {
        List<Rule> sorted = new ArrayList<>(rules);
        sorted.sort(Comparator.<Rule>comparingInt(r -> -r.priority)
                .thenComparingInt(r -> -r.when.weight())
                .thenComparing(r -> r.id));
        boolean m = false, n = false;
        for (Rule r : sorted) {
            byId.put(r.id, r);
            m |= r.accepts(Placement.Source.MACHINE);
            n |= r.accepts(Placement.Source.NATURAL);
        }
        anyMachine = m;
        anyNatural = n;
        this.boosters = List.copyOf(boosters);
        for (Rule r : sorted) {
            List<Booster> l = new ArrayList<>(r.ownBoosters);
            if (r.sharedBoosters) for (Booster b : boosters) if (b.appliesTo(r)) l.add(b);
            boostersOf.put(r.id, List.copyOf(l));
            if (r.calm && Booster.calm(l)) calm.add(r.id);
        }
    }

    public Collection<Rule> all() {
        return byId.values();
    }

    /** The booster files. */
    public List<Booster> boosters() {
        return boosters;
    }
    /** Everything that can speed up this rule. */
    public List<Booster> boosters(Rule r) {
        return boostersOf.getOrDefault(r.id, List.of());
    }

    /** True when there is no need to look at this rule's surroundings again until a neighbour changes. */
    public boolean calm(Rule r) {
        return calm.contains(r.id);
    }

    /** Null when missing or switched off after an error. */
    public Rule get(String id) {
        return id == null || broken.contains(id) ? null : byId.get(id);
    }

    public boolean disable(String id) {
        return broken.add(id);
    }

    public boolean isBroken(String id) {
        return broken.contains(id);
    }

    /** Rules whose input can be this block, ignoring state. Cached: call {@link #tagsChanged} when tags reload. */
    public List<Rule> forBlock(String id, BlockSpec.WorldTags tags) {
        return byBlock.computeIfAbsent(id, k -> {
            List<Rule> l = new ArrayList<>();
            for (Rule r : byId.values()) if (r.input.testBlock(k, tags)) l.add(r);
            return List.copyOf(l);
        });
    }

    public void tagsChanged() {
        byBlock.clear();
    }

    /**
     * @param rule the rule to run now, or null
     * @param possible whether waiting can still help
     * @param calm whether only a change next to the block can help
     */
    public record Selection(Rule rule, boolean possible, boolean calm) {}

    /** @param forced only consider this rule ("any" for all) and skip the source check, used by chains and spreading */
    public Selection select(BlockRef block, WorldView w, String forced, BiConsumer<Rule, Throwable> onError) {
        boolean possible = false, calm = true;
        for (Rule r : forBlock(block.id(), w)) {
            if (broken.contains(r.id) || !r.input.test(block, w)) continue;
            if (forced == null ? !r.accepts(w.placement().source()) : !forced.equals("any") && !forced.equals(r.id))
                continue;
            try {
                if (!r.possible(w)) continue;
                possible = true;
                if (r.when.test(w)) return new Selection(r, true, calm);
                calm &= r.when.changes() != Condition.Changes.ANY_TIME;
            } catch (Throwable t) {
                disable(r.id);
                onError.accept(r, t);
            }
        }
        return new Selection(null, possible, calm);
    }

    /** Problems that only show when all rules are known. */
    public List<String> crossCheck() {
        List<String> out = new ArrayList<>();
        for (Booster b : boosters)
            for (String p : b.rules)
                if (!p.equals("*") && byId.keySet().stream().noneMatch(id -> Booster.matches(p, id)))
                    out.add(b.id + ": field 'rules': there is no active rule '" + p + "'"
                            + JsonView.hint(p, byId.keySet()));
        for (Rule r : byId.values()) {
            if (!r.after.mode().equals("chain") || r.after.chain().equals("any")) continue;
            Rule next = byId.get(r.after.chain());
            if (next == null) {
                out.add(r.id + ": field 'after.chain': there is no active rule '" + r.after.chain() + "'"
                        + JsonView.hint(r.after.chain(), byId.keySet()) + " The chain stops here");
                continue;
            }
            Set<String> seen = new HashSet<>();
            List<String> path = new ArrayList<>();
            Rule at = r;
            while (at != null && seen.add(at.id)) {
                path.add(at.id);
                at = at.after.mode().equals("chain") ? byId.get(at.after.chain()) : null;
            }
            // Report a loop once, from its alphabetically first member.
            if (at == r && path.stream().noneMatch(p -> p.compareTo(r.id) < 0))
                out.add(r.id + ": field 'after.chain': this chain never ends: " + String.join(" -> ", path) + " -> "
                        + r.id);
        }
        return out;
    }
}
