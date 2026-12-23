package nl.rickscreations.attunement.rules;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.regex.Pattern;
import nl.rickscreations.attunement.world.JsonFiles;

/** The files that commands write: one for each rule, in a folder of their own. No other file is ever changed. */
public final class RuleFiles {
    /** Inside config/attunement. */
    public static final String FOLDER = "edited/";

    private static final Gson GSON =
            new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Pattern PART = Pattern.compile("[a-z0-9_-]([a-z0-9_.-]{0,62}[a-z0-9_-])?");
    /** Names Windows keeps for devices, with any extension. */
    private static final Pattern RESERVED = Pattern.compile("(con|prn|aux|nul|com[0-9]|lpt[0-9])(\\..*)?");

    private RuleFiles() {}

    /** The key of this file among all sources. */
    static String key(String id) {
        return "config:" + FOLDER + id.replace(':', '/');
    }

    /** How messages call this file. */
    static String name(String id) {
        return "config/attunement/" + FOLDER + id.replace(':', '/') + ".json";
    }

    /** Refuses every id that could end up as another file than the one it names. */
    static Path path(Path root, String id) throws EditException {
        String[] parts = id.replace(':', '/').split("/", -1);
        boolean ok = parts.length <= 8 && id.length() <= 150;
        for (String part : parts)
            ok &= PART.matcher(part).matches() && !RESERVED.matcher(part).matches();
        if (!ok) throw new EditException("attunement.edit.bad_id", id);
        Path base = root.resolve(FOLDER).normalize(), file = base.resolve(String.join("/", parts) + ".json");
        if (!file.normalize().startsWith(base)) throw new EditException("attunement.edit.bad_id", id);
        return file;
    }

    /** A name for an export, without folders. */
    static String plainName(String name) throws EditException {
        if (!PART.matcher(name).matches() || RESERVED.matcher(name).matches())
            throw new EditException("attunement.edit.bad_name", name);
        return name;
    }

    /** False when a link anywhere below the root would take this file somewhere else. The root itself may be one. */
    private static boolean staysIn(Path root, Path file) throws IOException {
        if (Files.notExists(root)) return true;
        Path at = file.getParent();
        while (Files.notExists(at, LinkOption.NOFOLLOW_LINKS)) at = at.getParent();
        return at.toRealPath().equals(root.toRealPath().resolve(root.relativize(at))) && !Files.isSymbolicLink(file);
    }

    static String text(JsonElement json) {
        return GSON.toJson(json) + "\n";
    }

    /** Writes the whole file or nothing. The version before stays next to it as .bak. */
    static void write(Path root, Path file, JsonElement json) throws IOException {
        if (!staysIn(root, file)) throw new IOException(file + " leaves its folder through a link");
        String text = text(json);
        if (text.length() > JsonFiles.MAX_CHARS) throw new IOException("the file would be too large");
        Files.createDirectories(file.getParent());
        backup(file);
        Path part = Files.createTempFile(file.getParent(), "attunement", ".part");
        try {
            Files.writeString(part, text);
            try {
                Files.move(part, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(part);
        }
    }

    static void delete(Path root, Path file) throws IOException {
        if (!staysIn(root, file)) throw new IOException(file + " leaves its folder through a link");
        if (Files.notExists(file)) return;
        backup(file);
        Files.delete(file);
    }

    private static void backup(Path file) throws IOException {
        if (Files.exists(file)) Files.copy(file, Path.of(file + ".bak"), StandardCopyOption.REPLACE_EXISTING);
    }

    static JsonElement read(Path root, Path file) throws IOException {
        if (!staysIn(root, file)) throw new IOException(file + " leaves its folder through a link");
        try (Reader r = Files.newBufferedReader(file)) {
            return JsonFiles.read(r);
        }
    }
}
