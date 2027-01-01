package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * Decides which legacy libraries run as isolated units next to another copy ({@link SideBySide}).
 *
 * <p>Decision order for a legacy library whose mod id a native NeoForge 1.21.1 jar also uses: native bridge (the library is in
 * {@code libraries.tsv} without the {@code sideBySide} marker, i.e. the translated mods can link against the native API) &gt; side by side &gt; skipped
 * with a report line. For two legacy versions of one library the copy of the newer version keeps the id and the other becomes a unit.
 */
public final class SideBySidePlanner {
    private SideBySidePlanner() {}

    /** The plan and the report line of every jar that became a unit. */
    public record Result(SideBySide plan, Map<LegacyJar, String> notes) {}

    /**
     * @param modernIds     mod ids of the NeoForge jars of the mods folder
     * @param crossVersion  units for mod ids that two legacy versions share (see {@code LegacyModLocator.dropDuplicateMods}), id isolation only
     */
    public static Result plan(List<LegacyJar> legacy, Set<String> modernIds, Properties config, List<SideBySide.Unit> crossVersion) {
        return plan(legacy, modernIds, config, crossVersion, jar -> false);
    }

    /**
     * {@code bridged}: a jar an active library bridge replaces (its legacy API calls go to the native build, see LibraryBridges) never becomes a side-by-side
     * unit: the locator leaves the jar out, so a unit would rename its dependents' requirements to a mod id nothing provides.
     */
    public static Result plan(List<LegacyJar> legacy, Set<String> modernIds, Properties config, List<SideBySide.Unit> crossVersion,
            java.util.function.Predicate<LegacyJar> bridged) {
        Map<LegacyJar, String> notes = new IdentityHashMap<>();
        Set<String> include = SideBySide.idList(config, "include");
        NativeLibraries1201.setReplacedByNative(nativeWins(legacy, modernIds, include, notes));
        List<SideBySide.Unit> reserved = reservedUnits(legacy, modernIds, notes);
        if (!SideBySide.enabled(config)) return new Result(reserved.isEmpty() ? SideBySide.NONE : SideBySide.of(reserved), notes);
        Set<String> exclude = SideBySide.idList(config, "exclude");
        List<SideBySide.Unit> units = new ArrayList<>(crossVersion);
        units.addAll(reserved);
        Set<LegacyJar> isolated = Collections.newSetFromMap(new IdentityHashMap<>());
        for (LegacyJar jar : legacy) {
            if (jar.version != LegacyVersion.V1_20_1 || jar.mods.isEmpty()) continue;
            if (bridged.test(jar)) continue;
            // an engine mod (engine-mods.tsv: ModernFix, FerriteCore, Clumps of a 1.19.2 pack) is never loaded: its native build is the only copy, and
            // a hosted copy would answer the other mods' integration calls with classes the layer never loads
            if (LibraryBridges.obsoleteReason(jar) != null) continue;
            String id = reservedOwnId(jar.mods.get(0)) != null ? reservedOwnId(jar.mods.get(0)) : jar.mods.get(0).modernId();
            if (exclude.contains(id) || !modernIds.contains(id) || NativeLibraries1201.replacedByNative(jar)) continue;
            NativeLibraries1201.Library lib = NativeLibraries1201.table().get(id);
            String why = null;
            if (lib != null && !lib.preferSideBySide() && !include.contains(id)) {
                // bridged to the native build, unless the library is code only and its dependents do not link against that build (automatic fallback)
                why = codeOnlyFallback(jar, lib, legacy, notes);
                if (why == null) continue;
            }
            Set<String> roots;
            try {
                roots = SideBySide.rootsOf(SideBySide.packagesOf(jar.existing()));
            } catch (IOException | RuntimeException e) {
                continue;
            }
            if (roots.isEmpty()) continue;
            for (LegacyModDecl m : jar.mods) {
                String newId = SideBySide.newIdFor(m.modernId(), jar.version);
                units.add(new SideBySide.Unit(SideBySide.unitVersion(jar), m.modernId(), newId, roots, why != null ? why : "native " + id + " (NeoForge 1.21.1) is installed"));
            }
            isolated.add(jar);
        }
        SideBySide plan = SideBySide.of(units);
        Map<String, SideBySide.Unit> byKey = new LinkedHashMap<>();
        for (SideBySide.Unit u : units) byKey.put(u.version().id() + ":" + u.modId(), u);
        for (LegacyJar jar : legacy) {
            for (LegacyModDecl m : jar.mods) {
                SideBySide.Unit u = byKey.get(SideBySide.unitVersion(jar).id() + ":" + m.modernId());
                if (u == null || SideBySide.reserved(u) || !u.roots().isEmpty() && !isolated.contains(jar) || u.roots().isEmpty() && !crossVersion.contains(u)) continue;
                m.fmlIdOverride = u.newId();
                // two legacy versions of one mod, both hosted in full: the older copy registers under its own namespace
                boolean ownNamespace = crossVersion.contains(u) && ownNamespace(jar.version);
                if (ownNamespace) m.namespaceOverride = u.newId();
                notes.put(jar, "  side-by-side: " + m.modernId() + " loads as " + u.newId() + " next to its other copy (" + u.reason() + ")"
                        + (u.roots().isEmpty() ? "" : ", packages " + u.roots() + " relocated under " + SideBySide.prefix(u.version()))
                        + (ownNamespace ? ", its content registered as " + u.newId() + ":..." : "") + "\n");
            }
        }
        NativeLibraries1201.setIsolated(isolated);
        absentCopyNotes(legacy, modernIds, notes);
        return new Result(plan, notes);
    }

    /**
     * In-place mods (the 1.20.1 pipeline, 1.16.5-1.19.2 sources included) whose own id is reserved ({@link LegacyModDecl#RESERVED}: computercraft,
     * journeymap). Native mods probe those ids with {@code ModList.isLoaded} and then call into the native mod's classes (Create's CC: Tweaked
     * integration), which a hosted legacy copy does not have. The mod loads as {@code <id>_legacy}: its mods.toml, {@code @Mod} and subscriber ids
     * are renamed, and every in-place jar's {@code ModList} calls with the old id (its own and its addons') ask for the new one, so legacy code still
     * sees it loaded and native code does not. Its packages and registry namespace stay. One unit per in-place version, so addons of any
     * source version that ask for it are rewritten too. The shim versions rename such a mod in {@code LegacyModDecl.toModernId}. When the pack also
     * has the mod's native build, no reserved unit is made: the native build answers native callers, and the rules for a mod the pack has twice
     * decide the hosted copy (a mod: {@link #nativeWins} leaves it out, so legacy callers get the native build too; a library of {@code libraries.tsv}:
     * bridged to the native build, or isolated as {@code <id>_l1201}, whose callers the side-by-side unit rewrites).
     */
    /** The mod's own id when it is reserved ({@link LegacyModDecl#RESERVED}), else null. */
    static String reservedOwnId(LegacyModDecl m) {
        String own = m.ownId();
        return own != null && LegacyModDecl.RESERVED.contains(own) ? own : null;
    }

    static List<SideBySide.Unit> reservedUnits(List<LegacyJar> legacy, Set<String> modernIds, Map<LegacyJar, String> notes) {
        List<SideBySide.Unit> out = new ArrayList<>();
        Set<String> done = new java.util.HashSet<>();
        for (LegacyJar jar : legacy) {
            if (jar.version != LegacyVersion.V1_20_1) continue;
            // its native build is installed too: the jar is left out (nativeWins), and every caller, legacy or native, gets the native build
            if (NativeLibraries1201.replacedByNative(jar)) continue;
            for (LegacyModDecl m : jar.mods) {
                String own = reservedOwnId(m);
                // the native build is installed: it answers native callers itself, and the duplicate-mod / library rules decide what the hosted copy does
                if (own == null || m.fmlIdOverride != null || modernIds.contains(own)) continue;
                String newId = LegacyModDecl.reservedId(own);
                m.fmlIdOverride = newId;
                notes.put(jar, "  reserved id: " + own + " loads as " + newId + " (native mods that check for " + own + " do not see this copy; legacy"
                        + " mods do; its content stays " + own + ":...)\n");
                if (!done.add(own)) continue;
                for (LegacyVersion v : LegacyVersion.values()) {
                    if (v == LegacyVersion.V1_20_1 || v.forward() == LegacyVersion.V1_20_1) {
                        out.add(new SideBySide.Unit(v, own, newId, Set.of(), "reserved id: native mods check for " + own));
                    }
                }
            }
        }
        return out;
    }

    /**
     * 1.20.1 jars that are not libraries of the table ({@code libraries.tsv}), whose every mod id a native 1.21.1 build installs: the native build wins
     * and the jar is left out (its dependents link against the native build; members it lacks are reported as soft links). Only libraries are hosted as a
     * second copy next to their native build; a mod would otherwise exist twice (its blocks, items and recipe types registered by both copies).
     * {@code experimental.sideBySideLibraries.include} keeps a jar as a unit. The note names the content the copy would have doubled, when it has any
     * ({@link LibraryState1201#content}).
     */
    static Set<LegacyJar> nativeWins(List<LegacyJar> legacy, Set<String> modernIds, Set<String> include, Map<LegacyJar, String> notes) {
        Set<LegacyJar> out = Collections.newSetFromMap(new IdentityHashMap<>());
        for (LegacyJar jar : legacy) {
            if (jar.version != LegacyVersion.V1_20_1 || jar.mods.isEmpty()) continue;
            boolean all = true;
            for (LegacyModDecl m : jar.mods) {
                // a reserved own id (computercraft) is its native build's id, while its modern id is already <id>_legacy
                String id = reservedOwnId(m) != null ? reservedOwnId(m) : m.modernId();
                all &= modernIds.contains(id) && !NativeLibraries1201.table().containsKey(id) && !include.contains(id);
            }
            if (!all) continue;
            out.add(jar);
            String content = LibraryState1201.content(jar.existing());
            notes.put(jar, "  left out: the pack has this mod twice, as this 1.20.1 jar and as its native 1.21.1 build, and it is not a library (only"
                    + " libraries run as a second copy next to their native build" + (content == null ? "" : "; this copy adds content of its own: " + content)
                    + "); the native build is used and the mods that need it link against it. Remove one of the two copies from the mods folder\n");
        }
        return out;
    }

    /**
     * Whether a copy of this version isolated next to another legacy version's copy takes its unit id as registry namespace. The 1.7.10 family (1.2.5 to
     * 1.7.10) has no files named after registry ids: the layer generates them from what is registered. A 1.12.2 copy (1.8.9 to 1.11.2 sources included) has,
     * and they move with it ({@link org.kylebeep.legacyconnector.loader.resource.UnitNamespaces1122}). A 1.20.1 copy is the newest there is and keeps
     * the mod's namespace.
     */
    static boolean ownNamespace(LegacyVersion version) {
        return version.family() == LegacyVersion.V1_7_10 || version == LegacyVersion.V1_12_2;
    }

    /**
     * The automatic fallback for a library of {@code libraries.tsv} whose native 1.21.1 build is installed: when the 1.20.1 copy is CODE ONLY
     * ({@link LibraryState1201}: evidence in the jar, overridable by the table flags) and a mod that depends on it has references the native build does not have
     * ({@link LibraryApiCheck1201}), the 1.20.1 copy is isolated next to the native one instead of leaving those references unresolved. Returns the reason for
     * the unit, or null to keep the bridge (stateful library, or every reference links).
     *
     * <p>A copy of an OLDER generation of the library (a 1.18.2 or 1.19.2 jar, {@link LegacyJar#sourceVersion}) is judged by its dependents' references
     * alone (up to 1.16.5, whose names the check cannot compare, every dependent of its version keeps it): the table's bridges ({@code lib-*.tsv}) describe the 1.20.1 API, and an older API that the native build no longer has (Balm 3's block entity
     * and registry classes, Bookshelf 13's registry API) would leave its dependents without their library at all, while the old copy in the pack runs
     * as it did with them. Its own state (registries, network channels) lives under the unit's id, apart from the native build's.</p>
     */
    static String codeOnlyFallback(LegacyJar libJar, NativeLibraries1201.Library lib, List<LegacyJar> legacy, Map<LegacyJar, String> notes) {
        boolean codeOnly;
        String evidence;
        boolean older = libJar.sourceVersion != null && libJar.sourceVersion != LegacyVersion.V1_20_1;
        if (older) {
            codeOnly = true;
            evidence = "a " + libJar.sourceVersion.id() + " copy, an older API than the bridged 1.20.1 one";
        } else if ("stateful".equals(lib.state())) return null;
        else if ("codeonly".equals(lib.state())) {
            codeOnly = true;
            evidence = "table flag codeOnly";
        } else {
            LibraryState1201.State st = LibraryState1201.classify(libJar.existing());
            codeOnly = st.codeOnly();
            evidence = st.codeOnly() ? "no registry, network, capability or mixin use found" : st.evidence().get(0);
        }
        if (!codeOnly) return null;
        Set<String> classes = new java.util.HashSet<>();
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(libJar.existing().toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (n.endsWith(".class") && !n.startsWith("META-INF/")) classes.add(n.substring(0, n.length() - 6));
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
        String id = lib.modId().toLowerCase(Locale.ROOT);
        List<String> broken = new ArrayList<>(), theirs = new ArrayList<>();
        for (LegacyJar dep : legacy) {
            if (dep == libJar || dep.version != LegacyVersion.V1_20_1 || dep.mods.isEmpty()) continue;
            if (older && dep.sourceVersion != libJar.sourceVersion) continue; // a 1.20.1 dependent links against the native build, as before
            if (!NativeLibraries1201.dependencies(dep).containsKey(id)) continue;
            // the copy the player added for the mods of its version is theirs, also where the layer could lead them to the native build; its names are MCP's,
            // so the 1.20.1 tables cannot judge them
            if (older && org.kylebeep.legacyconnector.loader.transform.LibraryApiCheck1201.hasOldNames(libJar.sourceVersion.id())) {
                theirs.add(dep.fileName());
                continue;
            }
            Set<String> un = org.kylebeep.legacyconnector.loader.transform.LibraryApiCheck1201.unresolved(dep.existing(), LegacyVersion.V1_20_1.id(), classes::contains);
            if (!un.isEmpty()) broken.add(dep.fileName() + " (" + un.size() + (un.size() >= 40 ? "+" : "") + ", e.g. " + un.iterator().next() + ")");
        }
        if (!theirs.isEmpty()) return "the " + libJar.sourceVersion.id() + " copy of " + lib.name() + " serves the mods written against it: " + String.join("; ", theirs);
        if (broken.isEmpty()) return null;
        return lib.name() + " is code only (" + evidence + ") and the installed native build lacks references of " + String.join("; ", broken);
    }

    /**
     * A mod that depends on a library of the table whose native 1.21.1 build is installed and whose 1.20.1 copy is NOT in the pack, with classes of that build's
     * packages that the build lacks: the note says that installing the 1.20.1 copy instead lets the mod load (a code-only library may stay in both versions and then runs side by side).
     */
    static void absentCopyNotes(List<LegacyJar> legacy, Set<String> modernIds, Map<LegacyJar, String> notes) {
        Set<String> legacyClasses = null;
        Set<String> present = new java.util.HashSet<>();
        for (LegacyJar j : legacy) if (j.version == LegacyVersion.V1_20_1) for (LegacyModDecl m : j.mods) present.add(m.modernId());
        for (LegacyJar dep : legacy) {
            if (dep.version != LegacyVersion.V1_20_1 || dep.mods.isEmpty()) continue;
            List<String> libs = new ArrayList<>();
            Set<String> libIds = new java.util.LinkedHashSet<>();
            Map<String, String> libNames = new java.util.HashMap<>();
            for (String id : NativeLibraries1201.dependencies(dep).keySet()) {
                NativeLibraries1201.Library lib = NativeLibraries1201.table().get(id);
                if (lib != null && !lib.nativeOnly() && modernIds.contains(id) && !present.contains(id) && !"stateful".equals(lib.state())) {
                    libs.add(lib.name());
                    libIds.add(id.replace("_", ""));
                    libNames.put(id.replace("_", ""), lib.name());
                }
            }
            if (libs.isEmpty()) continue;
            // judged: classes of a native library's packages that no 1.20.1 jar of the set holds (the mod's own classes and other mods' classes sit in
            // the same author namespace as a library often enough: net/blay09/mods/<mod> next to net/blay09/mods/balm), or of a package named after one of
            // the libraries the mod depends on (a package the native build dropped: net/darkhax/bookshelf/api)
            if (legacyClasses == null) legacyClasses = classesOf(legacy);
            Set<String> own = legacyClasses;
            Set<String> un = org.kylebeep.legacyconnector.loader.transform.LibraryApiCheck1201.unresolved(dep.existing(), LegacyDependencies.madeFor(dep).id(),
                    o -> !own.contains(o) && (org.kylebeep.legacyconnector.loader.transform.NativeClasses1201.inLibraryPackage(o)
                            || org.kylebeep.legacyconnector.loader.transform.NativeClasses1201.presence(o) != null && packageNames(o, libIds)));
            if (un.isEmpty()) continue;
            if (dep.sourceVersion != null && dep.sourceVersion != LegacyVersion.V1_20_1) {
                // an older mod: its library's copy of that version runs side by side, so the native build stays for everything else
                notes.merge(dep, "  note: references into the installed native build of " + String.join(", ", libs) + " do not link (e.g. " + un.iterator().next()
                        + "); install the " + dep.sourceVersion.id() + " copy of the library too: it runs next to the 1.21.1 build, for the mods of that version\n",
                        (a, b) -> a + b);
                continue;
            }
            // only the libraries whose package the references name: a screen helper of one library says nothing about the others the mod depends on
            List<String> named = new ArrayList<>();
            for (String lib : libIds) if (un.stream().anyMatch(u -> packageNames(ownerOf(u), Set.of(lib)))) named.add(libNames.get(lib));
            // the library is none the mod declares (an add-on names only the mod it extends, which brings the library): found by its package, not blamed on the others
            if (named.isEmpty()) {
                for (NativeLibraries1201.Library lib : NativeLibraries1201.table().values()) {
                    String id = lib.modId().replace("_", "");
                    if (modernIds.contains(lib.modId()) && un.stream().anyMatch(u -> packageNames(ownerOf(u), Set.of(id)))) named.add(lib.name());
                }
            }
            notes.merge(dep, "  note: references into the installed native build of " + String.join(", ", named.isEmpty() ? libs : named) + " do not link (e.g. " + un.iterator().next()
                    + "); installing the " + LegacyDependencies.madeFor(dep).id() + " copy of the library lets this mod load: in place of the 1.21.1 build, which is used when both are installed"
                    + " (only a library that is code only runs side by side next to it)\n", (a, b) -> a + b);
        }
    }

    /** The class of a {@code LibraryApiCheck1201} reference: {@code class a/B} or {@code method a/B.m(desc)}. */
    private static String ownerOf(String reference) {
        String name = reference.substring(reference.indexOf(' ') + 1);
        return name.indexOf('.') < 0 ? name : name.substring(0, name.indexOf('.'));
    }

    /** Whether a package segment of the class is one of the ids ({@code _} dropped, any case): {@code net/darkhax/bookshelf/api/Services} for {@code bookshelf}. */
    static boolean packageNames(String internalName, Set<String> ids) {
        String[] parts = internalName.split("/");
        for (int i = 0; i < parts.length - 1; i++) if (ids.contains(parts[i].toLowerCase(Locale.ROOT).replace("_", ""))) return true;
        return false;
    }

    /** Class names (internal form) of the 1.20.1 jars of the set. */
    private static Set<String> classesOf(List<LegacyJar> legacy) {
        Set<String> out = new java.util.HashSet<>();
        for (LegacyJar j : legacy) {
            if (j.version != LegacyVersion.V1_20_1) continue;
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(j.existing().toFile())) {
                for (var en = zip.entries(); en.hasMoreElements(); ) {
                    String n = en.nextElement().getName();
                    if (n.endsWith(".class") && !n.startsWith("META-INF/")) out.add(n.substring(0, n.length() - 6));
                }
            } catch (IOException | RuntimeException ignored) {
                // unreadable: the translator reports it
            }
        }
        return out;
    }

    /** For tests and the locator: lower-case id of a library mod. */
    static String key(String id) {
        return id.toLowerCase(Locale.ROOT);
    }
}
