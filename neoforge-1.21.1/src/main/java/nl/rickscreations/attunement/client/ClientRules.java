package nl.rickscreations.attunement.client;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.core.rule.Booster;
import nl.rickscreations.attunement.core.rule.Parsed;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.core.rule.RuleBook;
import nl.rickscreations.attunement.core.rule.RuleParser;
import nl.rickscreations.attunement.net.Net;
import nl.rickscreations.attunement.world.States;

/** The rules of the server, only used for looks, tooltips and JEI. */
public final class ClientRules {
    private static final int MAX_PARTS = 64;
    private static RuleBook book = RuleBook.EMPTY;
    private static List<Rule> incoming = new ArrayList<>();
    private static List<Booster> boosters = new ArrayList<>();
    private static int parts, unreadable;
    /** Set by the JEI plugin. */
    public static Runnable onChange = () -> {};

    private ClientRules() {}

    public static RuleBook book() {
        return book;
    }

    /** Null when the client does not know the rule. Effects then use their defaults. */
    public static Rule get(String id) {
        return book.get(id);
    }

    public static void receive(Net.Rules p) {
        if (p.first()) {
            incoming = new ArrayList<>();
            boosters = new ArrayList<>();
            parts = 0;
            unreadable = 0;
        }
        if (++parts > MAX_PARTS) {
            if (parts == MAX_PARTS + 1)
                Attunement.LOG.warn("The server sent too many attunement rules, ignoring the rest");
        } else
            for (Net.RuleText t : p.list()) {
                try {
                    var json = JsonParser.parseString(t.json());
                    if (RuleParser.isBooster(json)) {
                        Parsed<Booster> b = RuleParser.booster(t.id(), json, States.IDS);
                        if (b.value() != null) boosters.add(b.value());
                        else unreadable++;
                        continue;
                    }
                    Parsed<Rule> r = RuleParser.rule(t.id(), json, States.IDS);
                    if (r.value() != null) incoming.add(r.value());
                    else unreadable++;
                } catch (JsonParseException | IllegalStateException e) {
                    unreadable++;
                }
            }
        if (!p.last()) return;
        book = new RuleBook(incoming, boosters);
        incoming = new ArrayList<>();
        // Usually a mod or version that differs between client and server.
        if (unreadable > 0)
            Attunement.LOG.warn(
                    "{} attunement rule(s) from the server are not readable here. They still work, with default effects.",
                    unreadable);
        try {
            onChange.run();
        } catch (RuntimeException | LinkageError e) {
            Attunement.LOG.error("Could not refresh the JEI pages", e);
        }
    }

    public static void clear() {
        book = RuleBook.EMPTY;
    }
}
