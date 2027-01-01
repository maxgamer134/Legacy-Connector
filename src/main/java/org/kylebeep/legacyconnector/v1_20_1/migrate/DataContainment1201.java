package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Containment of bad data pack registry entries that come from translated 1.20.1 mods. In 1.21.1 ONE entry of a registry (a damage type, a biome, a
 * placed feature...) that does not decode fails the whole registry load: the world cannot be created, or opens in safe mode. 1.20.1 read much of this
 * data more leniently, so an entry the converter could not fix must not take the world down with it.
 *
 * <p>An element that replaces one of a pack below it (a 1.17 mod's own copy of a vanilla biome) gives way to that one when it does not decode: left
 * out altogether, vanilla's id would be missing, everything that names it would fail and no world would start.
 *
 * <p>Strategy otherwise (drop, never substitute): an element of a legacy mod's pack that fails to decode is left out and recorded; when the load then still
 * fails because other elements reference the missing one (unbound values at freeze), every element of a legacy pack whose JSON names a missing id
 * is left out as well, repeatedly, and the load runs again (bounded). Only packs of translated 1.20.1 mods are touched; the data of native mods,
 * vanilla and the user's data packs keep the vanilla behaviour (the load still fails for them). Every dropped element is logged once and recorded
 * for the mod under {@link LegacyProblems.Kind#DROPPED_DATA}, so reports arrive pre-diagnosed.
 */
public final class DataContainment1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/DataContainment");
    private static final Pattern KEY = Pattern.compile("ResourceKey\\[([a-z0-9_.:/-]+) / ([a-z0-9_.:/-]+)]");
    /** Elements dropped so far: "registry|id" to the reason. Survives the retries of one load (and later loads, as the data is the same). */
    private static final Map<String, String> DROPPED = new ConcurrentHashMap<>();
    /** Elements whose legacy version was passed over for the one of a pack below it: "registry|id" to the reason. Not missing, unlike the dropped ones. */
    private static final Map<String, String> REPLACED = new ConcurrentHashMap<>();
    private static volatile Set<String> legacyPacks;
    /** The data packs {@code GeneratedPack} adds (legacy mod content only). */
    private static final Set<String> GENERATED_PACKS = Set.of("legacyconnector_legacy_data", "legacyconnector_legacy_recipes",
            org.kylebeep.legacyconnector.core.pack.GeneratedPack.DIMENSIONS);
    /** Packs translated mods added themselves ({@link #ownPack}). */
    private static final Set<String> OWN_PACKS = ConcurrentHashMap.newKeySet();
    /** The error map of the last failed registry load, as logged by {@code RegistryDataLoader.logErrors}. */
    public static final ThreadLocal<Map<ResourceKey<?>, Exception>> LAST_ERRORS = new org.kylebeep.legacyconnector.core.WorldLocal<>(null, true);

    private DataContainment1201() {}

    /**
     * A translated mod makes a repository pack of its own (a pack finder of Forge's event, under any id it likes: {@code builtin/overrides}). Its files are as
     * old as the mod's and often replace another mod's or vanilla's. Every old way to make a pack comes through here; the answer is the id, for the caller.
     */
    public static String ownPack(String id) {
        if (id != null && !id.equals("vanilla") && !id.startsWith("mod/") && !id.startsWith("file/")) OWN_PACKS.add(id);
        return id;
    }

    /**
     * True when the pack id is the resource pack of a translated 1.20.1 mod ({@code mod/<id>}, {@code mod/<id>,<id>} for a file with several), a pack such a mod added itself ({@link #ownPack}), or the layer's generated data pack, whose entries all
     * come from legacy mods (world generation they registered in code, written as data: a structure set naming a structure that could not be written).
     */
    public static boolean legacyPack(String sourcePackId) {
        if (sourcePackId != null && (GENERATED_PACKS.contains(sourcePackId) || OWN_PACKS.contains(sourcePackId))) return true;
        if (sourcePackId == null || !sourcePackId.startsWith("mod/")) return false;
        Set<String> ids = legacyPacks;
        if (ids == null) {
            ids = new HashSet<>();
            for (String id : org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.contentModIds()) ids.add(id.toLowerCase(Locale.ROOT));
            legacyPacks = ids;
        }
        // NeoForge names the pack of a file by all its mods: mod/first,second
        for (String id : sourcePackId.substring("mod/".length()).toLowerCase(Locale.ROOT).split(",")) if (ids.contains(id)) return true;
        return false;
    }

    public static boolean dropped(ResourceKey<?> key) {
        return !DROPPED.isEmpty() && DROPPED.containsKey(id(key));
    }

    /** True when an earlier load found that the legacy version of the element cannot be used and a pack below has another one. */
    public static boolean replaced(ResourceKey<?> key) {
        return !REPLACED.isEmpty() && REPLACED.containsKey(id(key));
    }

    /** The versions of the element in the packs below the one {@code failed} comes from, the nearest first. */
    public static List<Resource> below(ResourceManager rm, ResourceKey<?> key, Resource failed) {
        ResourceLocation file = FileToIdConverter.json(Registries.elementsDirPath(ResourceKey.createRegistryKey(key.registry()))).idToFile(key.location());
        List<Resource> stack = rm.getResourceStack(file);
        List<Resource> out = new ArrayList<>();
        boolean under = false;
        for (int i = stack.size() - 1; i >= 0; i--) {
            Resource r = stack.get(i);
            if (under) out.add(r);
            else if (r.sourcePackId().equals(failed.sourcePackId())) under = true;
        }
        return out;
    }

    /** The element of a pack below was used in place of a legacy pack's. */
    public static void replace(ResourceKey<?> key, Resource used, Throwable why) {
        replace(key, used, root(why));
    }

    private static void replace(ResourceKey<?> key, Resource used, String reason) {
        if (REPLACED.putIfAbsent(id(key), reason) != null) return;
        String folder = key.registry().getPath();
        LOG.warn("Legacy Connector: a legacy mod's version of {} {} cannot be loaded by Minecraft 1.21.1 ({}); the one of {} is used instead", folder, key.location(),
                reason, used.sourcePackId());
        LegacyProblems.record(LegacyProblems.Kind.DROPPED_DATA, key.location().getNamespace(), folder + "/" + key.location(), reason);
    }

    private static String id(ResourceKey<?> key) {
        return key.registry() + "|" + key.location();
    }

    /** A legacy element failed to decode: leave it out. Returns false (caller rethrows) when the resource is not from a legacy pack. */
    public static boolean drop(ResourceKey<?> key, Resource resource, Throwable why) {
        if (!legacyPack(resource.sourcePackId())) return false;
        String reason = root(why);
        if (DROPPED.putIfAbsent(id(key), reason) == null) record(key, reason);
        return true;
    }

    private static String root(Throwable t) {
        Throwable c = t;
        while (c.getCause() != null && c.getCause() != c) c = c.getCause();
        String m = String.valueOf(c.getMessage() == null ? c.toString() : c.getMessage()).replaceAll("\\s+", " ");
        return m.length() > 160 ? m.substring(0, 160) : m;
    }

    private static void record(ResourceKey<?> key, String reason) {
        String folder = key.registry().getPath();
        LOG.warn("Legacy Connector: left out data pack entry {} of {} that Minecraft 1.21.1 cannot load ({}); the rest of the registry loads without it", key.location(), folder, reason);
        LegacyProblems.record(LegacyProblems.Kind.DROPPED_DATA, key.location().getNamespace(), folder + "/" + key.location(), reason);
    }

    /**
     * After a failed load: add every legacy element that names an id that is unbound or dropped to the dropped set, to a fixpoint. Returns true when
     * something new was dropped, so that loading again can succeed.
     */
    public static boolean prepareRetry(ResourceManager rm, List<RegistryDataLoader.RegistryData<?>> registries) {
        Map<ResourceKey<?>, Exception> errors = LAST_ERRORS.get();
        LAST_ERRORS.remove();
        if (errors == null) return false;
        Set<String> missing = new HashSet<>();
        for (var d : DROPPED.keySet()) missing.add(d.substring(d.indexOf('|') + 1));
        for (var e : errors.entrySet()) missing.addAll(unboundIds(String.valueOf(e.getValue().getMessage())));
        if (missing.isEmpty()) return false;
        record Entry(ResourceKey<?> key, Resource resource, String text) {}
        List<Entry> candidates = new ArrayList<>();
        for (var rd : registries) {
            FileToIdConverter conv = FileToIdConverter.json(Registries.elementsDirPath(rd.key()));
            for (var res : conv.listMatchingResources(rm).entrySet()) {
                if (!legacyPack(res.getValue().sourcePackId())) continue;
                ResourceKey<?> key = ResourceKey.create((ResourceKey) rd.key(), conv.fileToId(res.getKey()));
                if (DROPPED.containsKey(id(key)) || REPLACED.containsKey(id(key))) continue;
                try (Reader r = res.getValue().openAsReader()) {
                    java.io.StringWriter w = new java.io.StringWriter();
                    r.transferTo(w);
                    candidates.add(new Entry(key, res.getValue(), w.toString()));
                } catch (Exception ignored) {
                    // unreadable: the loader reports it as it did
                }
            }
        }
        boolean any = false;
        boolean grew = true;
        while (grew) {
            grew = false;
            for (var it = candidates.iterator(); it.hasNext(); ) {
                Entry c = it.next();
                String hit = names(c.text, missing);
                if (hit == null) continue;
                it.remove();
                List<Resource> below = below(rm, c.key, c.resource);
                if (!below.isEmpty()) {
                    replace(c.key, below.get(0), "references " + hit + ", which is left out");
                    any = true;
                    continue;
                }
                DROPPED.put(id(c.key), "references " + hit + ", which is left out");
                record(c.key, "references " + hit + ", which is left out");
                missing.add(c.key.location().toString());
                grew = true;
                any = true;
            }
        }
        return any;
    }

    /**
     * The ids an "Unbound values" message lists: {@code Unbound values in registry ResourceKey[root / reg]: [ids]}, the ids either as
     * {@code ResourceKey[reg / ns:id]} or bare {@code ns:id} (1.21.1 prints the locations). Empty for any other message.
     */
    static Set<String> unboundIds(String message) {
        Set<String> ids = new java.util.LinkedHashSet<>();
        if (message == null || !message.startsWith("Unbound values")) return ids;
        int open = message.indexOf("]: [");
        if (open < 0) return ids;
        int close = message.lastIndexOf(']');
        if (close <= open + 4) return ids;
        String list = message.substring(open + 4, close);
        Matcher m = KEY.matcher(list);
        boolean keys = false;
        while (m.find()) {
            ids.add(m.group(2));
            keys = true;
        }
        if (!keys) {
            for (String part : list.split(",")) {
                String id = part.strip();
                if (!id.isEmpty() && id.indexOf(':') > 0 && id.indexOf(' ') < 0) ids.add(id);
            }
        }
        return ids;
    }

    /** Fields that name a kind (a feature type, a rule's or a pool element's type) or a block state's block: never an entry of a data pack registry. */
    private static final Set<String> KINDS = Set.of("type", "predicate_type", "element_type", "processor_type", "Name");

    /**
     * The first missing id the JSON names as an entry ({@code "ns:path"}; ids of the minecraft namespace also unprefixed), else null. A mod often gives a feature
     * type and a configured feature the same id: an entry of that type does not name the missing entry ({@link #KINDS}).
     */
    static String names(String json, Set<String> missing) {
        Set<String> named = new HashSet<>();
        try {
            strings(com.google.gson.JsonParser.parseString(json), named);
        } catch (RuntimeException e) {
            return null;   // no JSON: nothing it names was read either, the loader reports the file itself
        }
        for (String id : missing) {
            if (named.contains(id)) return id;
            if (id.startsWith("minecraft:") && named.contains(id.substring(10))) return id;
        }
        return null;
    }

    private static void strings(com.google.gson.JsonElement json, Set<String> out) {
        if (json.isJsonArray()) {
            for (var e : json.getAsJsonArray()) strings(e, out);
        } else if (json.isJsonObject()) {
            var o = json.getAsJsonObject();
            for (var e : o.entrySet()) {
                // a dimension (beside its generator) names its dimension type so
                if (KINDS.contains(e.getKey()) && e.getValue().isJsonPrimitive() && !(e.getKey().equals("type") && o.has("generator"))) continue;
                out.add(e.getKey());
                strings(e.getValue(), out);
            }
        } else if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
            out.add(json.getAsString());
        }
    }

    private static final Set<String> COUNTED_OPTIONAL = ConcurrentHashMap.newKeySet();

    /**
     * After a successful load: an optional entry of a legacy pack's tag that names nothing in the loaded registry is skipped silently by 1.21.1; it is
     * counted on the tag's mod ({@code dropped_data}, once per entry), so a converted tag whose entries never came to exist (structures a mod registers in
     * code, not translated) still shows as a loss.
     */
    public static void countUnresolvedOptionalTagEntries(ResourceManager rm, net.minecraft.core.RegistryAccess access, List<RegistryDataLoader.RegistryData<?>> registries) {
        try {
            for (var rd : registries) {
                var registry = access.registry(rd.key()).orElse(null);
                if (registry == null) continue;
                FileToIdConverter conv = FileToIdConverter.json(Registries.tagsDirPath(rd.key()));
                for (var res : conv.listMatchingResources(rm).entrySet()) {
                    if (!legacyPack(res.getValue().sourcePackId())) continue;
                    ResourceLocation tag = conv.fileToId(res.getKey());
                    String text;
                    try (Reader r = res.getValue().openAsReader()) {
                        java.io.StringWriter w = new java.io.StringWriter();
                        r.transferTo(w);
                        text = w.toString();
                    } catch (Exception e) {
                        continue;
                    }
                    for (String id : optionalElementIds(text)) {
                        ResourceLocation loc = ResourceLocation.tryParse(id);
                        if (loc == null || org.kylebeep.legacyconnector.core.host.HostRegistries.has(registry, loc)) continue;
                        String subject = "tags/" + rd.key().location().getPath() + "/" + tag + " -> " + id;
                        if (!COUNTED_OPTIONAL.add(subject)) continue;
                        LegacyProblems.record(LegacyProblems.Kind.DROPPED_DATA, tag.getNamespace(), subject,
                                "optional tag entry names " + id + ", which does not exist (left out of the tag)");
                    }
                }
            }
        } catch (RuntimeException e) {
            LOG.debug("Legacy Connector: counting unresolved optional tag entries failed", e);
        }
    }

    /**
     * A tag file of a legacy pack that 1.21.1's {@code TagLoader.load} could not read ("Couldn't read tag list {} from {} in data pack {}", the tag is
     * skipped, e.g. a custom entry kind of a 1.18.2 library): counted on the mod whose file it is ({@code dropped_data}, once per file), not only logged.
     * {@code args} are the logger's arguments: tag id, file, pack id, exception. Returns them unchanged.
     */
    public static Object[] countUnreadableTag(Object[] args) {
        try {
            if (args == null || args.length < 3 || !(args[2] instanceof String pack) || !legacyPack(pack)) return args;
            String file = String.valueOf(args[1]);
            if (!COUNTED_OPTIONAL.add("unreadable " + file)) return args;
            String mod = pack.startsWith("mod/") ? pack.substring(4) : args[0] instanceof ResourceLocation tag ? tag.getNamespace() : pack;
            String why = args.length > 3 && args[3] instanceof Throwable t ? root(t) : "unreadable";
            LegacyProblems.record(LegacyProblems.Kind.DROPPED_DATA, mod, file, "tag file left out (1.21.1 cannot read it): " + why);
        } catch (RuntimeException e) {
            LOG.debug("Legacy Connector: counting an unreadable tag failed", e);
        }
        return args;
    }

    /** The element ids (not {@code #tags}) a tag file lists as {@code {"id": ..., "required": false}}. */
    public static List<String> optionalElementIds(String json) {
        List<String> out = new ArrayList<>();
        var root = com.google.gson.JsonParser.parseString(json);
        if (!root.isJsonObject() || !root.getAsJsonObject().has("values") || !root.getAsJsonObject().get("values").isJsonArray()) return out;
        for (var v : root.getAsJsonObject().getAsJsonArray("values")) {
            if (!v.isJsonObject()) continue;
            var o = v.getAsJsonObject();
            if (!o.has("id") || !o.has("required") || o.get("required").getAsBoolean()) continue;
            String id = o.get("id").getAsString();
            if (!id.startsWith("#")) out.add(id);
        }
        return out;
    }

    public static Map<String, String> droppedForTest() {
        return new HashMap<>(DROPPED);
    }
}
