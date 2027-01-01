package org.kylebeep.legacyconnector.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Readable names for legacy content whose own name is a number or unreadable (docs/wiki/Name-Mappings.md). One mechanism for every
 * kind: a legacy mod's dimension 100, its biome 40, its block {@code B12} each get a name under the mod's namespace.
 *
 * <p>Lookup order for one piece of content: the user's config entry ({@link Kind#configKey}, comma separated {@code modid:legacy:name}),
 * then the shipped list ({@code legacyconnector/names/<kind>.tsv}, columns modid, legacy id or name, readable name; mod-specific lists
 * under {@code legacyconnector/names/compat/}, named in its {@code index.txt}), then nothing: the caller derives the name from the
 * mod's own data as before. {@code default} in the config value stands for the shipped list, {@code none} turns names of that kind off.
 * A later entry for the same mod and legacy key replaces an earlier one. The names the layer used before stay aliases (each kind's
 * caller registers them), so existing worlds keep working.
 *
 * <p>Keyed by the legacy mod (its declared id or its NeoForge id, either matches), so two mods using the same number never collide.
 * Version neutral: 1.7.10, 1.12.2 and the versions running on their shims ask it.
 */
public final class NameMappings {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Names");

    /** A kind of named content; {@code numeric}: the legacy key is a number (a dimension id), else a number or a legacy name. */
    public enum Kind {
        DIMENSION("dimension", "dimensions.names", true),
        BIOME("biome", "biomes.names", false),
        /** Blocks and items share one list: a legacy block and its item block have one name. */
        BLOCK_ITEM("block-item", "blocks.names", false),
        /** Status effects of legacy potions ({@code <mod>:legacy_potion_<id>}). */
        EFFECT("effect", "effects.names", true),
        /** Enchantments of the versions before 1.13, by the id path the layer gave them before ({@link EnchantmentIds}). */
        ENCHANTMENT("enchantment", "enchantments.names", false);

        public final String file;
        public final String configKey;
        final boolean numeric;

        Kind(String file, String configKey, boolean numeric) {
            this.file = file;
            this.configKey = configKey;
            this.numeric = numeric;
        }
    }

    /** One mapping: the legacy mod (lower case), its legacy key (a number or a legacy name, lower case) and the readable name. */
    public record Entry(String mod, String legacy, String name) {}

    private static final Map<Kind, List<Entry>> SHIPPED = new EnumMap<>(Kind.class);
    private static final Map<Kind, Map<String, String>> ACTIVE = new EnumMap<>(Kind.class);

    private NameMappings() {}

    /**
     * The readable name (a resource path) of the content with one of the legacy keys (an id, a legacy name; either form) of the legacy
     * mod with the given ids (declared id, e.g. {@code MyMod}, and NeoForge id, e.g. {@code mymod}; either may be null), or null.
     */
    public static String name(Kind kind, String legacyModId, String modernModId, Object... legacyKeys) {
        String key = match(kind, legacyModId, modernModId, legacyKeys);
        return key == null ? null : active(kind).get(key);
    }

    /** Where the name of that content comes from: {@code config} (the user's entry), {@code list} (a shipped list) or {@code derived}. */
    public static String source(Kind kind, String legacyModId, String modernModId, Object... legacyKeys) {
        String key = match(kind, legacyModId, modernModId, legacyKeys);
        if (key == null) return "derived";
        int tab = key.indexOf('\t');
        return shipped(kind).contains(new Entry(key.substring(0, tab), key.substring(tab + 1), active(kind).get(key))) ? "list" : "config";
    }

    /** The active map key ({@code mod<TAB>legacy}) naming that content, or null. */
    private static String match(Kind kind, String legacyModId, String modernModId, Object... legacyKeys) {
        Map<String, String> active = active(kind);
        if (active.isEmpty()) return null;
        for (String mod : new String[] {lower(legacyModId), lower(modernModId)}) {
            if (mod == null) continue;
            for (Object key : legacyKeys) {
                if (key == null) continue;
                String k = mod + "\t" + lower(key.toString());
                if (active.containsKey(k)) return k;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ the resolved table (config/legacyconnector/names.txt)

    /** kind -> "mod<TAB>legacy" -> {id, source}: every piece of named content resolved so far (blocks and items only when renamed). */
    private static final Map<Kind, Map<String, String[]>> RESOLVED = new EnumMap<>(Kind.class);

    /** Records the id a piece of content resolved to, for {@link #writeResolved}. */
    public static void record(Kind kind, String mod, Object legacy, ResourceLocation id, String source) {
        if (mod == null || legacy == null || id == null) return;
        synchronized (RESOLVED) {
            RESOLVED.computeIfAbsent(kind, k -> new java.util.TreeMap<>(NameMappings::compareKeys))
                    .put(lower(mod) + "\t" + lower(legacy.toString()), new String[] {id.toString(), source});
        }
    }

    /** The resolved rows of a kind: mod, legacy key, id, source; sorted by mod, then key (numbers numerically). */
    public static List<String[]> resolved(Kind kind) {
        List<String[]> out = new ArrayList<>();
        synchronized (RESOLVED) {
            RESOLVED.getOrDefault(kind, Map.of()).forEach((k, v) -> {
                int tab = k.indexOf('\t');
                out.add(new String[] {k.substring(0, tab), k.substring(tab + 1), v[0], v[1]});
            });
        }
        return out;
    }

    /**
     * Writes every legacy dimension and biome and every renamed block or item resolved so far, with its mod, legacy id or key, the id it
     * resolved to and where the name came from, to a readable file (config/legacyconnector/names.txt): look names up there, not numbers.
     */
    public static void writeResolved(java.nio.file.Path file) {
        StringBuilder sb = new StringBuilder();
        sb.append("# Legacy Connector: the names legacy content resolved to on the last start (docs/wiki/Name-Mappings.md). Written on every\n")
                .append("# server start; edits here are overwritten. To rename, set dimensions.names / biomes.names / blocks.names / effects.names / enchantments.names in\n")
                .append("# config/legacyconnector.properties (modid:legacy:name). source: config (your entry), list (shipped), name (the content's own name: English name or name key),\n")
                .append("# derived (none: the id the layer always gave it).\n");
        for (Kind kind : Kind.values()) {
            List<String[]> rows = resolved(kind);
            sb.append("\n[").append(kind.file).append("] ").append(rows.size()).append(kind == Kind.BLOCK_ITEM ? " renamed\n" : "\n");
            int w0 = 3, w1 = 6, w2 = 2;
            for (String[] r : rows) {
                w0 = Math.max(w0, r[0].length());
                w1 = Math.max(w1, r[1].length());
                w2 = Math.max(w2, r[2].length());
            }
            String fmt = "%-" + w0 + "s  %-" + w1 + "s  %-" + w2 + "s  %s%n";
            sb.append(String.format(Locale.ROOT, fmt, "mod", "legacy", "id", "source"));
            for (String[] r : rows) sb.append(String.format(Locale.ROOT, fmt, (Object[]) r));
        }
        try {
            java.nio.file.Files.createDirectories(file.getParent());
            java.nio.file.Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.warn("Could not write {}", file, e);
        }
    }

    /**
     * A legacy name key as a resource path: formatting codes ({@code §o}) dropped, only the part after the last {@code prefix} or else
     * after the last dot (a key's own name, without the mod's or a category's qualifier), camel case split, lower case, other characters
     * as {@code _} ({@code potion.warpWard} -> {@code warp_ward}, {@code botania.potion.beer} -> {@code beer}, {@code Warp Ward} ->
     * {@code warp_ward}); null when nothing is left.
     */
    public static String readablePath(String raw, String prefix) {
        if (raw == null) return null;
        String s = raw.replaceAll("(?i)§[0-9a-fk-or]", "").strip();
        int at = prefix == null ? -1 : s.lastIndexOf(prefix);
        if (at >= 0) s = s.substring(at + prefix.length());
        if (s.lastIndexOf('.') >= 0 && !s.contains(" ")) s = s.substring(s.lastIndexOf('.') + 1);
        s = s.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
        s = s.replaceAll("[^a-z0-9/._-]+", "_").replaceAll("_+", "_").replaceAll("^[_./-]+|[_./-]+$", "");
        return s.isEmpty() || !ResourceLocation.isValidPath(s) ? null : s;
    }

    /**
     * A raw legacy name (a registered entity name, a class name) as words a player can read, for names no translation covers:
     * formatting codes and a dotted qualifier dropped, a lower-case prefix glued in front of a CamelCase name dropped
     * ({@code projectilechevsky_ProxyThorn} -> {@code Proxy Thorn}), a leading {@code Entity} dropped ({@code EntityFireBat} -> {@code Fire Bat}),
     * camel case and {@code _}/{@code -} split, each word capitalised ({@code fire_bat} -> {@code Fire Bat}, {@code TNTPrimed} -> {@code TNT Primed}).
     * The raw name when nothing readable is left.
     */
    public static String readableName(String raw) {
        if (raw == null) return null;
        String s = raw.replaceAll("(?i)\u00a7[0-9a-fk-or]", "").strip();
        if (!s.contains(" ")) {
            int cut = Math.max(s.lastIndexOf('.'), s.lastIndexOf(':'));
            if (cut >= 0 && cut < s.length() - 1) s = s.substring(cut + 1);
        }
        java.util.List<String> tokens = new java.util.ArrayList<>();
        for (String t : s.split("[_\\s-]+")) if (!t.isEmpty()) tokens.add(t);
        if (tokens.isEmpty()) return raw;
        boolean camel = tokens.stream().anyMatch(t -> !t.equals(t.toLowerCase(Locale.ROOT)));
        if (camel) while (tokens.size() > 1 && tokens.get(0).equals(tokens.get(0).toLowerCase(Locale.ROOT))) tokens.remove(0);
        java.util.List<String> words = new java.util.ArrayList<>();
        for (String t : tokens) {
            String split = t.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replaceAll("([A-Z]+)([A-Z][a-z])", "$1 $2");
            for (String w : split.split(" ")) if (!w.isEmpty()) words.add(w);
        }
        if (words.size() > 1 && words.get(0).equals("Entity")) words.remove(0);
        StringBuilder out = new StringBuilder();
        for (String w : words) {
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(w.charAt(0))).append(w, 1, w.length());
        }
        return out.length() == 0 ? raw : out.toString();
    }

    private static int compareKeys(String a, String b) {
        int ta = a.indexOf('\t'), tb = b.indexOf('\t');
        int c = a.substring(0, ta).compareTo(b.substring(0, tb));
        if (c != 0) return c;
        String ka = a.substring(ta + 1), kb = b.substring(tb + 1);
        Integer na = number(ka), nb = number(kb);
        if (na != null && nb != null) return Integer.compare(na, nb);
        if (na != null || nb != null) return na != null ? -1 : 1;
        return ka.compareTo(kb);
    }

    private static Integer number(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static final Map<Kind, Map<ResourceLocation, ResourceLocation>> ALIASES = new EnumMap<>(Kind.class);

    /**
     * The id of a piece of content whose derived id (the name the layer gave it before, from the mod's own data) is {@code derived}:
     * the mapped name in the same namespace when a list names it, else {@code derived}. A renamed id keeps {@code derived} as an alias
     * ({@link #aliases}), so saved worlds and recipes still resolve.
     */
    public static ResourceLocation mapped(Kind kind, ResourceLocation derived, String legacyModId, Object... legacyKeys) {
        String name = name(kind, legacyModId, derived.getNamespace(), legacyKeys);
        Object first = null;
        for (Object k : legacyKeys) if (first == null) first = k;
        if (name == null || name.equals(derived.getPath())) {
            if (kind != Kind.BLOCK_ITEM) record(kind, derived.getNamespace(), first, derived, name == null ? "derived" : source(kind, legacyModId, derived.getNamespace(), legacyKeys));
            return derived;
        }
        ResourceLocation now = ResourceLocation.fromNamespaceAndPath(derived.getNamespace(), name);
        synchronized (ALIASES) {
            ALIASES.computeIfAbsent(kind, k -> new LinkedHashMap<>()).putIfAbsent(derived, now);
        }
        record(kind, derived.getNamespace(), first, now, source(kind, legacyModId, derived.getNamespace(), legacyKeys));
        return now;
    }

    /** Earlier builds gave the content {@code now} names the id {@code former} (they took another mod for its owner): it stays an alias. */
    public static void formerly(Kind kind, ResourceLocation former, ResourceLocation now) {
        if (former.equals(now)) return;
        synchronized (ALIASES) {
            ALIASES.computeIfAbsent(kind, k -> new LinkedHashMap<>()).putIfAbsent(former, now);
        }
    }

    // ------------------------------------------------------------------ own names (docs/wiki/Name-Mappings.md, "Own names")

    /** A number with at most a short prefix: b12, i40, x2, xx102_0, block7, item42, tile.12. */
    private static final java.util.regex.Pattern NUMBERED = java.util.regex.Pattern.compile("((tile|item|block)[._])?[a-z]{0,5}[._-]?\\d+([._-]\\d+)*");

    /**
     * True for an id path nobody can read: a number with at most a short prefix ({@code b12}, {@code xx102_0}, {@code item42}), also after
     * the mod's own name ({@code rivalrebelsblock7}, given one of {@code modIds}).
     */
    public static boolean numbered(String path, String... modIds) {
        if (path == null) return false;
        String p = path.toLowerCase(Locale.ROOT);
        for (String m : modIds) {
            String mod = lower(m);
            if (mod != null && !mod.isEmpty() && p.length() > mod.length() && p.startsWith(mod)) {
                p = p.substring(mod.length()).replaceFirst("^[._-]", "");
                break;
            }
        }
        return NUMBERED.matcher(p).matches();
    }

    /**
     * A display name or a name key as an id path ({@code Tsar Bomba} and {@code tile.rr.tsarBomba} -> {@code tsar_bomba}): formatting codes and
     * apostrophes dropped, words joined by {@code _}, at most 64 characters; null when nothing readable is left or it is a number itself.
     */
    public static String ownPath(String raw) {
        if (raw == null) return null;
        String p = readablePath(raw.replace("'", "").replace("\u2019", ""), null);
        if (p == null) return null;
        p = p.replaceAll("[./-]+", "_").replaceAll("_+", "_").replaceAll("^_+|_+$", "");
        if (p.length() > 64) p = p.substring(0, 64).replaceAll("_+$", "");
        if (p.isEmpty() || p.equals("null") || numbered(p)) return null;
        // a name a mod built from a failure ("Invalid item: java.lang.ArrayIndexOutOfBoundsException: Index 4") is no name
        if (p.contains("exception") || p.contains("java_lang") || p.startsWith("invalid_item")) return null;
        return p;
    }

    /**
     * A name key that carries the lang file's own ending ({@code tile.mod.cache.basic.name}) as the two parts that tell the content apart
     * ({@code cache_basic}); every other key unchanged. The last part of such a key is {@code name} for all of a mod's content.
     */
    public static String keyWithoutName(String key) {
        if (key == null || !key.endsWith(".name")) return key;
        String s = key.substring(0, key.length() - ".name".length()).replaceFirst("^(item|tile)\\.", "");
        int last = s.lastIndexOf('.');
        return last < 0 ? s : s.substring(s.lastIndexOf('.', last - 1) + 1).replace('.', '_');
    }

    /**
     * The own name of content with the given name key ({@code tile.x}, {@code item.x}): its English name (the jar's en_US lang file, or a name registered in
     * code before the content), else the key itself; {@link #ownPath} makes the path.
     */
    public static String nameOfKey(String key) {
        if (key == null) return null;
        String path = englishPath(key);
        return path != null ? path : keyWithoutName(key);
    }

    /** The English name a name key has in the lang files (or was given in code so far) as an id path, or null. */
    public static String englishPath(String key) {
        if (key == null) return null;
        String english = org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.get("en_US", key + ".name");
        // a mod whose items answer with the whole key (tile.thing.basic.name) and translate it themselves
        if (english == null && key.endsWith(".name")) english = org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.get("en_US", key);
        return ownPath(english);
    }

    /** What earlier builds made of a name key that ends in {@code .name}: {@code name}, numbered when several had it. Null for any other key. */
    public static String formerNameOfKey(String key) {
        if (key == null || !key.endsWith(".name")) return null;
        return ownPath(org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.get("en_US", key + ".name")) == null ? "name" : null;
    }

    /** Former ids handed out by {@link #noteFormer}, in the order of registration, as they were then. */
    private static final java.util.Set<ResourceLocation> FORMER_IDS = new java.util.HashSet<>();

    /** The id an earlier build gave content it called {@code former} becomes a former id of {@code now} ({@link #aliasRenamedSubtypes}). */
    private static void noteFormer(Kind kind, String former, ResourceLocation now, java.util.function.Predicate<ResourceLocation> taken) {
        if (former == null || ONLY_NAME.matcher(now.getPath()).matches()) return;
        ResourceLocation was = ResourceLocation.fromNamespaceAndPath(now.getNamespace(), former);
        for (int n = 2; FORMER_IDS.contains(was) || OWN_IDS.contains(was) || LearnedNames.used(was.getNamespace(), was.getPath()) || taken != null && taken.test(was); n++) {
            was = ResourceLocation.fromNamespaceAndPath(now.getNamespace(), former + "_" + n);
        }
        FORMER_IDS.add(was);
        noteRenamed(kind, was, now);
    }

    /** What earlier builds called content whose key ends in {@code .name}: {@code name}, {@code name_2}... ({@link #keyWithoutName}). */
    private static final java.util.regex.Pattern ONLY_NAME = java.util.regex.Pattern.compile("name(_\\d+)?");

    private static final Map<Kind, Boolean> OWN_ON = new EnumMap<>(Kind.class);
    /** Ids given from the content's own name, and the derived ids they replaced. */
    private static final java.util.Set<ResourceLocation> OWN_IDS = new java.util.HashSet<>();
    private static final java.util.Set<ResourceLocation> OWN_BASES = new java.util.HashSet<>();
    /** kind|base|sub -> id: a subtype's id, asked for in several places, is the same every time. */
    private static final Map<String, ResourceLocation> SUBTYPES = new HashMap<>();

    /** Own names are on for blocks, items and enchantments unless the kind's config value turns names off ({@code none}). */
    static boolean ownNamesOn(Kind kind) {
        if (kind != Kind.BLOCK_ITEM && kind != Kind.ENCHANTMENT) return false;
        synchronized (ACTIVE) {
            return OWN_ON.computeIfAbsent(kind, k -> !namesOff(LegacyConfig.names(k.configKey)));
        }
    }

    private static boolean namesOff(String value) {
        if (value == null) return false;
        for (String p : value.split(",")) if (p.trim().equalsIgnoreCase("none")) return true;
        return false;
    }

    /**
     * The own name as an id path, or null when there is none or it is no better than {@code derivedPath}: the same path, or a number after the
     * mod's name (Rival Rebels names items by key only, {@code rivalrebelsitem25}, which would hand one item another's number).
     */
    private static String own(java.util.function.Supplier<String> ownName, String derivedPath, String... modIds) {
        if (ownName == null) return null;
        try {
            String p = ownPath(ownName.get());
            if (p == null || p.equals(derivedPath) || numbered(p, modIds)) return null;
            return p;
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("No own name: {}", e.toString());
            return null;
        }
    }

    /** {@code ns:path}, or with {@code _2}, {@code _3}... when taken (registration order decides, the same on client and server). */
    private static ResourceLocation unique(String namespace, String path, java.util.function.Predicate<ResourceLocation> taken) {
        ResourceLocation c = ResourceLocation.fromNamespaceAndPath(namespace, path);
        for (int n = 2; OWN_IDS.contains(c) || taken != null && taken.test(c); n++) c = ResourceLocation.fromNamespaceAndPath(namespace, path + "_" + n);
        return c;
    }

    /**
     * {@link #mapped}, and when neither the config nor a list names the content and its derived id is a number ({@link #numbered}): the
     * content's own name ({@code ownName}: its English name or its name key, see {@link #ownPath}; source {@code name}). Every mod with numbered
     * ids gets readable ones without a list (Rival Rebels' {@code rivalrebelsblock7} -> {@code tsar_bomba}). {@code taken}: ids already in use.
     * Content whose natural id an earlier own name took gets a suffix (logged; rare, a mod naming one block after another's English name).
     */
    public static ResourceLocation mappedOrOwnName(Kind kind, ResourceLocation derived, String legacyModId, java.util.function.Supplier<String> ownName,
            java.util.function.Predicate<ResourceLocation> taken, Object... legacyKeys) {
        return mappedOrOwnName(kind, derived, legacyModId, ownName, () -> null, taken, legacyKeys);
    }

    /** With the name an earlier build gave the content where that was another one ({@link #formerNameOfKey}): its id then stays an alias. */
    public static ResourceLocation mappedOrOwnName(Kind kind, ResourceLocation derived, String legacyModId, java.util.function.Supplier<String> ownName,
            java.util.function.Supplier<String> formerName, java.util.function.Predicate<ResourceLocation> taken, Object... legacyKeys) {
        synchronized (ALIASES) {
            if (name(kind, legacyModId, derived.getNamespace(), legacyKeys) == null && ownNamesOn(kind)
                    && numbered(derived.getPath(), derived.getNamespace(), legacyModId)) {
                String own = own(ownName, derived.getPath(), derived.getNamespace(), legacyModId);
                if (own != null) {
                    ResourceLocation now = unique(derived.getNamespace(), own, taken);
                    OWN_IDS.add(now);
                    OWN_BASES.add(derived);
                    noteFormer(kind, formerName.get(), now, taken);
                    ALIASES.computeIfAbsent(kind, k -> new LinkedHashMap<>()).putIfAbsent(derived, now);
                    Object first = null;
                    for (Object k : legacyKeys) if (first == null) first = k;
                    record(kind, derived.getNamespace(), first, now, "name");
                    return now;
                }
            }
            ResourceLocation id = mapped(kind, derived, legacyModId, legacyKeys);
            if (kind == Kind.BLOCK_ITEM && id.equals(derived) && !org.kylebeep.legacyconnector.core.flags.Flags.KEEP_ID_PREFIXES.on()) {
                ResourceLocation unprefixed = unprefixed(derived);
                if (unprefixed != null) {
                    if (!OWN_IDS.contains(unprefixed) && (taken == null || !taken.test(unprefixed))) {
                        OWN_IDS.add(unprefixed);
                        ALIASES.computeIfAbsent(kind, k -> new LinkedHashMap<>()).putIfAbsent(derived, unprefixed);
                        Object first = null;
                        for (Object k : legacyKeys) if (first == null) first = k;
                        record(kind, derived.getNamespace(), first, unprefixed, "prefix");
                        return unprefixed;
                    }
                    if (PREFIX_KEPT.add(derived)) LOG.info("{} keeps its prefix: {} is already the id of other content", derived, unprefixed);
                }
            }
            if (!OWN_IDS.contains(id)) return id;
            ResourceLocation moved = unique(id.getNamespace(), id.getPath(), taken);
            LOG.warn("{} is the own name of other content of {}; {} becomes {}", id, legacyModId, derived, moved);
            return moved;
        }
    }

    /** Derived ids whose unprefixed form was taken (logged once each). */
    private static final java.util.Set<ResourceLocation> PREFIX_KEPT = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * {@code ns:foo} for a derived id {@code ns:item.foo} or {@code ns:tile.foo}, else null. Legacy mods often registered their content under
     * its translation key ({@code GameRegistry.registerItem(item, item.getUnlocalizedName())}), and 1.7.10 showed that name nowhere; as a
     * modern id the prefix only clutters /give, F3+H and JEI. The legacy name (findItem, findUniqueIdentifierFor, the ore dictionary) keeps
     * it; the prefixed id stays an alias, so saved worlds keep their content.
     */
    public static ResourceLocation unprefixed(ResourceLocation derived) {
        String path = derived.getPath();
        for (String prefix : new String[] {"item.", "tile."}) {
            if (path.startsWith(prefix) && path.length() > prefix.length() && path.charAt(prefix.length()) != '.') {
                return ResourceLocation.fromNamespaceAndPath(derived.getNamespace(), path.substring(prefix.length()));
            }
        }
        return null;
    }

    /** The id the layer derived for a renamed id (its alias), or the id itself. */
    public static ResourceLocation derived(Kind kind, ResourceLocation id) {
        synchronized (ALIASES) {
            for (var e : ALIASES.getOrDefault(kind, Map.of()).entrySet()) if (e.getValue().equals(id)) return e.getKey();
        }
        return id;
    }

    /**
     * The id of subtype {@code sub} of content whose (possibly mapped) id is {@code base} ({@code <base>_<sub>}: an item's damage
     * variant, a flattened block subtype): the list's name for the derived subtype path ({@code b3_1}) when it has one, else the
     * base's name with the suffix. Sub 0 is the base itself. A renamed subtype keeps its derived id as an alias.
     */
    public static ResourceLocation subtype(Kind kind, ResourceLocation base, int sub, String legacyModId) {
        return subtype(kind, base, sub, legacyModId, null, null);
    }

    /**
     * {@link #subtype(Kind, ResourceLocation, int, String)}; a subtype of content whose derived id is a number and that no list names takes
     * its own name ({@code ownName}, e.g. the English name of that damage value) when it has one different from its base's. The first answer
     * for a subtype stands (the item's variants and the flattened block subtypes ask for the same id).
     */
    public static ResourceLocation subtype(Kind kind, ResourceLocation base, int sub, String legacyModId, java.util.function.Supplier<String> ownName,
            java.util.function.Predicate<ResourceLocation> taken) {
        return subtype(kind, base, sub, legacyModId, ownName, null, taken);
    }

    /**
     * {@link #subtype(Kind, ResourceLocation, int, String, java.util.function.Supplier, java.util.function.Predicate)} for every subtype, not
     * only numbered content: a subtype is named after itself ({@code ownName}, its English name; else {@code unlocalized}, its name key; else
     * its base's id with its English name), so no id is {@code <base>_<number>} while a name tells the subtypes apart. The numbered id stays
     * an alias. Only a subtype without any name of its own (or a mapping list, or names turned off) keeps the number.
     */
    public static ResourceLocation subtype(Kind kind, ResourceLocation base, int sub, String legacyModId, java.util.function.Supplier<String> ownName,
            java.util.function.Supplier<String> unlocalized, java.util.function.Predicate<ResourceLocation> taken) {
        if (sub == 0) return base;
        synchronized (ALIASES) {
            String memo = kind + "|" + base + "|" + sub;
            ResourceLocation known = SUBTYPES.get(memo);
            if (known != null) return known;
            ResourceLocation from = derived(kind, base);
            ResourceLocation derivedSub = ResourceLocation.fromNamespaceAndPath(from.getNamespace(), from.getPath() + "_" + sub);
            String name = name(kind, legacyModId, base.getNamespace(), derivedSub.getPath());
            ResourceLocation now = null;
            String source = null;
            if (name != null) {
                now = ResourceLocation.fromNamespaceAndPath(base.getNamespace(), name);
                source = source(kind, legacyModId, base.getNamespace(), derivedSub.getPath());
            } else if (ownNamesOn(kind) && cached(base, derivedSub, taken) != null) {
                // the name this subtype had on an earlier start (its own, or learned once its mod could name it): ids stay the same
                // across starts even when the mod cannot name it this time
                now = cached(base, derivedSub, taken);
                // the mod names it now, differently (an earlier build named it from a stand-in's key): the name it gives wins, as on a fresh
                // install, and the cached one stays a former name (aliased below). Not a name that is another subtype's in this folder (every
                // tool part of a material names itself after the material only): stacks saved under it would become this subtype
                String own = own(ownName, derivedSub.getPath(), base.getNamespace(), from.getNamespace(), legacyModId);
                if ((own == null || own.equals(base.getPath())) && unlocalized != null && ONLY_NAME.matcher(now.getPath()).matches()) {
                    own = own(unlocalized, derivedSub.getPath(), base.getNamespace(), from.getNamespace(), legacyModId);
                }
                if (own != null && !own.equals(now.getPath()) && !own.equals(base.getPath())) {
                    ResourceLocation renamed = ResourceLocation.fromNamespaceAndPath(base.getNamespace(), own);
                    if (!OWN_IDS.contains(renamed) && !LearnedNames.used(renamed.getNamespace(), own) && (taken == null || !taken.test(renamed))) {
                        LOG.info("Subtype {} of {} was {}; its own name now makes it {} (the old id stays an alias)", sub, base, now, renamed);
                        LearnedNames.rename(base.getNamespace(), derivedSub.getPath(), own);
                        now = renamed;
                    }
                }
                OWN_IDS.add(now);
                source = "cached";
            } else if (ownName != null && ownNamesOn(kind)) {
                String own = own(ownName, derivedSub.getPath(), base.getNamespace(), from.getNamespace(), legacyModId);
                String key = unlocalized == null ? null : own(() -> {
                    String u = unlocalized.get();
                    return u == null ? null : u.replaceFirst("^(item|tile)\\.", "");
                }, derivedSub.getPath(), base.getNamespace(), from.getNamespace(), legacyModId);
                // a name learned for another subtype is that one's, also when it is registered later or its mod is away
                java.util.function.Predicate<ResourceLocation> inUse = id -> taken != null && taken.test(id) || LearnedNames.used(id.getNamespace(), id.getPath());
                java.util.List<String> candidates = new java.util.ArrayList<>();
                if (own != null) candidates.add(own);
                if (key != null) candidates.add(key);
                if (own != null && !own.startsWith(base.getPath())) candidates.add(base.getPath() + "_" + own);
                for (String c : candidates) {
                    if (c.equals(base.getPath())) continue;
                    ResourceLocation id = ResourceLocation.fromNamespaceAndPath(base.getNamespace(), c);
                    if (OWN_IDS.contains(id) || inUse.test(id)) continue;
                    now = id;
                    break;
                }
                if (now == null && !candidates.isEmpty() && !candidates.get(0).equals(base.getPath())) {
                    now = unique(base.getNamespace(), candidates.get(0), inUse);
                }
                if (now != null) {
                    OWN_IDS.add(now);
                    source = "name";
                    // kept, so the subtype keeps this id even on a start where its mod cannot name it (LearnedNames)
                    if (!LearnedNames.learn(base.getNamespace(), derivedSub.getPath(), now.getPath())) {
                        LearnedNames.settled(base.getNamespace(), derivedSub.getPath(), now.getPath());
                    }
                }
            }
            boolean collided = false;
            if (now == null) {
                now = ResourceLocation.fromNamespaceAndPath(base.getNamespace(), base.getPath() + "_" + sub);
                source = OWN_BASES.contains(from) ? "name" : source(kind, legacyModId, base.getNamespace(), from.getPath()); // follows its base
                if (taken != null && taken.test(now)) {
                    // other content already has this id (a mod's block "leaves_3" beside subtype 3 of its block "leaves"): registering the
                    // subtype there dropped that content's own item as a duplicate and handed its stacks to the subtype. The subtype moves
                    // aside, and no alias is recorded (the numbered id belongs to the other content).
                    ResourceLocation moved = unique(base.getNamespace(), now.getPath(), taken);
                    LOG.warn("{} is the id of other content; subtype {} of {} becomes {}", now, sub, base, moved);
                    now = moved;
                    OWN_IDS.add(now);
                    collided = true;
                }
            }
            if (!now.equals(derivedSub) && !collided) {
                ALIASES.computeIfAbsent(kind, k -> new LinkedHashMap<>()).putIfAbsent(derivedSub, now);
                record(kind, base.getNamespace(), derivedSub.getPath(), now, source);
            }
            for (String former : LearnedNames.formers(base.getNamespace(), derivedSub.getPath())) noteRenamed(kind, ResourceLocation.fromNamespaceAndPath(base.getNamespace(), former), now);
            SUBTYPES.put(memo, now);
            return now;
        }
    }

    /**
     * Subtype {@code sub} has the id {@code base} itself this time: its content lists no subtype 0, and it is the first. Where another one was first (an
     * earlier build took them in the mod's own order), it had a name or its number: its learned, former and listed names become former ids of
     * {@code base} ({@link #aliasRenamedSubtypes}). Answers its numbered ids, for the caller to alias as it does those of the other subtypes.
     */
    public static java.util.Set<ResourceLocation> plainSubtype(Kind kind, ResourceLocation base, int sub, String legacyModId) {
        synchronized (ALIASES) {
            String namespace = base.getNamespace();
            ResourceLocation from = derived(kind, base);
            String derivedPath = from.getPath() + "_" + sub;
            java.util.List<String> had = new java.util.ArrayList<>(LearnedNames.formers(namespace, derivedPath));
            had.add(LearnedNames.get(namespace, derivedPath));
            had.add(name(kind, legacyModId, namespace, derivedPath));
            for (String path : had) if (path != null) noteRenamed(kind, ResourceLocation.fromNamespaceAndPath(namespace, path), base);
            java.util.Set<ResourceLocation> numbered = new java.util.LinkedHashSet<>();
            numbered.add(ResourceLocation.fromNamespaceAndPath(namespace, base.getPath() + "_" + sub));
            numbered.add(ResourceLocation.fromNamespaceAndPath(from.getNamespace(), derivedPath));
            return numbered;
        }
    }

    /** Former subtype id -> its id now, per kind; a former id two subtypes claim is in {@link #AMBIGUOUS} instead. */
    private static final Map<Kind, Map<ResourceLocation, ResourceLocation>> RENAMED = new EnumMap<>(Kind.class);
    private static final Map<Kind, java.util.Set<ResourceLocation>> AMBIGUOUS = new EnumMap<>(Kind.class);

    private static void noteRenamed(Kind kind, ResourceLocation former, ResourceLocation now) {
        if (former.equals(now)) return;
        var amb = AMBIGUOUS.computeIfAbsent(kind, k -> new java.util.HashSet<>());
        if (amb.contains(former)) return;
        var m = RENAMED.computeIfAbsent(kind, k -> new LinkedHashMap<>());
        ResourceLocation prev = m.putIfAbsent(former, now);
        if (prev != null && !prev.equals(now)) {
            m.remove(former);
            amb.add(former);
        }
    }

    /**
     * Former id -> id now of the subtypes renamed since an earlier start ({@link LearnedNames#formers}): the caller aliases each one whose
     * id no other content holds, so stacks saved under the former id load as the renamed subtype.
     */
    public static Map<ResourceLocation, ResourceLocation> renamedSubtypes(Kind kind) {
        synchronized (ALIASES) {
            return Map.copyOf(RENAMED.getOrDefault(kind, Map.of()));
        }
    }

    /**
     * Each former id of a renamed subtype ({@link #renamedSubtypes}) becomes an alias of its id now in the item and block registries, so
     * stacks and blocks saved under it load. A former id that other content holds now, or that two renamed subtypes both had, cannot be
     * aliased: those are logged as lost. Safe to call more than once (1.12.2 after its subtypes are complete, every version at server start).
     */
    public static void aliasRenamedSubtypes() {
        Kind kind = Kind.BLOCK_ITEM;
        int aliased = 0;
        for (var e : renamedSubtypes(kind).entrySet()) {
            ResourceLocation former = e.getKey(), now = e.getValue();
            var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
            var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
            if (items.containsKey(former) || blocks.containsKey(former)) {
                if (LOST_RENAMES.add(former)) LOG.warn("Renamed subtype {}: its former id {} is other content's now; stacks saved under it are that content", now, former);
                continue;
            }
            try {
                if (items.containsKey(now)) items.addAlias(former, now);
                if (blocks.containsKey(now)) blocks.addAlias(former, now);
                TwinNames.aliasFormer(items, former);
                TwinNames.aliasFormer(blocks, former);
                aliased++;
            } catch (IllegalArgumentException ex) {
                if (LOST_RENAMES.add(former)) LOG.warn("Could not alias the former id {} of {}: {}", former, now, ex.getMessage());
            }
        }
        for (ResourceLocation former : ambiguousRenames(kind)) {
            if (LOST_RENAMES.add(former)) LOG.warn("Lost: the former subtype id {} was had by two renamed subtypes, so stacks saved under it do not load", former);
        }
        if (aliased > 0 && ALIASED_LOGGED.compareAndSet(false, true)) LOG.info("{} renamed subtype id(s) kept as aliases", aliased);
    }

    private static final java.util.Set<ResourceLocation> LOST_RENAMES = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.concurrent.atomic.AtomicBoolean ALIASED_LOGGED = new java.util.concurrent.atomic.AtomicBoolean();

    /** Former ids two renamed subtypes both had: no alias can say which one a saved stack was (a loss, logged by the caller). */
    public static java.util.Set<ResourceLocation> ambiguousRenames(Kind kind) {
        synchronized (ALIASES) {
            return java.util.Set.copyOf(AMBIGUOUS.getOrDefault(kind, java.util.Set.of()));
        }
    }

    /** The cached name of a numbered subtype (core/LearnedNames) as an id still free, or null. */
    private static ResourceLocation cached(ResourceLocation base, ResourceLocation derivedSub, java.util.function.Predicate<ResourceLocation> taken) {
        String c = LearnedNames.get(base.getNamespace(), derivedSub.getPath());
        if (c == null || c.equals(base.getPath())) return null;
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(base.getNamespace(), c);
        return OWN_IDS.contains(id) || taken != null && taken.test(id) ? null : id;
    }

    /** Keeps an id from every other content of this start ({@link #reserved}). */
    public static void reserve(ResourceLocation id) {
        synchronized (ALIASES) {
            OWN_IDS.add(id);
        }
    }

    /**
     * Whether an id is spoken for although no entry may be registered under it: an id the layer gave out or renamed away from (saved worlds
     * hold it), or a subtype's learned name.
     */
    public static boolean reserved(ResourceLocation id) {
        synchronized (ALIASES) {
            if (OWN_IDS.contains(id) || FORMER_IDS.contains(id)) return true;
            for (var m : ALIASES.values()) if (m.containsKey(id) || m.containsValue(id)) return true;
            for (var m : RENAMED.values()) if (m.containsKey(id)) return true;
            for (var s : AMBIGUOUS.values()) if (s.contains(id)) return true;
        }
        return LearnedNames.used(id.getNamespace(), id.getPath());
    }

    /** Old id -> mapped id of the content of a kind renamed so far. */
    public static Map<ResourceLocation, ResourceLocation> aliases(Kind kind) {
        synchronized (ALIASES) {
            return Map.copyOf(ALIASES.getOrDefault(kind, Map.of()));
        }
    }

    /**
     * Adds the aliases of a kind to a registry (old id -> mapped id), skipping an old id the registry holds itself. Static registries take
     * them at registration; data pack registries (biomes) each time the server has loaded them, before any level reads a chunk.
     */
    public static void addAliases(Kind kind, net.minecraft.core.Registry<?> registry) {
        aliases(kind).forEach((old, now) -> {
            if (registry.containsKey(old)) return;
            try {
                registry.addAlias(old, now);
            } catch (IllegalArgumentException e) {
                LOG.debug("{} alias {} -> {} not added: {}", kind.file, old, now, e.getMessage());
            }
        });
    }

    /** The entries in force for a kind (config value expanded), parsed once. */
    public static List<Entry> entries(Kind kind) {
        List<Entry> out = new ArrayList<>();
        active(kind).forEach((k, name) -> {
            int tab = k.indexOf('\t');
            out.add(new Entry(k.substring(0, tab), k.substring(tab + 1), name));
        });
        return out;
    }

    private static Map<String, String> active(Kind kind) {
        synchronized (ACTIVE) {
            Map<String, String> m = ACTIVE.get(kind);
            if (m == null) {
                m = new HashMap<>();
                for (Entry e : parse(kind, LegacyConfig.names(kind.configKey))) m.put(e.mod + "\t" + e.legacy, e.name);
                ACTIVE.put(kind, m);
            }
            return m;
        }
    }

    /** The shipped list of a kind ({@code default}). */
    public static List<Entry> shipped(Kind kind) {
        synchronized (SHIPPED) {
            return SHIPPED.computeIfAbsent(kind, NameMappings::readShipped);
        }
    }

    /** Parses a config value of a kind: entries, {@code default}, {@code none}. For tests and {@link #active}. */
    public static List<Entry> parse(Kind kind, String value) {
        Map<String, Entry> out = new LinkedHashMap<>(); // mod + key -> entry; a later entry replaces an earlier one
        List<Entry> parts = new ArrayList<>();
        for (String p : value.split(",")) {
            String t = p.trim();
            if (t.isEmpty()) continue;
            if (t.equalsIgnoreCase("none")) return List.of();
            if (t.equalsIgnoreCase("default")) {
                parts.addAll(shipped(kind));
                continue;
            }
            // modid:legacy:name; a numeric legacy id may be negative
            int first = t.indexOf(':'), last = t.lastIndexOf(':');
            if (first <= 0 || last <= first + 1 || last == t.length() - 1) {
                LOG.warn("{}: '{}' is not modid:legacyId:name; ignored", kind.configKey, t);
                continue;
            }
            Entry e = entry(kind, t.substring(0, first), t.substring(first + 1, last), t.substring(last + 1), kind.configKey);
            if (e != null) parts.add(e);
        }
        for (Entry e : parts) out.put(e.mod + "\t" + e.legacy, e);
        return List.copyOf(out.values());
    }

    /** A checked entry, or null (logged) when the key or the name is not valid for the kind. */
    static Entry entry(Kind kind, String mod, String legacy, String name, String source) {
        String m = mod.trim().toLowerCase(Locale.ROOT), l = legacy.trim().toLowerCase(Locale.ROOT), n = name.trim().toLowerCase(Locale.ROOT);
        if (m.isEmpty() || l.isEmpty()) {
            LOG.warn("{}: '{}:{}:{}' has no mod or legacy key; ignored", source, mod, legacy, name);
            return null;
        }
        if (kind.numeric) {
            try {
                l = Integer.toString(Integer.parseInt(l));
            } catch (NumberFormatException ex) {
                LOG.warn("{}: '{}:{}:{}' has no numeric id; ignored", source, mod, legacy, name);
                return null;
            }
        }
        if (!ResourceLocation.isValidPath(n) || n.isEmpty() || (kind == Kind.DIMENSION && n.startsWith("dim_"))) {
            LOG.warn("{}: '{}' is not a valid name (lower case letters, digits, _ - . /{}); ignored", source, n,
                    kind == Kind.DIMENSION ? ", not dim_..." : "");
            return null;
        }
        return new Entry(m, l, n);
    }

    private static List<Entry> readShipped(Kind kind) {
        List<Entry> out = new ArrayList<>();
        read("/legacyconnector/names/" + kind.file + ".tsv", kind, out);
        // mod-specific lists (a compat path, labelled per mod and easy to remove): legacyconnector/names/compat/index.txt names them
        String index = text("/legacyconnector/names/compat/index.txt");
        if (index != null) {
            for (String line : index.split("\\R")) {
                String f = line.strip();
                if (!f.isEmpty() && !f.startsWith("#") && f.endsWith("-" + kind.file + ".tsv")) read("/legacyconnector/names/compat/" + f, kind, out);
            }
        }
        return List.copyOf(out);
    }

    private static void read(String resource, Kind kind, List<Entry> out) {
        String text = text(resource);
        if (text == null) return;
        for (String line : text.split("\\R")) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] cols = line.split("\t");
            if (cols.length < 3) {
                LOG.warn("{}: '{}' is not modid<TAB>legacy<TAB>name; ignored", resource, line);
                continue;
            }
            Entry e = entry(kind, cols[0], cols[1], cols[2], resource);
            if (e != null) out.add(e);
        }
    }

    private static String text(String resource) {
        try (InputStream in = NameMappings.class.getResourceAsStream(resource)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.warn("Could not read {}", resource, e);
            return null;
        }
    }

    private static String lower(String s) {
        return s == null ? null : s.toLowerCase(Locale.ROOT);
    }

    /** For tests: the config value of a kind (null: forget it, read the config again), and no aliases recorded so far. */
    static void configureForTest(Kind kind, String value) {
        synchronized (ACTIVE) {
            if (value == null) ACTIVE.remove(kind);
            else {
                Map<String, String> m = new HashMap<>();
                for (Entry e : parse(kind, value)) m.put(e.mod + "\t" + e.legacy, e.name);
                ACTIVE.put(kind, m);
            }
        }
        synchronized (RESOLVED) {
            RESOLVED.remove(kind);
        }
        synchronized (ALIASES) {
            ALIASES.remove(kind);
            OWN_IDS.clear();
            OWN_BASES.clear();
            FORMER_IDS.clear();
            PREFIX_KEPT.clear();
            SUBTYPES.clear();
            RENAMED.remove(kind);
            AMBIGUOUS.remove(kind);
        }
        synchronized (ACTIVE) {
            if (value == null) OWN_ON.remove(kind);
            else OWN_ON.put(kind, !namesOff(value));
        }
    }
}
