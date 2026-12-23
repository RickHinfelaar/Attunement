package nl.rickscreations.attunement.core.data;

import nl.rickscreations.attunement.core.json.RuleException;

public final class Ids {
    /** Ids go over the network with every change, so they stay short. */
    public static final int MAX_LENGTH = 200;

    private Ids() {}

    public static String full(String s) {
        return s.indexOf(':') < 0 ? "minecraft:" + s : s;
    }

    public static boolean valid(String s) {
        if (s.length() > MAX_LENGTH) return false;
        int c = s.indexOf(':');
        String ns = c < 0 ? "minecraft" : s.substring(0, c), path = s.substring(c + 1);
        return ns.matches("[a-z0-9_.-]+") && path.matches("[a-z0-9_./-]+");
    }

    public static String check(String s, String field) {
        if (!valid(s)) throw new RuleException(field, "'" + s + "' is not a valid id (use lowercase namespace:name)");
        return full(s);
    }
}
