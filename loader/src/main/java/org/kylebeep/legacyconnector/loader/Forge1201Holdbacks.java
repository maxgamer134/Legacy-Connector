package org.kylebeep.legacyconnector.loader;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * Forge 1.20.1 jars that NeoForge would refuse in a way that stops the whole launch: a mod written for a language loader the pack does not have in
 * its NeoForge 1.21.1 build ("Missing language kotlinforforge"), or a mod whose mandatory dependency will not be there (a mod that is not installed,
 * or an engine mod this layer does not load on 1.21.1). They are left out with the reason, so the rest of the pack starts; the report names them.
 */
final class Forge1201Holdbacks {
    private Forge1201Holdbacks() {}

    /** Languages every NeoForge 1.21.1 game has. */
    private static final Set<String> BUILTIN_LANGUAGES = Set.of("javafml", "lowcodefml");
    /** The language whose NeoForge 1.21.1 provider (Scalable Cats Force) brings the Scala library a Scorge mod needs. */
    static final String SCALA_PROVIDER = "kotori_scala";
    /** Dependency ids the game itself provides. */
    private static final Set<String> BUILTIN_IDS = Set.of("forge", "minecraft", "neoforge", "fml", "java");
    static final String LANGUAGE_SERVICE = "META-INF/services/net.neoforged.neoforgespi.language.IModLanguageLoader";

    /**
     * Development runs only: the mods on the class path ({@code runtimeOnly} in build.gradle), which NeoForge loads beside the mods folder. Empty in a
     * player's game ({@code production}), where a mod counts only when it lies in the mods folder.
     */
    static Set<String> developmentMods(boolean production, List<Path> classPath) {
        Set<String> out = new HashSet<>();
        if (production) return out;
        for (Path p : classPath) {
            try (ZipFile zip = new ZipFile(p.toFile())) {
                ZipEntry e = zip.getEntry("META-INF/neoforge.mods.toml");
                if (e == null) continue;
                try (InputStream in = zip.getInputStream(e)) {
                    out.addAll(modIds(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
                }
            } catch (IOException | RuntimeException ignored) {
                // not a readable jar
            }
        }
        return out;
    }

    /** One unmet mandatory dependency or language loader for a jar, used both for the report and for NeoForge's missing-dependency screen. */
    record Missing(String ownerName, String depId, String versionRange, String reason, String installHint, boolean transitive) {}

    private record RequiredDep(String id, String versionRange) {}

    private static String ownerName(LegacyJar j) {
        if (j.mods.isEmpty()) return j.fileName();
        LegacyModDecl m = j.mods.get(0);
        return m.name != null && !m.name.isBlank() ? m.name : m.legacyId;
    }

    /**
     * The 1.20.1 jars whose {@code modLoader} is a language no installed NeoForge 1.21.1 jar provides. A provider is recognised by its
     * {@code IModLanguageLoader} service (in the jar or nested under {@code META-INF/jarjar/}): the language name appears in its module name or in the
     * name of its loader class (Kotlin for Forge: {@code thedarkcolour.kotlinforforge...}; Scalable Cats Force: module {@code kotori_scala}).
     */
    static Map<LegacyJar, String> missingLanguage(List<LegacyJar> jars, List<Path> nativeJars) {
        Map<LegacyJar, String> out = new IdentityHashMap<>();
        missingLanguageDetails(jars, nativeJars).forEach((j, m) -> out.put(j, m.reason()));
        return out;
    }

    static Map<LegacyJar, Missing> missingLanguageDetails(List<LegacyJar> jars, List<Path> nativeJars) {
        Map<LegacyJar, Missing> out = new IdentityHashMap<>();
        Set<String> tokens = null;
        for (LegacyJar j : jars) {
            if (j.version != LegacyVersion.V1_20_1 || j.mods.isEmpty()) continue;
            String language = language(j);
            // a Scorge (Forge 1.16 Scala) mod runs on the Java loader (ScorgeEntries1201) with the Scala of the pack's Scala language provider
            if (language != null && language.equalsIgnoreCase("scorge")) language = SCALA_PROVIDER;
            if (language == null || BUILTIN_LANGUAGES.contains(language.toLowerCase(Locale.ROOT))) {
                // a Java mod that carries a language's provider needs that language: the nested provider is left out of its translation
                Set<String> carried = ForgeLanguageProviders.carriedLanguages(j.existing());
                if (carried == null || carried.isEmpty()) continue;
                if (tokens == null) tokens = languageTokens(nativeJars);
                Set<String> installed = tokens;
                language = carried.stream().filter(c -> !provided(c, installed)).findFirst().orElse(null);
                if (language == null) continue;
            }
            if (tokens == null) tokens = languageTokens(nativeJars);
            if (provided(language, tokens)) continue;
            NativeLibraries1201.Library lib = NativeLibraries1201.table().get(language.toLowerCase(Locale.ROOT));
            String hint = "Install the NeoForge 1.21.1 build of " + (lib != null ? lib.name() + " (" + lib.url() + ")" : "'" + language + "'");
            String reason = "not loaded: it needs the language loader '" + language + "', which is not installed; install its NeoForge 1.21.1 build"
                    + (lib != null ? " (" + lib.name() + ", " + lib.url() + ")" : "") + ". The Forge 1.20.1 build of a language loader cannot run on NeoForge 1.21.1";
            out.put(j, new Missing(ownerName(j), language, "", reason, hint, false));
        }
        return out;
    }

    /** Whether one of the provider tokens names {@code language} (case, dots, dashes and underscores ignored). */
    static boolean provided(String language, Set<String> tokens) {
        String want = normal(language);
        if (want.isEmpty()) return true;
        for (String t : tokens) if (t.contains(want)) return true;
        return false;
    }

    private static String normal(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** The {@code modLoader} of a jar's mods.toml, or null. */
    private static String language(LegacyJar jar) {
        try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
            ZipEntry e = zip.getEntry("META-INF/mods.toml");
            if (e == null) return null;
            try (InputStream in = zip.getInputStream(e)) {
                String loader = ModsToml.value(new String(in.readAllBytes(), StandardCharsets.UTF_8), "modLoader");
                return loader == null || loader.isBlank() ? null : loader.strip();
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Normalised module names and loader class names of every NeoForge language provider among {@code nativeJars}. */
    static Set<String> languageTokens(List<Path> nativeJars) {
        Set<String> out = new HashSet<>();
        for (Path p : nativeJars) {
            try (ZipFile zip = new ZipFile(p.toFile())) {
                ArchiveBudget budget = ArchiveBudget.inMemory();
                Map<String, byte[]> entries = new LinkedHashMap<>();
                for (String name : List.of(LANGUAGE_SERVICE, "META-INF/MANIFEST.MF")) {
                    ZipEntry e = zip.getEntry(name);
                    if (e != null) try (InputStream in = zip.getInputStream(e)) {
                        entries.put(name, budget.read(in));
                    }
                }
                collect(entries, out);
                for (var en = zip.entries(); en.hasMoreElements(); ) {
                    ZipEntry e = en.nextElement();
                    if (org.kylebeep.legacyconnector.loader.transform.NestedCopies1201.nestedJarPath(e.getName())) {
                        try (InputStream in = zip.getInputStream(e)) {
                            nested(budget.read(in), out, 1, budget);
                        }
                    }
                }
            } catch (IOException | RuntimeException ignored) {
                // not a readable jar: FML reports it
            }
        }
        return out;
    }

    static void nested(byte[] data, Set<String> out, int depth, ArchiveBudget budget) throws IOException {
        if (depth > 3) return;
        Map<String, byte[]> entries = new LinkedHashMap<>();
        List<byte[]> inner = new ArrayList<>();
        try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(data))) {
            for (ZipEntry e = zin.getNextEntry(); e != null; e = zin.getNextEntry()) {
                String n = e.getName();
                if (n.equals(LANGUAGE_SERVICE) || n.equals("META-INF/MANIFEST.MF")) entries.put(n, budget.read(zin));
                else if (org.kylebeep.legacyconnector.loader.transform.NestedCopies1201.nestedJarPath(n)) inner.add(budget.read(zin));
            }
        }
        collect(entries, out);
        for (byte[] b : inner) nested(b, out, depth + 1, budget);
    }

    /** Adds the tokens of one jar when it declares a NeoForge language loader. */
    private static void collect(Map<String, byte[]> entries, Set<String> out) throws IOException {
        byte[] service = entries.get(LANGUAGE_SERVICE);
        if (service == null) return;
        for (String line : new String(service, StandardCharsets.UTF_8).split("\\R")) {
            String cls = line.replaceAll("#.*", "").strip();
            if (!cls.isEmpty()) out.add(normal(cls));
        }
        byte[] manifest = entries.get("META-INF/MANIFEST.MF");
        if (manifest != null) {
            String module = new Manifest(new ByteArrayInputStream(manifest)).getMainAttributes().getValue("Automatic-Module-Name");
            if (module != null && !module.isBlank()) out.add(normal(module));
        }
    }

    /**
     * The 1.20.1 jars with a mandatory dependency (for this side) that will not be there: not among the native mods, the legacy mods that load, the
     * mods those carry in Jar-in-Jar archives or the bridged libraries. Repeated until nothing changes, so a mod that needs a left-out mod is left
     * out too. An engine mod (Oculus, Embeddium, ...) is never loaded here, so a mod that requires one is left out with what to install instead.
     *
     * @param loading whether a jar is loaded at all (not skipped for another reason)
     * @param present lower-case ids that are there whatever the legacy set does (native mods, bridged libraries)
     * @param nested  the mod ids a jar carries in its Jar-in-Jar archives
     * @param client  true on the client (dependencies marked SERVER do not count), false on a dedicated server (CLIENT ones do not)
     */
    static Map<LegacyJar, String> unmetRequired(List<LegacyJar> jars, Predicate<LegacyJar> loading, Set<String> present,
            Function<LegacyJar, Set<String>> nested, boolean client) {
        Map<LegacyJar, String> out = new IdentityHashMap<>();
        unmetRequiredDetails(jars, loading, present, nested, client).forEach((j, m) -> out.put(j, m.reason()));
        return out;
    }

    static Map<LegacyJar, Missing> unmetRequiredDetails(List<LegacyJar> jars, Predicate<LegacyJar> loading, Set<String> present,
            Function<LegacyJar, Set<String>> nested, boolean client) {
        Map<LegacyJar, Missing> out = new IdentityHashMap<>();
        Map<String, String> standIns = StandIns.providedIds();
        Map<LegacyJar, Set<String>> nestedIds = new IdentityHashMap<>();
        Map<LegacyJar, List<RequiredDep>> required = new IdentityHashMap<>();
        for (LegacyJar j : jars) if (j.version == LegacyVersion.V1_20_1 && !j.mods.isEmpty()) required.put(j, requiredDeps(j, client));
        Set<String> heldBackIds = new HashSet<>();
        boolean changed = true;
        while (changed) {
            changed = false;
            Set<String> have = new HashSet<>(present);
            // a 1.21.1 build with other classes is not the library a 1.20.1 mod asks for (the mod failed on the first of them): only the 1.20.1 build is
            have.removeIf(Forge1201Holdbacks::otherApi);
            for (LegacyJar j : jars) {
                if (out.containsKey(j) || !loading.test(j)) continue;
                for (LegacyModDecl m : j.mods) {
                    have.add(m.legacyId.toLowerCase(Locale.ROOT));
                    have.add(m.fmlId().toLowerCase(Locale.ROOT));
                }
                if (j.version == LegacyVersion.V1_20_1) {
                    for (String id : nestedIds.computeIfAbsent(j, nested)) have.add(id.toLowerCase(Locale.ROOT));
                }
            }
            for (Map.Entry<LegacyJar, List<RequiredDep>> e : required.entrySet()) {
                LegacyJar j = e.getKey();
                if (out.containsKey(j) || !loading.test(j)) continue;
                for (RequiredDep dep : e.getValue()) {
                    String id = dep.id();
                    if (BUILTIN_IDS.contains(id) || have.contains(id) || have.contains(LibraryBridges.alias(id).toLowerCase(Locale.ROOT))) continue;
                    // a stand-in (a modern id on top of a hosted legacy mod) can provide it while that legacy mod loads
                    String standInBase = standIns.get(id);
                    if (standInBase != null && have.contains(standInBase)) continue;
                    boolean transitive = heldBackIds.contains(id);
                    out.put(j, new Missing(ownerName(j), id, dep.versionRange(), reason(j, id), installHint(j, id), transitive));
                    for (LegacyModDecl m : j.mods) {
                        heldBackIds.add(m.legacyId.toLowerCase(Locale.ROOT));
                        heldBackIds.add(m.fmlId().toLowerCase(Locale.ROOT));
                    }
                    changed = true;
                    break;
                }
            }
        }
        return out;
    }

    /** Whether the library's NeoForge 1.21.1 build has other classes than the 1.20.1 one ({@code otherApi} in libraries.tsv). */
    private static boolean otherApi(String id) {
        NativeLibraries1201.Library lib = NativeLibraries1201.table().get(id);
        return lib != null && lib.otherApi();
    }

    private static String installHint(LegacyJar jar, String id) {
        LibraryBridges.EngineMod engine = LibraryBridges.engineMod(id, jar);
        if (engine != null) {
            return engine.names().get(0) + " (" + id + ") is an engine mod not loaded on 1.21.1"
                    + (engine.replacement() == null || engine.replacement().isBlank() ? "" : "; 1.21.1 counterpart: " + engine.replacement());
        }
        if (id.equals("connectormod")) return "Install Sinytra Connector and Forgified Fabric API for Minecraft 1.21.1";
        NativeLibraries1201.Library lib = NativeLibraries1201.table().get(id);
        if (lib != null && lib.otherApi()) return "Install the 1.20.1 build of " + lib.name() + " (" + lib.url() + ") in place of a 1.21.1 build, which has other classes";
        if (lib != null) {
            return "Install the NeoForge 1.21.1 build of " + lib.name() + " (" + lib.url() + ")";
        }
        String mc = jar.sourceVersion != null ? jar.sourceVersion.id() : jar.version != null ? jar.version.id() : "1.20.1";
        return "Install '" + id + "' for Minecraft " + mc + " (or its NeoForge 1.21.1 build)";
    }

    private static String reason(LegacyJar jar, String id) {
        LibraryBridges.EngineMod engine = LibraryBridges.engineMod(id, jar);
        if (engine != null) {
            return "not loaded: it requires " + engine.names().get(0) + " (" + id + "), an engine mod that is not loaded on 1.21.1"
                    + (engine.replacement() == null || engine.replacement().isBlank() ? "" : " (its 1.21.1 counterpart is " + engine.replacement() + ")")
                    + "; NeoForge would stop the whole game on the missing dependency";
        }
        if (id.equals("connectormod")) {
            return "not loaded: it requires Sinytra Connector, which is not installed; install its build for Minecraft 1.21.1 and Forgified Fabric API"
                    + ". NeoForge would stop the whole game on the missing dependency";
        }
        NativeLibraries1201.Library lib = NativeLibraries1201.table().get(id);
        if (lib != null && lib.otherApi()) {
            return "not loaded: it requires the 1.20.1 build of " + lib.name() + ", which is not installed; the NeoForge 1.21.1 build has other classes and cannot stand in."
                    + " Install the 1.20.1 build in its place (" + lib.url() + ")";
        }
        if (lib != null) {
            return "not loaded: it requires " + lib.name() + ", which is not installed; install its NeoForge 1.21.1 build (" + lib.url()
                    + "). NeoForge would stop the whole game on the missing dependency";
        }
        return "not loaded: it requires the mod '" + id + "', which is not installed (or is not loaded); NeoForge would stop the whole game on the missing dependency";
    }

    /**
     * The mandatory dependency ids (lower case) of a jar's mods.toml that count on this side, and those of the mods it carries in its Jar-in-Jar
     * archives ({@code META-INF/jarjar/}, one level): NeoForge loads a nested mod as its own, so a missing dependency of one stopped the whole game (a
     * jetpack mod carrying a flight library written in Kotlin, with Kotlin for Forge absent). Ids the jar or its nested mods provide themselves do not count.
     */
    static List<String> requiredIds(LegacyJar jar, boolean client) {
        return requiredDeps(jar, client).stream().map(RequiredDep::id).toList();
    }

    static List<String> requiredIds(String toml, boolean client) {
        return requiredDeps(toml, client).stream().map(RequiredDep::id).toList();
    }

    private static List<RequiredDep> requiredDeps(LegacyJar jar, boolean client) {
        try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
            List<RequiredDep> out = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            Set<String> own = new HashSet<>();
            ZipEntry e = zip.getEntry("META-INF/mods.toml");
            if (e != null) {
                try (InputStream in = zip.getInputStream(e)) {
                    String toml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                    for (RequiredDep d : requiredDeps(toml, client)) if (seen.add(d.id())) out.add(d);
                    own.addAll(modIds(toml));
                }
            }
            ArchiveBudget budget = ArchiveBudget.inMemory();
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry n = entries.nextElement();
                if (!org.kylebeep.legacyconnector.loader.transform.NestedCopies1201.nestedJarPath(n.getName())) continue;
                try (ZipInputStream nested = new ZipInputStream(zip.getInputStream(n))) {
                    for (ZipEntry ne; (ne = nested.getNextEntry()) != null; ) {
                        if (!ne.getName().equals("META-INF/mods.toml")) continue;
                        String toml = new String(budget.read(nested), StandardCharsets.UTF_8);
                        own.addAll(modIds(toml));
                        for (RequiredDep d : requiredDeps(toml, client)) if (seen.add(d.id())) out.add(d);
                        break;
                    }
                } catch (IOException | RuntimeException ignored) {
                    // an unreadable nested jar: judged by NeoForge as before
                }
            }
            out.removeIf(d -> own.contains(d.id()));
            return out;
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    /** The mod ids a mods.toml declares (lower case). */
    static Set<String> modIds(String toml) {
        Set<String> out = new HashSet<>();
        for (ModsToml.Table t : ModsToml.parseTolerant(toml)) {
            if (t.name().equals("mods") && t.values().containsKey("modId")) out.add(t.values().get("modId").toLowerCase(Locale.ROOT));
        }
        return out;
    }

    private static List<RequiredDep> requiredDeps(String toml, boolean client) {
        List<RequiredDep> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ModsToml.Table t : ModsToml.parseTolerant(toml)) {
            if (!t.name().startsWith("dependencies") || !t.values().containsKey("modId")) continue;
            boolean mandatory = "true".equalsIgnoreCase(t.values().get("mandatory")) || "required".equalsIgnoreCase(t.values().get("type"));
            if (!mandatory) continue;
            String side = t.values().getOrDefault("side", "BOTH").toUpperCase(Locale.ROOT);
            if (side.equals("CLIENT") && !client || side.equals("SERVER") && client) continue;
            String id = t.values().get("modId").toLowerCase(Locale.ROOT);
            if (!BUILTIN_IDS.contains(id) && seen.add(id)) {
                out.add(new RequiredDep(id, t.values().getOrDefault("versionRange", "")));
            }
        }
        return out;
    }
}
