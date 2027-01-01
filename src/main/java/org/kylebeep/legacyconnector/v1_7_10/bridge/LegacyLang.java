package org.kylebeep.legacyconnector.v1_7_10.bridge;

import net.minecraft.locale.Language;
import org.kylebeep.legacyconnector.core.pack.GeneratedTranslations;

/**
 * Legacy translation keys the modern language does not hold, resolved as 1.7.10 resolved them (asked by the client language on a
 * miss, see {@code ClientLanguageLegacyKeysMixin}): keys mods register from code at any time (LanguageRegistry, StringTranslate),
 * also after the generated resource pack was built; the en_US lang files of the legacy jars; and 1.7.10 vanilla keys
 * ({@code tile.stone.name}) through their modern counterparts. So a {@code Component.translatable} of a legacy key (item and block
 * names, Jade's tooltip) shows what 1.7.10 showed.
 */
public final class LegacyLang {
    private LegacyLang() {
    }

    /**
     * Modern description ids of legacy content whose text is under other keys: a 1.12 block whose own key no lang file has, named by its
     * item's key as 1.12's item stack named it (an ItemBlock that puts the mod's namespace into the key), an entity type named
     * by the key its legacy registration name gave in 1.12. Each maps to the legacy keys to try, in order.
     */
    private static final java.util.Map<String, java.util.function.Supplier<java.util.List<String>>> ALIASES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> IN_ALIAS = new ThreadLocal<>();

    /**
     * Whether {@code key} is the placeholder all blocks or items without a name share ({@code tile.null.name}). It is nobody's: a text given to it
     * for one block would name all the others.
     */
    public static boolean placeholder(String key) {
        return "tile.null.name".equals(key) || "item.null.name".equals(key);
    }

    /** Lets a missing {@code key} show the text of the first of {@code candidates} the language has (the first registration of a key wins). */
    public static void alias(String key, java.util.function.Supplier<java.util.List<String>> candidates) {
        if (key != null && candidates != null && !placeholder(key)) ALIASES.putIfAbsent(key, candidates);
    }

    /** Text shown for a key when neither the languages nor its aliases have any (a technical block the mod never named). */
    private static final java.util.Map<String, String> FALLBACK_TEXT = new java.util.concurrent.ConcurrentHashMap<>();

    /** Lets a {@code key} that nothing translates show {@code text} rather than the raw key. */
    public static void fallbackText(String key, String text) {
        if (key != null && text != null && !text.isEmpty() && !placeholder(key)) FALLBACK_TEXT.putIfAbsent(key, text);
    }

    /** Names put together when asked ("Hedge Spider Spawn Egg" from the mob's own name). */
    private static final java.util.Map<String, java.util.function.Supplier<String>> COMPUTED = new java.util.concurrent.ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> IN_COMPUTED = new ThreadLocal<>();

    /**
     * Lets a {@code key} no language has show what {@code text} answers. For content whose name its object works out (an item's
     * {@code getName}): lists that go by the description key alone (item viewers, inspectors) show the same name.
     */
    public static void computed(String key, java.util.function.Supplier<String> text) {
        if (key != null && text != null && !placeholder(key)) COMPUTED.putIfAbsent(key, text);
    }

    private static String computed(String key) {
        var text = COMPUTED.get(key);
        if (text == null || IN_COMPUTED.get() != null) return null;
        IN_COMPUTED.set(Boolean.TRUE);
        try {
            String s = text.get();
            return s == null || s.isEmpty() ? null : s;
        } catch (RuntimeException | LinkageError e) {
            return null;
        } finally {
            IN_COMPUTED.remove();
        }
    }

    /**
     * The name of a mod's biome under its modern key {@code biome.<namespace>.<path>}. Old versions had no translated biome names, but mods with a
     * map or a title of their own put them into their lang files under their own key ({@code lotr.biome.forodwaithMountains.name}); that text wins in
     * every language it exists in. Otherwise the name the biome gave itself, written as words when it is an identifier ({@code forodwaithMountains}).
     */
    public static void biomeName(String namespace, String path, String name) {
        if (name == null || name.isBlank()) return;
        String key = "biome." + namespace + "." + path;
        java.util.List<String> own = biomeKeys(namespace, name);
        for (String candidate : own) {
            if (GeneratedTranslations.get("en_US", candidate) != null) {
                alias(key, () -> own);
                return;
            }
        }
        GeneratedTranslations.put("en_us", key, biomeWords(name));
    }

    static java.util.List<String> biomeKeys(String namespace, String name) {
        return java.util.List.of(namespace + ".biome." + name + ".name", namespace + ".biome." + name, "biome." + namespace + "." + name + ".name",
                "biome." + namespace + "." + name, "biome." + name + ".name", "biome." + name);
    }

    /** A name with a space or a capital at its start was written to be read; anything else is an identifier. */
    static String biomeWords(String name) {
        if (name.indexOf(' ') >= 0 || !Character.isLowerCase(name.charAt(0))) return name;
        String words = readable(name);
        return words == null ? name : words;
    }

    /** "fakeAir", "tile.gaia_head" to "Fake Air", "Gaia Head": a readable name from an identifier. */
    public static String readable(String id) {
        if (id == null) return null;
        String s = id.substring(id.lastIndexOf('.') + 1);
        s = s.substring(s.indexOf(':') + 1).replaceAll("([a-z0-9])([A-Z])", "$1 $2").replace('_', ' ').trim();
        StringBuilder b = new StringBuilder(s.length());
        for (String w : s.split("\\s+")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return b.length() == 0 ? null : b.toString();
    }

    private static String aliased(Language lang, String key) {
        var candidates = ALIASES.get(key);
        if (candidates == null || IN_ALIAS.get() != null) return null;
        IN_ALIAS.set(Boolean.TRUE);
        try {
            java.util.List<String> keys = candidates.get();
            if (keys == null) return null;
            for (String candidate : keys) {
                if (candidate != null && !candidate.equals(key) && lang.has(candidate)) return lang.getOrDefault(candidate, candidate);
            }
            return null;
        } catch (RuntimeException | LinkageError e) {
            return null;
        } finally {
            IN_ALIAS.remove();
        }
    }

    /** From this many on, one text for several of a mod's entity types names what they have in common ("Magic") and not each of them. */
    private static final int SHARED = 3;

    /** An entity type that is no living one: the mod it belongs to and the name made from its id. */
    private record Thing(String owner, String readable) {}

    /** Those types by description id; only ever added to. */
    private static final java.util.Map<String, Thing> THINGS = new java.util.concurrent.ConcurrentHashMap<>();

    /** How many of a mod's types have a text, in one language; made again for another language, after new types and after new names from code. */
    private record Texts(java.lang.ref.WeakReference<Language> lang, int types, int fromCode, java.util.Map<Thing, Integer> counts) {}

    private static volatile Texts texts;

    /**
     * The name of a hosted entity type under its description id {@code key}, which lists show: the text of the first of {@code legacyKeys} the
     * language has, else {@code readable}, the name made from its id. Mods never saw such lists: some give all their projectiles and effects one text
     * that only had to fit a death message. Where {@link #SHARED} or more types of {@code owner} that are not living have the same text, {@code readable} is
     * shown for them. The legacy keys keep the mod's text, and so does each entity's own name, which is a translation of those.
     */
    public static void entityType(String key, String owner, boolean living, java.util.function.Supplier<java.util.List<String>> legacyKeys, String readable) {
        alias(key, legacyKeys);
        fallbackText(key, readable);
        if (!living && key != null && owner != null && readable != null && !readable.isBlank()) THINGS.putIfAbsent(key, new Thing(owner, readable));
    }

    /**
     * What {@code key} shows in place of {@code text}, which the language has for it: the name made from the id for an entity type that shares the mod's
     * text with others ({@link #entityType}), else {@code text}. A text that is not the mod's (a resource pack names the modern key) stays; the converted lang files
     * of the mods hold the mod's own text under that key too. O(1) but for the first question to a language.
     */
    public static String entityLabel(Language lang, String key, String text) {
        if (key == null || !key.startsWith("entity.")) return text;
        Thing thing = THINGS.get(key);
        if (thing == null || IN_ALIAS.get() != null) return text;
        String own = aliased(lang, key);
        if (own == null || text != null && !text.equals(own)) return text;
        return counts(lang).getOrDefault(new Thing(thing.owner(), own), 0) >= SHARED ? thing.readable() : text;
    }

    /** Types per owner and text (a {@link Thing} with the text in the place of the readable name). */
    private static java.util.Map<Thing, Integer> counts(Language lang) {
        int types = THINGS.size(), fromCode = GeneratedTranslations.size("en_US");
        Texts known = texts;
        if (known != null && known.lang().get() == lang && known.types() == types && known.fromCode() == fromCode) return known.counts();
        java.util.Map<Thing, Integer> counts = new java.util.HashMap<>();
        for (var e : THINGS.entrySet()) {
            String own = aliased(lang, e.getKey());
            if (own != null) counts.merge(new Thing(e.getValue().owner(), own), 1, Integer::sum);
        }
        texts = new Texts(new java.lang.ref.WeakReference<>(lang), types, fromCode, counts);
        return counts;
    }

    /** The text of {@code key}, or null when no legacy source has it. O(1): a few map lookups. */
    public static String lookup(Language lang, String key) {
        if (key == null) return null;
        String registered = GeneratedTranslations.get("en_US", key);
        String label = entityLabel(lang, key, registered);
        if (label != null) return label;
        String alias = aliased(lang, key);
        if (alias != null) return alias;
        String computed = computed(key);
        if (computed != null) return computed;
        String tag = OreDictBridge.tagTranslation(key);
        if (tag != null) return tag;
        // the accessory slot tags the Baubles bridge fills (curios:ring, ...): named as the accessory mod names the slot
        if (key.startsWith("tag.item.curios.") && key.indexOf('.', "tag.item.curios.".length()) < 0) {
            String slot = "curios.identifier." + key.substring("tag.item.curios.".length());
            if (lang.has(slot)) return lang.getOrDefault(slot, key);
        }
        if (key.startsWith("curios.identifier.")) {
            String slot = org.kylebeep.legacyconnector.compat.curios.BaubleSlotLayout.nameOf(key.substring("curios.identifier.".length()),
                    k -> lang.has(k) ? lang.getOrDefault(k, k) : null);
            if (slot != null) return slot;
        }
        String generic = VanillaNames.genericName(key);
        if (generic != null) return generic;
        String modern = legacyconnector.v1_7_10.net.minecraft.util.StatCollector.mcc$modernKey(key);
        if (modern != null && !modern.equals(key) && lang.has(modern)) return lang.getOrDefault(modern, key);
        String vanilla = org.kylebeep.legacyconnector.core.VanillaLangKeys.text(lang, key);
        if (vanilla != null) return vanilla;
        String forge = org.kylebeep.legacyconnector.core.ForgeLangKeys.text(key, lang::has, k -> lang.getOrDefault(k, k));
        if (forge != null) return forge;
        String code = org.kylebeep.legacyconnector.core.CodeNames.text(key);
        if (code != null) return code;
        // while an alias is tried only a real text counts: a candidate that leads back to the aliased key would answer with the name made from the id, and the next go unasked
        return IN_ALIAS.get() != null ? null : FALLBACK_TEXT.get(key);
    }
}
