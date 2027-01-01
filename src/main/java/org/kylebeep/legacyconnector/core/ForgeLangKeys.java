package org.kylebeep.legacyconnector.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * Forge's own language keys of 1.14.4 to 1.20.1 that NeoForge renamed ({@code forge.container.enchant.limitedEnchantability}): mods show Forge's texts by
 * them (enchanting screens, the error of an enum command argument) and the player saw the bare key. Read under NeoForge's key, so the text is in the
 * player's language. Asked last, so a mod's or pack's own text for the old key wins.
 * Of the keys NeoForge dropped only the one mods still ask for has a text, of this project (the count of mods on a title screen).
 */
public final class ForgeLangKeys {
    private static final Map<String, String> KEYS = read();

    private ForgeLangKeys() {}

    /** The text of an old Forge key, or null when {@code key} is none or the language has no text for today's key. */
    public static String text(String key, Predicate<String> has, UnaryOperator<String> get) {
        String now = key == null ? null : KEYS.get(key);
        if (now != null && now.startsWith("=")) return now.substring(1);
        return now != null && has.test(now) ? get.apply(now) : null;
    }

    static Map<String, String> keys() {
        return KEYS;
    }

    private static Map<String, String> read() {
        Map<String, String> out = new HashMap<>();
        try (InputStream in = ForgeLangKeys.class.getResourceAsStream("/legacyconnector/legacy/forge-lang-keys.tsv")) {
            if (in == null) return out;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null;) {
                int tab = line.indexOf('\t');
                if (tab > 0 && line.charAt(0) != '#') out.put(line.substring(0, tab), line.substring(tab + 1).trim());
            }
        } catch (IOException e) {
            // the keys stay untranslated, as without the table
        }
        return Map.copyOf(out);
    }
}
