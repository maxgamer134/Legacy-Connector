package org.kylebeep.legacyconnector.loader.fabric;

import com.google.gson.JsonElement;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.Attributes;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import org.kylebeep.legacyconnector.loader.ArchiveBudget;

/**
 * What a player has to install or replace, said before Sinytra Connector runs ({@code library-hints.tsv}): a jar made for a newer Fabric Loader than Connector
 * has, and a library a mod uses without naming it, because another mod used to bring it.
 */
final class FabricLibraryHints {
    private static final int MAX_DEPTH = 3;

    /**
     * A library known by its package. {@code id}: how the ids of its modules begin. {@code entry}: many mods use it only when it is there, so it counts as
     * needed only when the mod's entry point names it and no class asks for the id.
     */
    record Library(String prefix, String id, String name, boolean entry) {}

    /** Prefixes of the known libraries a jar has classes of, and those its classes name; the jars nested in it count. */
    record Found(Set<String> has, Set<String> names) {}

    static final List<Library> PACKAGES = new ArrayList<>();
    private static final Map<String, String> OLDER = new HashMap<>();

    static {
        try (InputStream in = FabricLibraryHints.class.getClassLoader().getResourceAsStream("legacyconnector/fabric/library-hints.tsv")) {
            if (in == null) throw new IllegalStateException("library-hints.tsv is missing");
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] p = l.split("\t");
                if (p[0].equals("package") || p[0].equals("entry")) PACKAGES.add(new Library(p[1], p[2], p[3], p[0].equals("entry")));
                else OLDER.put(p[1], p[2]);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private FabricLibraryHints() {}

    /** The version of Fabric Loader that Connector stands in for, or null when none of the jars is Connector or it does not say. */
    static String connectorLoader(List<Path> jars) {
        for (Path jar : jars) {
            Attributes a = manifest(jar);
            if ("org.sinytra.connector".equals(a.getValue("Automatic-Module-Name"))) return a.getValue("Fabric-Loader-Version");
        }
        return null;
    }

    /** Why Connector cannot load the jar whatever else is installed, or null. */
    static String tooNew(Path jar, FabricMetadata meta, String loader) {
        String names = manifest(jar).getValue("Fabric-Mapping-Namespace");
        JsonElement wants = meta.json.has("depends") && meta.json.get("depends").isJsonObject() ? meta.json.getAsJsonObject("depends").get("fabricloader") : null;
        String why;
        if (loader != null && wants != null && !FabricVersions.admits(wants, loader)) {
            String range = wants.isJsonPrimitive() ? wants.getAsString() : wants.toString();
            why = "needs Fabric Loader " + range + ", and Sinytra Connector stands in for " + loader;
        } else if (names != null && !names.strip().equalsIgnoreCase("intermediary")) why = "is made for a newer Minecraft, whose names (" + names.strip() + ") Sinytra Connector does not read";
        else return null;
        String older = OLDER.get(meta.id());
        return meta.name() + " " + meta.version() + " " + why + ": install " + (older != null ? "version " + older : "an older version") + " of it";
    }

    /** The known libraries the mod uses, does not carry and does not name as optional. */
    static Set<String> uses(Path jar, FabricMetadata meta) {
        Found found = scan(jar, true);
        Set<String> out = new TreeSet<>(found.names);
        out.removeAll(found.has);
        for (Library l : PACKAGES) if (optional(meta, l) || l.entry && out.contains(l.prefix) && !entryPointNeeds(jar, meta, l)) out.remove(l.prefix);
        if (!out.isEmpty()) {
            Code code = Code.of(jar);
            Set<String> entries = entryPoints(meta);
            for (Library l : PACKAGES) if (!l.entry && out.contains(l.prefix) && code.guarded(l, entries)) out.remove(l.prefix);
        }
        return out;
    }

    /** A package of a mod's code for another mod: loaded only where that mod is. */
    private static final java.util.regex.Pattern COMPAT = java.util.regex.Pattern.compile("(^|/)(compat|compatibility|integration|integrations)/");

    /**
     * The classes of a jar and its nested jars (by outer class, inner classes with it) and the packages of its mixins that may fail on their own, to tell
     * a library a mod cannot run without from one it only uses when it is there.
     */
    private record Code(Map<String, StringBuilder> classes, Set<String> softMixins) {
        static Code of(Path jar) {
            Code out = new Code(new HashMap<>(), new TreeSet<>());
            ArchiveBudget budget = ArchiveBudget.inMemory();
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                for (var en = zip.entries(); en.hasMoreElements(); ) {
                    ZipEntry e = en.nextElement();
                    if (!wanted(e.getName(), true) && !e.getName().endsWith(".json")) continue;
                    try (InputStream in = zip.getInputStream(e)) {
                        out.read(e.getName(), in, 1, budget);
                    }
                }
            } catch (IOException | RuntimeException e) {
                // the jar's own reader reports it
            }
            return out;
        }

        private void read(String name, InputStream in, int depth, ArchiveBudget budget) throws IOException {
            if (name.endsWith(".class")) {
                String outer = name.substring(0, name.length() - ".class".length()).replaceFirst("\\$[^/]*$", "");
                classes.computeIfAbsent(outer, k -> new StringBuilder()).append(new String(budget.read(in), StandardCharsets.ISO_8859_1));
            } else if (name.endsWith(".json")) {
                if (name.contains("mixin")) softMixin(new String(budget.read(in), StandardCharsets.UTF_8));
            } else if (depth <= MAX_DEPTH) {
                try (ZipInputStream inner = new ZipInputStream(new ByteArrayInputStream(budget.read(in)))) {
                    for (ZipEntry e; (e = inner.getNextEntry()) != null; ) {
                        if (wanted(e.getName(), true) || e.getName().endsWith(".json")) read(e.getName(), inner, depth + 1, budget);
                    }
                }
            }
        }

        /** A mixin config with a plugin (which chooses what applies) or not required: its package. */
        private void softMixin(String json) {
            try {
                var root = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
                boolean soft = root.has("plugin") || root.has("required") && !root.get("required").getAsBoolean();
                if (soft && root.has("package")) softMixins.add(root.get("package").getAsString().replace('.', '/') + "/");
            } catch (RuntimeException e) {
                // not a mixin config
            }
        }

        /**
         * Whether every class that names the library is reached only when it is there: a compat package, a mixin that may fail, or a class whose every
         * user asks for the library's mod id (the text of an {@code isModLoaded} call). An entry point is reached by the loader itself.
         */
        boolean guarded(Library l, Set<String> entries) {
            String id = "\u0001" + (char) (l.id.length() >> 8) + (char) (l.id.length() & 255) + l.id;   // a CONSTANT_Utf8 of just this text
            boolean any = false;
            for (var e : classes.entrySet()) {
                if (e.getValue().indexOf(l.prefix) < 0) continue;
                any = true;
                String name = e.getKey();
                if (COMPAT.matcher(name).find() || softMixins.stream().anyMatch(name::startsWith)) continue;
                if (entries.contains(name + ".class")) return false;
                boolean used = false;
                for (var user : classes.entrySet()) {
                    if (user.getKey().equals(name) || user.getValue().indexOf(name) < 0) continue;
                    if (user.getValue().indexOf(id) < 0) return false;
                    used = true;
                }
                if (!used) return false;
            }
            return any;
        }
    }

    /** Whether an entry point of the mod names the library and no class of the jar has its id as a text (what {@code isModLoaded} is asked). */
    private static boolean entryPointNeeds(Path jar, FabricMetadata meta, Library l) {
        Set<String> entries = entryPoints(meta);
        String id = "\u0001" + (char) (l.id.length() >> 8) + (char) (l.id.length() & 255) + l.id;   // a CONSTANT_Utf8 of just this text
        ArchiveBudget budget = ArchiveBudget.inMemory();
        boolean named = false;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (!e.getName().endsWith(".class")) continue;
                try (InputStream in = zip.getInputStream(e)) {
                    String text = new String(budget.read(in), StandardCharsets.ISO_8859_1);
                    if (text.contains(id)) return false;
                    named |= entries.contains(e.getName()) && text.contains(l.prefix);
                }
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return named;
    }

    /** The class files of the mod's {@code main}, {@code client} and {@code server} entry points. */
    private static Set<String> entryPoints(FabricMetadata meta) {
        Set<String> out = new TreeSet<>();
        if (meta == null || !meta.json.has("entrypoints") || !meta.json.get("entrypoints").isJsonObject()) return out;
        for (String kind : List.of("main", "client", "server")) {
            JsonElement list = meta.json.getAsJsonObject("entrypoints").get(kind);
            if (list == null || !list.isJsonArray()) continue;
            for (JsonElement e : list.getAsJsonArray()) {
                if (e.isJsonObject()) e = e.getAsJsonObject().get("value");
                if (e != null && e.isJsonPrimitive()) out.add(e.getAsString().replaceFirst("::.*", "").replace('.', '/') + ".class");
            }
        }
        return out;
    }

    private static boolean optional(FabricMetadata meta, Library l) {
        for (String key : List.of("recommends", "suggests")) {
            if (meta != null && meta.json.has(key) && meta.json.get(key).isJsonObject()
                    && meta.json.getAsJsonObject(key).keySet().stream().anyMatch(id -> id.startsWith(l.id))) return true;
        }
        return false;
    }

    /** @param code whether the classes are read for the names they use */
    static Found scan(Path jar, boolean code) {
        Found out = new Found(new TreeSet<>(), new TreeSet<>());
        ArchiveBudget budget = ArchiveBudget.inMemory();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (!wanted(e.getName(), code)) {
                    has(e.getName(), out);
                    continue;
                }
                try (InputStream in = zip.getInputStream(e)) {
                    entry(e.getName(), in, code, 1, budget, out);
                }
            }
        } catch (IOException | RuntimeException e) {
            // the jar's own reader reports it
        }
        return out;
    }

    private static boolean wanted(String name, boolean code) {
        return name.endsWith(".jar") || code && name.endsWith(".class");
    }

    private static void has(String name, Found out) {
        if (name.endsWith(".class")) for (Library l : PACKAGES) if (name.startsWith(l.prefix)) out.has.add(l.prefix);
    }

    private static void entry(String name, InputStream in, boolean code, int depth, ArchiveBudget budget, Found out) throws IOException {
        has(name, out);
        if (name.endsWith(".class")) {
            String text = new String(budget.read(in), StandardCharsets.ISO_8859_1);
            for (Library l : PACKAGES) if (text.contains(l.prefix)) out.names.add(l.prefix);
        } else if (depth <= MAX_DEPTH) {
            try (ZipInputStream inner = new ZipInputStream(new ByteArrayInputStream(budget.read(in)))) {
                for (ZipEntry e; (e = inner.getNextEntry()) != null; ) {
                    if (wanted(e.getName(), code)) entry(e.getName(), inner, code, depth + 1, budget, out);
                    else has(e.getName(), out);
                }
            }
        }
    }

    /**
     * The jars that use a library no jar brings, with its name.
     *
     * @param jars   the lane's jars and their stamps
     * @param others the other installed jars
     * @param cache  keeps what each jar uses, by its stamp
     */
    static Map<Path, String> missing(Map<Path, String> jars, List<Path> others, Path cache) throws IOException {
        Map<String, String> known = new HashMap<>();
        if (Files.isRegularFile(cache)) for (String l : Files.readAllLines(cache)) {
            String[] p = l.split("\t", -1);
            if (p.length == 2) known.put(p[0], p[1]);
        }
        Map<Path, Set<String>> uses = new java.util.LinkedHashMap<>();
        Set<String> lines = new TreeSet<>();
        for (var e : jars.entrySet()) {
            String had = known.get(e.getValue());
            if (had == null) had = String.join(",", uses(e.getKey(), FabricMetadata.of(e.getKey())));
            lines.add(e.getValue() + "\t" + had);
            if (!had.isEmpty()) uses.put(e.getKey(), new TreeSet<>(List.of(had.split(","))));
        }
        Files.write(cache, lines);
        if (uses.isEmpty()) return Map.of();
        Set<String> has = new TreeSet<>();
        for (Path jar : jars.keySet()) has.addAll(scan(jar, false).has);
        for (Path jar : others) has.addAll(scan(jar, false).has);
        Map<Path, String> out = new java.util.LinkedHashMap<>();
        uses.forEach((jar, prefixes) -> {
            prefixes.removeAll(has);
            for (Library l : PACKAGES) if (prefixes.contains(l.prefix)) out.merge(jar, l.name, (a, b) -> a + " and " + b);
        });
        return out;
    }

    private static Attributes manifest(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry e = zip.getEntry("META-INF/MANIFEST.MF");
            if (e == null) return new Attributes();
            try (InputStream in = zip.getInputStream(e)) {
                return org.kylebeep.legacyconnector.loader.LenientManifest.read(ArchiveBudget.inMemory().read(in)).getMainAttributes();
            }
        } catch (IOException | RuntimeException e) {
            return new Attributes();
        }
    }
}
