package nl.rickscreations.attunement.core.json;

/** A problem in a rule file. The message always starts with the field it is about. */
public class RuleException extends RuntimeException {
    public final String field;

    public RuleException(String field, String message) {
        super("field '" + shorten(field.isEmpty() ? "(whole file)" : field, 200) + "': " + shorten(message, 600));
        this.field = field;
    }

    private static String shorten(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
