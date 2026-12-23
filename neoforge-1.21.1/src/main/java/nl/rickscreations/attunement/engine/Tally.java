package nl.rickscreations.attunement.engine;

import java.util.HashMap;
import java.util.Map;
import nl.rickscreations.attunement.core.charge.Charge;

/** How many charges are running: in total, per rule, per player, and per rule and player. */
final class Tally {
    int all;
    private final Map<String, Integer> counts = new HashMap<>();

    int get(String key) {
        return counts.getOrDefault(key, 0);
    }

    int ofPlayer(String player) {
        return get("player " + player);
    }

    void add(String rule, String player) {
        all++;
        counts.merge(rule, 1, Integer::sum);
        if (player == null) return;
        counts.merge("player " + player, 1, Integer::sum);
        counts.merge(rule + "|" + player, 1, Integer::sum);
    }

    void addAll(ChunkCharges chunk) {
        for (Charge c : chunk.map.values())
            if (c.started && c.phase == Charge.Phase.CHARGING && c.rule != null) add(c.rule, c.placement.player());
    }
}
