package org.kylebeep.legacyconnector.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.neoforged.fml.ModList;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.13.2 to 1.20.1 filled {@code {0}} in every translatable text (its {@code TextComponentMessageFormatHandler}, called by the game's own reader when a
 * text has no {@code %s} or other percent placeholder at all); NeoForge 21.1 does not, so chat lines and tooltips of old mods showed the bare {@code {0}}.
 * Done here for the texts of translated Forge mods only, known by their keys: the game's own and modern mods' texts stay as they are.
 *
 * <p>As in Forge a text with both kinds keeps its {@code {0}}, and a broken pattern stays as written. Forge 1.16.5 and later also left a text alone when only
 * apostrophes would be lost; 1.13.2 to 1.16.1 did not have that rule. Those versions even took the apostrophes out of texts without any placeholder
 * ("It's Bob's" became "Its Bobs"); Forge repaired that, and it is not repeated here.
 */
public final class OldMessageTexts {
    /** A placeholder of the message format; without one nothing is filled. */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\s*\\d");
    /** The game's own pattern ({@code TranslatableContents.FORMAT_PATTERN}): one match, and Forge's step is not reached. */
    private static final Pattern PERCENT = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");

    /** Keys of translated Forge mods whose text has a placeholder, to whether the mod's Forge had the apostrophe rule; null until the mods are known. */
    static volatile Map<String, Boolean> keys;

    private OldMessageTexts() {}

    /** The text to read in place of {@code template}: filled, with its percent signs written so that they stay; the same object when there is nothing to do. */
    public static String fill(String key, String template, Object[] args) {
        if (template == null || template.indexOf('{') < 0 || !PLACEHOLDER.matcher(template).find() || PERCENT.matcher(template).find()) return template;
        Boolean from1165 = keys().get(key);
        String filled = from1165 == null ? null : filled(template, args, from1165);
        return filled == null ? template : filled.replace("%", "%%");
    }

    /** What Forge's handler shows for a text, null when it leaves the text to the game. */
    static String filled(String template, Object[] args, boolean from1165) {
        String out;
        try {
            out = (from1165 ? ForgeMessages.FROM_1_16_5 : ForgeMessages.TO_1_16_1).parseFormat(template, args == null ? new Object[0] : args);
        } catch (RuntimeException e) {
            return null; // Forge caught the broken patterns only; the others ("{0," at the end) ended the game there
        }
        if (from1165 && template.indexOf('\'') >= 0 && template.chars().filter(c -> out.indexOf((char) c) < 0).allMatch(c -> c == '\'')) return null;
        return out;
    }

    private static Map<String, Boolean> keys() {
        Map<String, Boolean> k = keys;
        if (k != null) return k;
        if (Forge1201Runtime.modIds().isEmpty()) return keys = Map.of();
        ModList mods = ModList.get();
        if (mods == null) return Map.of();
        synchronized (OldMessageTexts.class) {
            if (keys == null) keys = read(mods);
            return keys;
        }
    }

    private static Map<String, Boolean> read(ModList mods) {
        Map<String, Boolean> out = new HashMap<>();
        for (String id : Forge1201Runtime.modIds()) {
            var file = mods.getModFileById(id);
            if (file == null) continue;
            String source = Forge1201Runtime.sourceVersion(id);
            collect(file.getFile().findResource("assets"), !Forge1201Runtime.before1165(source) && !source.equals("1.16.1"), out);
        }
        return Map.copyOf(out);
    }

    /** The keys of one mod's English texts, or of all its languages when it has no English. */
    static void collect(Path assets, boolean from1165, Map<String, Boolean> out) {
        if (!Files.isDirectory(assets)) return;
        try (Stream<Path> spaces = Files.list(assets)) {
            for (Path space : (Iterable<Path>) spaces::iterator) {
                Path lang = space.resolve("lang");
                if (!Files.isDirectory(lang)) continue;
                Path english = lang.resolve("en_us.json");
                List<Path> files;
                if (Files.exists(english)) files = List.of(english);
                else try (Stream<Path> all = Files.list(lang)) {
                    files = all.filter(f -> f.toString().endsWith(".json")).toList();
                }
                for (Path f : files) collectFile(f, from1165, out);
            }
        } catch (IOException e) {
            LoggerFactory.getLogger("legacyconnector").warn("Language files of {} cannot be read: {}", assets, e.toString());
        }
    }

    private static void collectFile(Path file, boolean from1165, Map<String, Boolean> out) throws IOException {
        String text = Files.readString(file);
        if (!PLACEHOLDER.matcher(text).find()) return;
        try {
            JsonObject entries = JsonParser.parseString(text).getAsJsonObject();
            for (var e : entries.entrySet()) {
                if (e.getValue().isJsonPrimitive() && PLACEHOLDER.matcher(e.getValue().getAsString()).find()) out.merge(e.getKey(), from1165, Boolean::logicalOr);
            }
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("legacyconnector").warn("Language file {} is broken: {}", file, e.toString());
        }
    }
}
