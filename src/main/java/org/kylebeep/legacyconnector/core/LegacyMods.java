package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Registry of every legacy mod loaded through the compatibility layer, in dependency order. */
public final class LegacyMods {
    private static final List<LegacyModRecord> MODS = new ArrayList<>();
    private static final Map<String, LegacyModRecord> BY_LEGACY_ID = new HashMap<>();
    private static final Map<String, LegacyPlatform> PLATFORMS = new LinkedHashMap<>();
    private static final Set<String> REPORTED_ORDER_CYCLES = new HashSet<>();
    private static OrderCache orderCache;
    /** Counts the mods added. */
    private static int added;

    private record OrderCache(long aliasRevision, String[] dependencies, boolean[] coreMods, List<LegacyModRecord> order) {
        boolean matches() {
            if (aliasRevision != LegacyConfig.modAliasRevision() || dependencies.length != MODS.size()) return false;
            for (int i = 0; i < dependencies.length; i++) {
                LegacyModRecord mod = MODS.get(i);
                if (coreMods[i] != mod.inCoreModJar() || !dependencies[i].equals(mod.dependencies())) return false;
            }
            return true;
        }
    }

    private LegacyMods() {}

    /** Everything outside a shim's own loader that decides which mods its mod list holds: equal states give equal lists. */
    public record ListState(int added, int mods, int failed, long aliases, String present, String bridged, String crossVersion, String crossVersionMods) {}

    public static synchronized ListState listState() {
        return new ListState(added, MODS.size(), LegacyLifecycle.failedCount(), LegacyConfig.modAliasRevision(),
                org.kylebeep.legacyconnector.core.flags.Flags.PRESENT_LEGACY_MODS.get(""), org.kylebeep.legacyconnector.core.flags.Flags.BRIDGED_MODS.get(""),
                org.kylebeep.legacyconnector.core.flags.Flags.CROSS_VERSION.get(), org.kylebeep.legacyconnector.core.flags.Flags.CROSS_VERSION_MODS.get(""));
    }

    public static synchronized void registerPlatform(LegacyPlatform platform) {
        PLATFORMS.put(platform.version(), platform);
    }

    /**
     * The platform family a legacy version runs on: 1.4.7, 1.5.2 and 1.6.4 mods are linked against the 1.7.10 shim and run on its platform
     * (see the loader's {@code LegacyVersion.forward}); every other version is its own family.
     */
    public static String family(String version) {
        return "1.6.4".equals(version) || "1.5.2".equals(version) || "1.4.7".equals(version) || "1.2.5".equals(version) || "1.3.2".equals(version) || "1.1".equals(version) || "1.0".equals(version) || "1.7.2".equals(version) ? "1.7.10" : "1.11.2".equals(version) || "1.10.2".equals(version) || "1.9.4".equals(version) || "1.8.9".equals(version) ? "1.12.2" : version;
    }

    /**
     * True for a mod written for Minecraft 1.2.5, 1.1 or 1.0 (hosted as 1.4.7, the loader's {@code LegacyVersion.isPre13}): one single-player world that was not remote, and no
     * creative tabs for mods.
     */
    public static boolean isPre13(LegacyModRecord mod) {
        if (mod == null || mod.metadata == null || !mod.metadata.has("sourceVersion")) return false;
        return isPre13(mod.metadata.get("sourceVersion").getAsString());
    }

    /** {@link #isPre13(LegacyModRecord)} for the id of a source version. */
    public static boolean isPre13(String sourceVersion) {
        return "1.2.5".equals(sourceVersion) || "1.1".equals(sourceVersion) || "1.0".equals(sourceVersion);
    }

    /** Whether the mod is for Minecraft 1.3.2 or older, where a block was drawn, hit and outlined by the one set of bounds it had at that moment. */
    public static boolean isPre14(LegacyModRecord mod) {
        return isPre13(mod) || mod != null && "1.3.2".equals(mod.minecraftVersion());
    }

    /** Whether the mod is for Minecraft 1.6.4 or older, where of several see-through faces behind each other only the nearest was drawn. */
    public static boolean isPre17(LegacyModRecord mod) {
        return isPre14(mod) || mod != null && ("1.6.4".equals(mod.version) || "1.5.2".equals(mod.version) || "1.4.7".equals(mod.version));
    }

    public static synchronized LegacyPlatform platform(String version) {
        LegacyPlatform p = PLATFORMS.get(family(version));
        if (p == null) throw new IllegalStateException("No legacy platform for Minecraft " + version);
        return p;
    }

    public static synchronized Iterable<LegacyPlatform> platforms() {
        return List.copyOf(PLATFORMS.values());
    }

    /** Coremod jars first, then by id; the same id in two versions: the older one first, as {@link #compatible} takes the last. */
    private static final Comparator<LegacyModRecord> STABLE = Comparator.comparing((LegacyModRecord m) -> !m.inCoreModJar())
            .thenComparing(m -> m.legacyId, String.CASE_INSENSITIVE_ORDER).thenComparing(m -> new org.apache.maven.artifact.versioning.DefaultArtifactVersion(m.version));

    static synchronized void add(LegacyModRecord mod) {
        if (mod.flag("clientSideOnly") && net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer()) {
            org.apache.logging.log4j.LogManager.getLogger("LegacyConnector").info("Skipping the client-only legacy mod {} on a dedicated server", mod.legacyId);
            return;
        }
        // FML constructs the mods side by side: they come here in another order in every start, and who asks for "the first that fits" got another mod
        int at = MODS.size();
        while (at > 0 && STABLE.compare(mod, MODS.get(at - 1)) < 0) at--;
        MODS.add(at, mod);
        added++;
        orderCache = null;
        families = null;
        BY_LEGACY_ID.merge(mod.legacyId.toLowerCase(Locale.ROOT), mod, (known, added) -> STABLE.compare(known, added) > 0 ? known : added);
    }

    /** Whether a dependency instruction holds the word; FML 1.12.2 took them in any order ({@code after-required}, {@code required-after-client}). */
    public static boolean says(String kind, String word) {
        for (String w : kind.split("-")) if (w.trim().equals(word)) return true;
        return false;
    }

    /** An instruction for the other side only, which FML passed over. */
    public static boolean otherSide(String kind) {
        boolean client = says(kind, "client");
        return (client || says(kind, "server")) && client != net.neoforged.fml.loading.FMLEnvironment.dist.isClient();
    }

    /**
     * All mods in dependency order. {@code after:X} / {@code required-after:X} add an edge from X to this mod;
     * {@code before:X} / {@code required-before:X} add an edge from this mod to X. The mods are walked in their stable order (coremod
     * jars first, then by id) and each one is preceded by what it depends on, the way FML's {@code TopologicalSort} did it (the same in
     * 1.7.2 and 1.7.10): a library is placed right before the first mod that requires it, so a mod that uses the library without declaring
     * it still finds it initialised when an earlier mod declares it.
     */
    public static synchronized List<LegacyModRecord> ordered() {
        if (orderCache != null && orderCache.matches()) return new ArrayList<>(orderCache.order());
        long aliasRevision = LegacyConfig.modAliasRevision();
        Map<String, LegacyModRecord> byId = new LinkedHashMap<>();
        List<LegacyModRecord> stable = MODS.stream().sorted(STABLE).toList();
        stable.stream()
                .forEach(m -> byId.put(key(m.version, m.legacyId), m));
        // Preserve the old duplicate-key behavior: the last stable entry wins.
        List<LegacyModRecord> nodes = new ArrayList<>(byId.values());
        Map<LegacyModRecord, Integer> stableIndex = new HashMap<>();
        for (int i = 0; i < stable.size(); i++) stableIndex.put(stable.get(i), i);

        Map<LegacyModRecord, Set<LegacyModRecord>> outgoing = new HashMap<>();
        for (LegacyModRecord mod : nodes) outgoing.put(mod, new HashSet<>());
        // Forge's wildcard dependencies use before-all / ordinary / after-all groups. Mods in the same
        // wildcard group are peers, not mutually dependent; literal pairwise edges between them create cycles.
        Set<LegacyModRecord> beforeAll = new HashSet<>();
        Set<LegacyModRecord> afterAll = new HashSet<>();
        Map<LegacyModRecord, Boolean> hasNamedBefore = new HashMap<>();
        Map<LegacyModRecord, Boolean> hasNamedAfter = new HashMap<>();
        for (LegacyModRecord mod : nodes) {
            for (String part : mod.dependencies().split(";")) {
                int colon = part.indexOf(':');
                if (colon < 0) continue;
                String kind = part.substring(0, colon).trim();
                boolean after = says(kind, "after") && !otherSide(kind);
                boolean before = says(kind, "before") && !otherSide(kind);
                if (!after && !before) continue;
                String target = dependencyTarget(part.substring(colon + 1));
                if ("*".equals(target)) {
                    if (after) afterAll.add(mod);
                    if (before) beforeAll.add(mod);
                } else {
                    if (after) hasNamedAfter.put(mod, true);
                    if (before) hasNamedBefore.put(mod, true);
                }
            }
        }
        for (LegacyModRecord mod : nodes) {
            for (LegacyModRecord other : nodes) {
                if (other == mod || !family(mod.version).equals(family(other.version))) continue;
                if (afterAll.contains(mod) && !afterAll.contains(other)) outgoing.get(other).add(mod);
                if (beforeAll.contains(mod) && !beforeAll.contains(other)) outgoing.get(mod).add(other);
            }
            // Forge's before/after sentinel barriers make these mixed declarations cyclic even if the named mod is absent.
            if ((afterAll.contains(mod) && (beforeAll.contains(mod) || hasNamedBefore.containsKey(mod)))
                    || (beforeAll.contains(mod) && hasNamedAfter.containsKey(mod))) {
                outgoing.get(mod).add(mod);
            }
        }
        for (LegacyModRecord mod : nodes) {
            for (String part : mod.dependencies().split(";")) {
                int colon = part.indexOf(':');
                if (colon < 0) continue;
                String kind = part.substring(0, colon).trim();
                boolean after = says(kind, "after") && !otherSide(kind);
                boolean before = says(kind, "before") && !otherSide(kind);
                if (!after && !before) continue;

                String target = dependencyTarget(part.substring(colon + 1));
                LegacyModRecord other = byId.get(key(mod.version, target));
                if (other == null) other = compatible(nodes, target, mod.version);
                // an add-on of one version hosted on that mod of another (1.12.2 add-ons on 1.7.10 Botania through the cross-version
                // linker): it still runs after the mod it requires, whose API it reaches; run first, it would start that API's class init
                // with no mod of the API's version active, and a failed static init takes the mod and every add-on down
                if (other == null) {
                    other = otherFamily(nodes, target, mod.version);
                    // the same for one it asked to run before (Botania Tweaks: required-before:botania): its 1.12.2 parent made its blocks in
                    // static init, the hosted 1.7.10 release makes them in its own preInit, so the add-on reads them only after that
                    if (other != null && before) {
                        after = true;
                        before = false;
                    }
                }
                if (other == null || other == mod) continue;

                LegacyModRecord from = after ? other : mod;
                LegacyModRecord to = after ? mod : other;
                outgoing.get(from).add(to);
            }
        }

        List<LegacyModRecord> out = dependenciesFirst(nodes, outgoing, stableIndex, afterAll);
        String[] dependencies = new String[MODS.size()];
        boolean[] coreMods = new boolean[MODS.size()];
        for (int i = 0; i < MODS.size(); i++) {
            dependencies[i] = MODS.get(i).dependencies();
            coreMods[i] = MODS.get(i).inCoreModJar();
        }
        orderCache = new OrderCache(aliasRevision, dependencies, coreMods, List.copyOf(out));
        return out;
    }

    /**
     * Depth-first order over the graph. FML refused a cyclic graph; here the mods of a cycle are collapsed into one component that keeps its
     * stable order, so every valid edge around it still counts. {@code after:*} mods are walked last, like the ones behind FML's after barrier.
     */
    private static List<LegacyModRecord> dependenciesFirst(List<LegacyModRecord> nodes, Map<LegacyModRecord, Set<LegacyModRecord>> outgoing,
            Map<LegacyModRecord, Integer> stableIndex, Set<LegacyModRecord> afterAll) {
        List<LegacyModRecord> remaining = nodes.stream().sorted(Comparator.comparingInt(stableIndex::get)).toList();
        // Iterative Kosaraju traversal: mod collections can be large, so do not recurse on the host stack.
        Map<LegacyModRecord, List<LegacyModRecord>> incomingNodes = new HashMap<>();
        for (LegacyModRecord mod : remaining) incomingNodes.put(mod, new ArrayList<>());
        for (LegacyModRecord mod : remaining) {
            for (LegacyModRecord next : outgoing.get(mod)) incomingNodes.get(next).add(mod);
        }
        Set<LegacyModRecord> visited = new HashSet<>();
        List<LegacyModRecord> finished = new ArrayList<>(remaining.size());
        java.util.ArrayDeque<WalkFrame> walk = new java.util.ArrayDeque<>();
        for (LegacyModRecord mod : remaining) {
            if (!visited.add(mod)) continue;
            walk.push(new WalkFrame(mod, outgoing.get(mod).iterator()));
            while (!walk.isEmpty()) {
                WalkFrame frame = walk.peek();
                if (!frame.edges().hasNext()) {
                    finished.add(walk.pop().mod());
                    continue;
                }
                LegacyModRecord next = frame.edges().next();
                if (visited.add(next)) walk.push(new WalkFrame(next, outgoing.get(next).iterator()));
            }
        }
        visited.clear();
        List<List<LegacyModRecord>> components = new ArrayList<>();
        java.util.ArrayDeque<LegacyModRecord> stack = new java.util.ArrayDeque<>();
        for (int i = finished.size() - 1; i >= 0; i--) {
            LegacyModRecord mod = finished.get(i);
            if (!visited.add(mod)) continue;
            List<LegacyModRecord> component = new ArrayList<>();
            stack.push(mod);
            while (!stack.isEmpty()) {
                LegacyModRecord entry = stack.pop();
                component.add(entry);
                for (LegacyModRecord next : incomingNodes.get(entry)) if (visited.add(next)) stack.push(next);
            }
            components.add(component);
        }
        Map<LegacyModRecord, Integer> componentOf = new HashMap<>();
        int[] first = new int[components.size()];
        List<Set<Integer>> required = new ArrayList<>(components.size());
        for (int i = 0; i < components.size(); i++) {
            List<LegacyModRecord> component = components.get(i);
            component.sort(Comparator.comparingInt(stableIndex::get));
            first[i] = stableIndex.get(component.get(0));
            required.add(new HashSet<>());
            for (LegacyModRecord mod : component) componentOf.put(mod, i);
            if (component.size() > 1 || outgoing.get(component.get(0)).contains(component.get(0))) {
                String cycleIds = component.stream().map(mod -> mod.legacyId.toLowerCase(Locale.ROOT)).sorted()
                        .collect(java.util.stream.Collectors.joining(","));
                if (REPORTED_ORDER_CYCLES.add(cycleIds)) {
                    org.apache.logging.log4j.LogManager.getLogger("LegacyConnector")
                            .warn("Ignoring cyclic legacy mod dependency ordering among: {}",
                                    component.stream().map(mod -> mod.legacyId).toList());
                }
            }
        }
        for (LegacyModRecord from : remaining) {
            int source = componentOf.get(from);
            for (LegacyModRecord target : outgoing.get(from)) {
                int dest = componentOf.get(target);
                if (dest != source) required.get(dest).add(source);
            }
        }
        List<Integer> roots = new ArrayList<>();
        for (int i = 0; i < first.length; i++) roots.add(i);
        Comparator<Integer> stableOrder = Comparator.comparingInt(i -> first[i]);
        roots.sort(Comparator.comparing((Integer i) -> components.get(i).stream().anyMatch(afterAll::contains)).thenComparing(stableOrder));
        List<LegacyModRecord> out = new ArrayList<>(nodes.size());
        boolean[] entered = new boolean[components.size()];
        java.util.ArrayDeque<ComponentFrame> path = new java.util.ArrayDeque<>();
        for (int root : roots) {
            if (entered[root]) continue;
            entered[root] = true;
            path.push(new ComponentFrame(root, required.get(root).stream().sorted(stableOrder).iterator()));
            while (!path.isEmpty()) {
                ComponentFrame frame = path.peek();
                if (!frame.required().hasNext()) {
                    out.addAll(components.get(path.pop().component()));
                    continue;
                }
                int next = frame.required().next();
                if (entered[next]) continue;
                entered[next] = true;
                path.push(new ComponentFrame(next, required.get(next).stream().sorted(stableOrder).iterator()));
            }
        }
        return out;
    }

    private record ComponentFrame(int component, java.util.Iterator<Integer> required) {}

    private record WalkFrame(LegacyModRecord mod, java.util.Iterator<LegacyModRecord> edges) {}

    private static String dependencyTarget(String target) {
        String id = target.trim();
        int at = id.indexOf('@');
        if (at >= 0) id = id.substring(0, at).trim();
        return LegacyConfig.modAlias(id);
    }

    private static String key(String version, String id) {
        return version + ":" + id.toLowerCase(Locale.ROOT);
    }

    /** Match within the caller's runtime family, preferring the exact Minecraft version. */
    private static LegacyModRecord compatible(Iterable<LegacyModRecord> mods, String id, String version) {
        if (id == null) return null;
        LegacyModRecord fallback = null;
        for (LegacyModRecord mod : mods) {
            if (!mod.legacyId.equalsIgnoreCase(id) && !mod.modernId.equalsIgnoreCase(id)) continue;
            if (mod.version.equals(version)) return mod;
            if (family(mod.version).equals(family(version))) fallback = mod;
        }
        return fallback;
    }

    /** A mod of that id in another runtime family (no mod of the caller's family has it): for ordering only, never for lookups. */
    private static LegacyModRecord otherFamily(Iterable<LegacyModRecord> mods, String id, String version) {
        if (id == null) return null;
        for (LegacyModRecord mod : mods) {
            if ((mod.legacyId.equalsIgnoreCase(id) || mod.modernId.equalsIgnoreCase(id)) && !family(mod.version).equals(family(version))) return mod;
        }
        return null;
    }

    public static synchronized LegacyModRecord byLegacyId(String id, String version) {
        return compatible(MODS, id, version);
    }

    private static final java.util.Set<String> MIXED_CASE_IDS = java.util.Set.of("1.8.9", "1.9.4", "1.10.2");

    /** Whether a jar of 1.8 to 1.10.2 is hosted beside the 1.12.2 ones: mod ids had upper-case letters there ("Forge", "IC2"), from 1.11 on they have none. */
    public static synchronized boolean hasJarsWithMixedCaseIds() {
        for (LegacyModRecord mod : MODS) if (MIXED_CASE_IDS.contains(mod.minecraftVersion())) return true;
        return false;
    }

    /** All mods, in the same order in every start. */
    public static synchronized List<LegacyModRecord> all() {
        return Collections.unmodifiableList(new ArrayList<>(MODS));
    }

    public static synchronized LegacyModRecord byLegacyId(String id) {
        return id == null ? null : BY_LEGACY_ID.get(id.toLowerCase(Locale.ROOT));
    }

    /** The id the content of the mod {@code legacyId} is named after ({@link LegacyModRecord#contentId}); {@code legacyId} itself for an unknown mod. */
    public static String contentId(String legacyId) {
        LegacyModRecord mod = byLegacyId(legacyId);
        return mod == null || mod.contentId.equals(mod.legacyId) ? legacyId : mod.contentId;
    }

    /** A block's or item's name with the id of the mod its content is named after, or null when that is the same name. */
    public static String contentName(String full) {
        int colon = full.indexOf(':');
        if (colon <= 0) return null;
        String domain = full.substring(0, colon), content = contentId(domain);
        return content.equals(domain) ? null : content + full.substring(colon);
    }

    /** Resolves either a legacy id ({@code BuildCraft|Core}) or a modern id ({@code buildcraft_core}). */
    public static synchronized LegacyModRecord find(String id) {
        if (id == null) return null;
        // The isolated FML id identifies one copy even when registry namespaces remain shared.
        for (LegacyModRecord m : MODS) if (m.container != null && m.container.getModId().equals(id)) return m;
        LegacyModRecord r = byLegacyId(id);
        if (r != null) return r;
        for (LegacyModRecord m : MODS) if (m.modernId.equals(id)) return m;
        return null;
    }

    /**
     * Whether {@code id} (legacy or modern id) names only legacy mods of versions other than {@code version}. A mod's
     * integration with another version of a mod cannot work (1.12.2 Botania's Thaumcraft 6 support crashed on 1.7.10's
     * Thaumcraft 4), so for its isModLoaded such a mod is absent.
     */
    public static synchronized boolean onlyOtherVersions(String id, String version) {
        boolean other = false;
        for (LegacyModRecord m : MODS) {
            if (!m.legacyId.equalsIgnoreCase(id) && !m.modernId.equalsIgnoreCase(id)) continue;
            if (family(m.version).equals(family(version))) return false;
            other = true;
        }
        return other;
    }

    /**
     * Whether a mod that only another legacy version has still counts as loaded for {@code version}'s mods: the loader found that every member their
     * jars call on its classes exists (CrossVersionFit), so the calls link through the cross-version bridge. A mod whose API was rewritten between
     * the versions stays absent for them, as do mods that failed to load.
     */
    /**
     * True when a legacy mod {@code id} is on disk for mods of {@code version} (the loader's present list, read before any mod is
     * registered): an entry of the same version family, an untagged one (bridged libraries, declared APIs), or a mod of another family
     * whose API links for this one ({@link #crossVersionLinkable}). A 1.12.2 jar or API library is no 1.7.10 mod: 1.7.10 integrations
     * would read its 1.7.10 classes and blocks, which do not exist (DragonAPI's wood list read Twilight Forest 1.12.2 as 1.7.10).
     */
    public static boolean presentOnDisk(String id, String version) {
        if (id == null) return false;
        java.util.List<String[]> entries = presentEntries().get(id.toLowerCase(Locale.ROOT));
        if (entries == null) return false;
        String fam = family(version);
        for (String[] entry : entries) {
            // entry: {family or null, id as spelled}
            if (entry[0] == null || entry[0].equals(fam) || crossVersionLinkable(entry[1], version)) return true;
        }
        return false;
    }

    private static volatile String presentRaw;
    private static volatile Map<String, java.util.List<String[]>> presentParsed = Map.of();

    /**
     * The loader's list of legacy mods on disk ({@code family:id,...}) by lower-case id, parsed once per value: {@link #presentOnDisk} is
     * asked on name lookups, thousands of times while mods load, and split the whole list each time.
     */
    private static Map<String, java.util.List<String[]>> presentEntries() {
        String raw = org.kylebeep.legacyconnector.core.flags.Flags.PRESENT_LEGACY_MODS.get("");
        if (raw.equals(presentRaw)) return presentParsed;
        Map<String, java.util.List<String[]>> parsed = new HashMap<>();
        for (String entry : raw.split(",")) {
            if (entry.isEmpty()) continue;
            int colon = entry.indexOf(':');
            String entryId = colon < 0 ? entry : entry.substring(colon + 1);
            parsed.computeIfAbsent(entryId.toLowerCase(Locale.ROOT), k -> new ArrayList<>()).add(new String[] {colon < 0 ? null : entry.substring(0, colon), entryId});
        }
        presentParsed = parsed;
        presentRaw = raw;
        return parsed;
    }

    /**
     * The version of a legacy mod by its jar, for as long as no mod is registered: the coremods run then and leave out members for a mod (or a version of
     * one) that is not there. They have to hear what the mod's own container answers later, or the class lacks what the mod uses in the game. Null: not known.
     */
    public static String versionOnDisk(String id, String version) {
        String fam = family(version), other = null;
        for (String line : org.kylebeep.legacyconnector.core.flags.Flags.PRESENT_LEGACY_VERSIONS.get("").split("\n")) {
            String[] row = line.split("\t", 3);
            if (row.length < 3 || !row[1].equalsIgnoreCase(id)) continue;
            if (row[0].isEmpty() || row[0].equals(fam)) return row[2];
            if (other == null) other = row[2];
        }
        return other;
    }

    /** What a stand-in container says as the version of {@code id}: the registered mod's, else its jar's, else "1.0.0" (a library a modern mod stands for). */
    public static String versionOrDefault(String id, String version) {
        LegacyModRecord record = byLegacyId(id);
        String known = record != null ? record.modVersion() : versionOnDisk(id, version);
        return known == null || known.isBlank() ? "1.0.0" : known;
    }

    /** The ids {@link #presentOnDisk} answers true for, as the loader spelled them. */
    public static List<String> presentIdsOnDisk(String version) {
        List<String> out = new ArrayList<>();
        for (String entry : org.kylebeep.legacyconnector.core.flags.Flags.PRESENT_LEGACY_MODS.get("").split(",")) {
            if (entry.isEmpty()) continue;
            int colon = entry.indexOf(':');
            String entryId = colon < 0 ? entry : entry.substring(colon + 1);
            if (presentOnDisk(entryId, version) && !out.contains(entryId)) out.add(entryId);
        }
        return out;
    }

    private record ApiNames(String raw, java.util.Set<String> names) {}

    private static volatile ApiNames apiNames = new ApiNames("", java.util.Set.of());

    /** Whether {@code id} is the name of an API package in the mods' jars ({@code @API(provides = ...)}) and of no library a modern mod stands for. */
    public static boolean isOnlyApi(String id, String version) {
        String raw = org.kylebeep.legacyconnector.core.flags.Flags.LEGACY_APIS.get("");
        ApiNames known = apiNames;
        if (!known.raw().equals(raw)) {
            java.util.Set<String> names = new java.util.HashSet<>();
            for (String entry : raw.split(",")) { // name@version
                int at = entry.indexOf('@');
                if (!entry.isEmpty()) names.add(at < 0 ? entry : entry.substring(0, at));
            }
            apiNames = known = new ApiNames(raw, names);
        }
        return known.names().contains(id) && !isBridged(id, version);
    }

    /** The libraries a modern mod stands for (the loader's library bridges) as mods of {@code version} see them: a bridge counts where its API is offered. */
    public static List<String> bridgedIds(String version) {
        List<String> out = new ArrayList<>();
        for (String entry : org.kylebeep.legacyconnector.core.flags.Flags.BRIDGED_MODS.get("").split(",")) {
            int colon = entry.indexOf(':');
            String id = entry.substring(colon + 1).trim();
            if (!id.isEmpty() && (colon < 0 || entry.substring(0, colon).equals(family(version)))) out.add(id);
        }
        return out;
    }

    /** Whether a modern mod stands for the library {@code id} for mods of {@code version} (a bridge switched off in the config does not). */
    public static boolean isBridged(String id, String version) {
        for (String bridged : bridgedIds(version)) if (bridged.equalsIgnoreCase(id)) return true;
        return false;
    }

    public static boolean crossVersionLinkable(String id, String version) {
        if (id == null || "false".equalsIgnoreCase(org.kylebeep.legacyconnector.core.flags.Flags.CROSS_VERSION.get())) return false;
        String want = family(version) + ":" + id.toLowerCase(Locale.ROOT);
        boolean listed = false;
        for (String pair : org.kylebeep.legacyconnector.core.flags.Flags.CROSS_VERSION_MODS.get("").split(",")) {
            if (pair.equals(want)) {
                listed = true;
                break;
            }
        }
        if (!listed) return false;
        LegacyModRecord record = byLegacyId(id);
        return record == null || !org.kylebeep.legacyconnector.core.LegacyLifecycle.hasFailed(record)
                || org.kylebeep.legacyconnector.core.LegacyLifecycle.isPartlyLoaded(record);
    }

    /**
     * True when at least one loaded legacy mod runs on the platform family of {@code version} (see {@link #family}). Only the shims' mods are listed here: mods
     * translated in place (1.13 to 1.20.1) are {@code Forge1201Runtime.modIds()}, and asking for one of their versions is always false.
     */
    public static boolean hasFamily(String version) {
        java.util.Set<String> known = families;
        if (known == null) known = families();
        return known.contains(family(version));
    }

    /** The platform families of the loaded mods, recomputed after a mod is added ({@link #hasFamily} is asked on every ore lookup). */
    private static volatile java.util.Set<String> families;

    private static synchronized java.util.Set<String> families() {
        java.util.Set<String> known = new java.util.HashSet<>();
        for (LegacyModRecord mod : MODS) known.add(family(mod.version));
        known = java.util.Set.copyOf(known);
        families = known;
        return known;
    }

    /**
     * True when {@code id} is the id of a modern (non-legacy) mod that is loaded: a legacy mod of the same name (TerraFirmaCraft 1.12.2 next to
     * TerraFirmaCraft 4.x; the legacy one loads as {@code tfc_legacy}) must not register things in a registry both of them write to under that
     * name (saved data files, Patchouli multiblocks).
     */
    /** True when {@code id} is the mod id of a legacy mod that runs through a shim (versions before 1.13, Beta included), not hosted in place. */
    public static synchronized boolean shimHostedId(String id) {
        if (id == null) return false;
        for (var m : MODS) {
            if (m.container != null && id.equals(m.container.getModId())) return !hostedInPlace(m.version);
        }
        return false;
    }

    /** 1.13 and later legacy versions are remapped in place onto the modern game rather than run through a shim. */
    /** True for the versions hosted in place on the modern pipeline (1.13 and newer), false for those that run through a shim. */
    public static boolean hostedInPlace(String version) {
        if (version == null || !version.startsWith("1.")) return false;
        int end = version.indexOf('.', 2);
        try {
            return Integer.parseInt(end < 0 ? version.substring(2) : version.substring(2, end)) >= 13;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static synchronized boolean sharedWithModernMod(String id) {
        try {
            var list = net.neoforged.fml.ModList.get();
            if (list == null || !list.isLoaded(id)) return false;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        for (var m : MODS) if (id.equals(m.container.getModId())) return false;
        return true;
    }

    public static synchronized boolean isEmpty() {
        return MODS.isEmpty();
    }
}
