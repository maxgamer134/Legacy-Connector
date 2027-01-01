package org.kylebeep.legacyconnector.loader.tools;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Stream;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyJarInspector;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.LibraryState1201;
import org.kylebeep.legacyconnector.loader.NativeLibraries1201;
import org.kylebeep.legacyconnector.loader.SideBySidePlanner;
import org.kylebeep.legacyconnector.loader.transform.LibraryApiCheck1201;
import org.kylebeep.legacyconnector.loader.transform.NativeClasses1201;

/**
 * usage: LibraryFallbackSurvey1201 &lt;dir of 1.20.1 jars&gt; &lt;dir of native 1.21.1 jars&gt; : the automatic side-by-side fallback over a whole folder, the
 * way a pack with those native libraries would see it. Prints per library of {@code libraries.tsv} present in both folders the detector's verdict, and the
 * planner's decision with its reason (the dependents whose references the native build lacks). Offline; nothing is translated or loaded.
 */
public final class LibraryFallbackSurvey1201 {
    private LibraryFallbackSurvey1201() {}

    public static void main(String[] args) throws IOException {
        Path legacyDir = Path.of(args[0]);
        Path nativeDir = Path.of(args[1]);
        List<Path> natives = jars(nativeDir);
        NativeClasses1201.setJars(natives);
        Set<String> modernIds = new java.util.TreeSet<>();
        for (Path n : natives) modernIds.addAll(modIds(n));
        List<LegacyJar> legacy = new ArrayList<>();
        for (Path p : jars(legacyDir)) {
            LegacyJar j = LegacyJarInspector.inspect(p);
            if (j != null && j.version == LegacyVersion.V1_20_1 && !j.mods.isEmpty()) legacy.add(j);
        }
        Map<String, NativeLibraries1201.Library> table = NativeLibraries1201.table();
        System.out.println("# " + legacy.size() + " 1.20.1 jars, " + natives.size() + " native jars, native mod ids " + modernIds);
        Map<LegacyJar, String> libs = new LinkedHashMap<>();
        for (LegacyJar j : legacy) {
            for (LegacyModDecl m : j.mods) {
                NativeLibraries1201.Library lib = table.get(m.legacyId);
                if (lib != null && modernIds.contains(lib.modId())) libs.put(j, lib.modId());
            }
        }
        for (var e : libs.entrySet()) {
            LibraryState1201.State st = LibraryState1201.classify(e.getKey().existing());
            System.out.println("LIB\t" + e.getValue() + "\t" + e.getKey().fileName() + "\t" + table.get(e.getValue()).state() + "\t"
                    + (st.codeOnly() ? "codeOnly" : "stateful") + "\t" + String.join(" | ", st.evidence()));
        }
        // the link check alone, for every dependent of every library (whatever the detector says): its misses are what the fallback acts on
        for (var e : libs.entrySet()) {
            Set<String> classes = classesOf(e.getKey().existing());
            for (LegacyJar dep : legacy) {
                if (dep == e.getKey() || !dependsOn(dep, e.getValue())) continue;
                Set<String> un = LibraryApiCheck1201.unresolved(dep.existing(), (dep.sourceVersion == null ? dep.version : dep.sourceVersion).id(), classes::contains);
                System.out.println("API\t" + e.getValue() + "\t" + dep.fileName() + "\t" + un.size() + "\t" + String.join(" | ", un));
            }
        }
        SideBySidePlanner.Result r = SideBySidePlanner.plan(legacy, modernIds, new Properties(), List.of());
        for (var e : r.notes().entrySet()) {
            for (String line : e.getValue().split("\n")) if (!line.isBlank()) System.out.println("NOTE\t" + e.getKey().fileName() + "\t" + line.strip());
        }
    }

    private static Set<String> classesOf(Path jar) throws IOException {
        Set<String> out = new java.util.HashSet<>();
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(jar.toFile())) {
            for (var en = z.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (n.endsWith(".class") && !n.startsWith("META-INF/")) out.add(n.substring(0, n.length() - 6));
            }
        }
        return out;
    }

    /** Whether the jar's mods.toml lists the mod id as a dependency (any side, mandatory or not). */
    private static boolean dependsOn(LegacyJar jar, String modId) {
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(jar.existing().toFile())) {
            var e = z.getEntry("META-INF/mods.toml");
            if (e == null) return false;
            String toml = new String(z.getInputStream(e).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            return org.kylebeep.legacyconnector.loader.ModsToml.dependencyIds(toml).contains(modId);
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }

    private static List<Path> jars(Path dir) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().endsWith(".jar")).sorted().toList();
        }
    }

    /** The mod ids a native jar declares (neoforge.mods.toml), lower case. */
    private static Set<String> modIds(Path jar) {
        Set<String> out = new java.util.HashSet<>();
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(jar.toFile())) {
            var e = z.getEntry("META-INF/neoforge.mods.toml");
            if (e == null) return out;
            String toml = new String(z.getInputStream(e).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            for (String id : org.kylebeep.legacyconnector.loader.ModsToml.modIds(toml)) out.add(id.toLowerCase(java.util.Locale.ROOT));
        } catch (IOException | RuntimeException ignored) {
            // unreadable: no ids
        }
        return out;
    }
}
