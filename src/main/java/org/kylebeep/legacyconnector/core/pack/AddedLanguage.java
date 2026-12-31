package org.kylebeep.legacyconnector.core.pack;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;
import net.minecraft.server.packs.resources.IoSupplier;

/** The words of packs that old mods add at run time: {@code lang/<code>.lang} files, which the game reads as {@code lang/<code>.json} today. */
public final class AddedLanguage {
    /** Number formats, which the old games turned into text ones. */
    private static final Pattern NUMBER = Pattern.compile("%(\\d+\\$)?[\\d\\.]*[df]");

    private AddedLanguage() {}

    /** {@code lang/en_us.json} as the old file's name, or null for a path that is no language file. */
    public static String oldName(String path) {
        return path.startsWith("lang/") && path.endsWith(".json") ? path.substring(0, path.length() - ".json".length()) + ".lang" : null;
    }

    /** One file of all these, later ones over earlier ones; null without any. */
    public static IoSupplier<InputStream> of(List<IoSupplier<InputStream>> jsons, List<IoSupplier<InputStream>> langs) {
        if (jsons.isEmpty() && langs.isEmpty()) return null;
        return () -> {
            JsonObject all = new JsonObject();
            for (var file : jsons) {
                try (InputStream in = file.get()) {
                    if (in != null) JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().entrySet().forEach(e -> all.add(e.getKey(), e.getValue()));
                } catch (IOException | RuntimeException e) {
                    // a file that cannot be read adds nothing
                }
            }
            for (var file : langs) {
                try (InputStream in = file.get()) {
                    if (in != null) read(new String(in.readAllBytes(), StandardCharsets.UTF_8), all);
                } catch (IOException | RuntimeException e) {
                    // as above
                }
            }
            return new ByteArrayInputStream(all.toString().getBytes(StandardCharsets.UTF_8));
        };
    }

    private static void read(String text, JsonObject into) throws IOException {
        String[] lines = text.split("\r?\n|\r");
        for (String line : lines) {
            if (line.isEmpty() || line.charAt(0) != '#' || !line.substring(1).trim().equals("PARSE_ESCAPES")) continue;
            Properties escaped = new Properties(); // Forge read such a file as properties
            escaped.load(new StringReader(text));
            for (String key : escaped.stringPropertyNames()) into.addProperty(key, escaped.getProperty(key));
            return;
        }
        for (String line : lines) {
            int is = line.isEmpty() || line.charAt(0) == '#' ? -1 : line.indexOf('=');
            if (is >= 0) into.addProperty(line.substring(0, is), NUMBER.matcher(line.substring(is + 1)).replaceAll("%$1s"));
        }
    }
}
