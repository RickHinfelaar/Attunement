package nl.rickscreations.attunement.core.look;

/** Shapes how the charge builds up. The total time stays the same. */
public enum Easing {
    LINEAR,
    EASE_IN,
    EASE_OUT,
    EASE_IN_OUT,
    BOUNCE;

    public static final String[] NAMES = {"linear", "ease_in", "ease_out", "ease_in_out", "bounce"};

    public static Easing byId(String s) {
        return valueOf(s.toUpperCase(java.util.Locale.ROOT));
    }

    public double apply(double t) {
        t = Math.max(0, Math.min(1, t));
        return switch (this) {
            case LINEAR -> t;
            case EASE_IN -> t * t;
            case EASE_OUT -> 1 - (1 - t) * (1 - t);
            case EASE_IN_OUT -> t < 0.5 ? 2 * t * t : 1 - 2 * (1 - t) * (1 - t);
            case BOUNCE -> t + Math.sin(t * Math.PI * 4) * 0.08 * (1 - t) * (t > 0 ? 1 : 0);
        };
    }
}
