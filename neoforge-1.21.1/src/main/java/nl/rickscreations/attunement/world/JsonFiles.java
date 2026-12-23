package nl.rickscreations.attunement.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** Reads rule files without trusting their size. */
public final class JsonFiles {
    public static final int MAX_CHARS = 1_000_000, MAX_FILES = 5000, MAX_DEPTH = 16;

    private JsonFiles() {}

    public static JsonElement read(Reader in) throws IOException {
        StringBuilder text = new StringBuilder();
        char[] part = new char[8192];
        for (int n; (n = in.read(part)) >= 0; ) {
            text.append(part, 0, n);
            if (text.length() > MAX_CHARS)
                throw new JsonParseException("the file is larger than " + MAX_CHARS + " characters");
        }
        return JsonParser.parseString(text.toString());
    }

    /** All .json files below a folder, in a fixed order. Links are left alone, so nothing outside the folder is read. */
    public static List<Path> in(Path folder) throws IOException {
        try (Stream<Path> files = Files.walk(folder, MAX_DEPTH)) {
            return files.filter(p -> p.toString().endsWith(".json"))
                    .filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                    .sorted()
                    .limit(MAX_FILES)
                    .toList();
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }
}
