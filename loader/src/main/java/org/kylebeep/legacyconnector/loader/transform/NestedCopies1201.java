package org.kylebeep.legacyconnector.loader.transform;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyJarInspector;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.LibraryBridges;
import org.kylebeep.legacyconnector.loader.SideBySide;

/**
 * A Forge 1.20.1 mod that carries a library in its jar-in-jar ({@code META-INF/jarjar/}) whose newer native 1.21.1 build another mod of the pack also
 * carries or installs: FML loads only one copy per mod id, the native one, and the translator normally drops the nested 1.20.1 copy. When the enclosing
 * mod references classes of its copy that the native build no longer has (judged by class references, {@link LibraryApiCheck1201}, never by mod name),
 * dropping it leaves those references unresolved and the mod fails to construct. Such a copy is hosted side by side instead: its packages are relocated
 * under {@link SideBySide#prefix}, its mod id becomes {@link SideBySide#newIdFor}, and the enclosing mod's references point at the relocated copy, the
 * same way the side-by-side planner hosts a top-level library jar ({@code SideBySidePlanner.codeOnlyFallback}).
 */
public final class NestedCopies1201 {
    private NestedCopies1201() {}

    /** A nested copy to host side by side: its mod ids, its package roots and one reference the native build lacks (for the report). */
    public record Decision(List<String> modIds, Set<String> roots, String example) {}

    /** Whether a jar entry is a jar-in-jar archive. */
    public static boolean nestedJarPath(String path) {
        return path.endsWith(".jar") && (path.startsWith("META-INF/jarjar/") || path.startsWith("META-INF/jars/"));
    }

    /**
     * @param enclosing the jar on disk that carries the nested jar
     * @param source    the Minecraft version the enclosing jar was made for
     * @param nested    the nested jar's bytes
     * @return the decision, or null when the copy is not hosted side by side (not a 1.20.1 mod, no native build of all its mod ids, or every reference of
     *         the enclosing jar into it links against the native build)
     */
    public static Decision decide(Path enclosing, String source, byte[] nested) {
        Path tmp = null;
        try {
            tmp = Files.createTempFile("lc1201-nested-copy-", ".jar");
            Files.write(tmp, nested);
            LegacyJar jar = LegacyJarInspector.inspectNested(tmp);
            if (jar == null || jar.version != LegacyVersion.V1_20_1 || jar.mods.isEmpty()) return null;
            Set<String> installed = LibraryBridges.installedModernIds();
            List<String> ids = new ArrayList<>();
            for (LegacyModDecl m : jar.mods) {
                String id = m.modernId();
                String key = id.toLowerCase(Locale.ROOT);
                boolean has = installed.contains(key);
                // the per-jar translation cache follows this answer (as Forge1201Transformer.providedNatively records it)
                if (TranslationDeps.active()) TranslationDeps.record("native-modid", key, () -> String.valueOf(has));
                if (!has) return null;
                ids.add(id);
            }
            Set<String> classes = new HashSet<>();
            Set<String> packages = new TreeSet<>();
            try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(nested))) {
                for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                    String n = e.getName();
                    if (!n.endsWith(".class") || n.startsWith("META-INF/")) continue;
                    String internal = n.substring(0, n.length() - 6);
                    classes.add(internal);
                    int slash = internal.lastIndexOf('/');
                    if (slash > 0) packages.add(internal.substring(0, slash));
                }
            }
            Set<String> roots = SideBySide.rootsOf(packages);
            if (classes.isEmpty() || roots.isEmpty()) return null;
            Set<String> referenced = new TreeSet<>();
            Set<String> unresolved = new TreeSet<>(LibraryApiCheck1201.unresolved(enclosing, source, o -> {
                if (!classes.contains(o)) return false;
                referenced.add(o);
                return true;
            }));
            // the link check judges a class only inside the native build's own packages; a build that moved its packages (Infiniverse 2:
            // net/commoble/infiniverse/, 1.x: commoble/infiniverse/) has none of the copy's classes, and dropping the copy leaves them unresolved
            Mc1201Tables t = Mc1201Tables.forSource(source);
            for (String c : referenced) {
                String cls = t.classes.getOrDefault(c, c);
                if (!cls.startsWith("org/kylebeep/legacyconnector/") && !Boolean.TRUE.equals(NativeClasses1201.presence(cls))) unresolved.add("class " + c);
            }
            if (unresolved.isEmpty()) return null;
            return new Decision(List.copyOf(ids), roots, unresolved.iterator().next());
        } catch (IOException | RuntimeException e) {
            return null;
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {
                    // a temp file
                }
            }
        }
    }
}
