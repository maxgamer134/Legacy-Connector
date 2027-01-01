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
 * The vanilla language keys of 1.7.10 and 1.12.2 that 1.21.1 renamed or dropped ({@code enchantment.digging}, {@code potion.moveSpeed.postfix},
 * {@code commands.generic.num.invalid}): mods show vanilla names and messages through them, and the modern game answered with the key itself. A
 * renamed one is read under its modern key, so it stays in the player's language; a dropped one has a text of this project. Table:
 * {@code tools/gen_vanilla_lang_keys.py}. Asked last, so a mod's own text for such a key wins.
 */
public final class VanillaLangKeys {
    private static final Map<String, String> KEYS = read();

    private VanillaLangKeys() {}

    /** The text of an old vanilla key, or null when {@code key} is none. */
    public static String text(String key, Predicate<String> has, UnaryOperator<String> get) {
        String to = key == null ? null : KEYS.get(key);
        if (to == null) return null;
        if (to.startsWith("=")) return to.substring(1);
        return has.test(to) ? get.apply(to) : null;
    }

    /** The modern key of an old vanilla key 1.21.1 renamed ({@code item.apple.name} -> {@code item.minecraft.apple}), or null. */
    public static String modern(String key) {
        String to = key == null ? null : KEYS.get(key);
        return to == null || to.startsWith("=") ? null : to;
    }

    public static String text(net.minecraft.locale.Language lang, String key) {
        String old = text(key, lang::has, k -> lang.getOrDefault(k, k));
        if (old != null) return old;
        String mob = org.kylebeep.legacyconnector.core.entity.MobNames.modernKey(key);
        return mob != null && lang.has(mob) ? lang.getOrDefault(mob, mob) : null;
    }

    /** The old vanilla language file ({@code key=text} lines, sorted) in the words of {@code lang}: for mods that read {@code /lang/en_US.lang} themselves. */
    public static String file(Predicate<String> has, UnaryOperator<String> get) {
        StringBuilder out = new StringBuilder();
        for (String key : new java.util.TreeSet<>(KEYS.keySet())) {
            String text = text(key, has, get);
            if (text != null) out.append(key).append('=').append(text.replace("\n", "\\n")).append('\n');
        }
        return out.toString();
    }

    /** The old vanilla keys with a text here or under a modern key. */
    public static java.util.Set<String> keys() {
        return java.util.Collections.unmodifiableSet(KEYS.keySet());
    }

    static int size() {
        return KEYS.size();
    }

    private static Map<String, String> read() {
        Map<String, String> out = new HashMap<>();
        try (InputStream in = VanillaLangKeys.class.getResourceAsStream("/legacyconnector/legacy/vanilla-lang-keys.tsv")) {
            if (in == null) return out;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null;) {
                int tab = line.indexOf('\t');
                if (tab > 0 && line.charAt(0) != '#') out.put(line.substring(0, tab), line.substring(tab + 1));
            }
        } catch (IOException e) {
            // keys stay untranslated, as without the table
        }
        return out;
    }
}
