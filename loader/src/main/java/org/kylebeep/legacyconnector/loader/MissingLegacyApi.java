package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;

/**
 * A legacy add-on whose required mod is installed only as a native 1.21.1 mod of the same id, while the add-on is compiled against classes the
 * legacy build of that mod has and the native one lacks (a 1.12.2 backport with its own package). The id check alone calls that dependency
 * satisfied, and the add-on then fails on a missing class.
 */
final class MissingLegacyApi {
    private MissingLegacyApi() {}

    /**
     * @param legacyIds what legacy jars, bridges and API libraries provide (lower case)
     * @param nativeIds the native mods' ids
     * @param jars      every jar whose classes are there at run time
     * @param shim      whether the layer itself has a class
     */
    static List<LegacyDependencies.Problem> check(List<LegacyJar> checked, Set<String> legacyIds, Set<String> nativeIds, Collection<Path> jars, Predicate<String> shim) {
        return check(checked, legacyIds, nativeIds, jars, shim, List.of());
    }

    /** As above; classes a provider takes from the user's copy of the legacy mod ({@link LegacyApiDonors}) count as present. */
    static List<LegacyDependencies.Problem> check(List<LegacyJar> checked, Set<String> legacyIds, Set<String> nativeIds, Collection<Path> jars, Predicate<String> shim,
            List<LegacyApiDonors.Donor> donors) {
        List<LegacyDependencies.Problem> out = new ArrayList<>();
        for (LegacyJar jar : checked) {
            if (jar.version == null || jar.version == LegacyVersion.V1_20_1) continue;
            for (LegacyModDecl mod : jar.mods) {
                for (LegacyDependencies.Dep dep : LegacyDependencies.parse(mod.dependencies)) {
                    String id = dep.id().toLowerCase(Locale.ROOT);
                    if (!dep.required() || dep.otherSide("CLIENT".equals(LegacyModLocator.side())) || legacyIds.contains(id) || !nativeIds.contains(id)) continue;
                    Set<String> missing = named(jar.existing(), id);
                    missing.removeIf(shim);
                    if (missing.isEmpty()) continue;
                    for (Path p : jars) removePresent(p, missing);
                    for (LegacyApiDonors.Donor d : donors) if (d.source() != null && d.legacyId().equalsIgnoreCase(dep.id())) removeDonated(d, missing);
                    if (missing.isEmpty()) continue;
                    String mc = LegacyDependencies.madeFor(jar).id(), example = missing.iterator().next();
                    String name = mod.name != null && !mod.name.isBlank() ? mod.name : mod.legacyId;
                    out.add(new LegacyDependencies.Problem(mod, new LegacyDependencies.Dep(dep.kind(), "the " + mc + " version of " + dep.id(), dep.range()),
                            name + " requires the Minecraft " + mc + " version of " + dep.id() + ": the installed 1.21.1 one does not have its classes ("
                                    + missing.size() + " missing, such as " + example.replace('/', '.') + "). Put the " + mc + " jar into mods/" + mc + "/", true));
                }
            }
        }
        return out;
    }

    /** A library that 1.12.2 mods are built on whose classes the layer only stubs: package, mod id, name. */
    private record Library(String root, String id, String name) {}

    private static final List<Library> STUBBED = List.of(new Library("codechicken/lib/", "codechickenlib", "CodeChicken Lib"));

    /** From this share of its classes on, a mod is built on a library rather than having an integration for it (measured: 5 to 70 % and below 3 %). */
    private static final double BUILT_ON = 0.05;

    /**
     * Mods of the 1.12.2 family built on a library that is not installed and that they do not declare: the declared ones are reported and not run, these
     * run against stubs that do nothing, so a line has to name what is missing.
     *
     * @param legacyIds what legacy jars and API libraries provide (lower case)
     */
    static List<LegacyDependencies.Problem> undeclared(List<LegacyJar> checked, Set<String> legacyIds) {
        List<Library> absent = STUBBED.stream().filter(l -> !legacyIds.contains(l.id())).toList();
        if (absent.isEmpty()) return List.of();
        // every class of every such jar is read: side by side, a big pack has hundreds of them
        return checked.parallelStream().filter(j -> j.version == LegacyVersion.V1_12_2 && !j.mods.isEmpty())
                .flatMap(j -> absent.stream().map(l -> undeclared(j, l))).filter(java.util.Objects::nonNull).toList();
    }

    private static LegacyDependencies.Problem undeclared(LegacyJar jar, Library lib) {
        if (jar.mods.stream().flatMap(m -> LegacyDependencies.parse(m.dependencies).stream()).anyMatch(d -> d.required() && d.id().equalsIgnoreCase(lib.id()))) return null;
        int[] share = users(jar.existing(), lib.root());
        if (share[0] == 0 || share[0] < share[1] * BUILT_ON) return null;
        LegacyModDecl mod = jar.mods.get(0);
        String mc = (jar.sourceVersion != null ? jar.sourceVersion : jar.version).id();
        String name = mod.name != null && !mod.name.isBlank() ? mod.name : mod.legacyId;
        return new LegacyDependencies.Problem(mod, new LegacyDependencies.Dep("after", lib.id(), ""),
                name + " is built on " + lib.name() + " (" + share[0] + " of its " + share[1] + " classes use it), which is not installed: put "
                        + lib.name() + " for Minecraft " + mc + " into mods/" + mc + "/. Without it those parts do nothing or fail", false);
    }

    /** How many of the jar's classes name a class below {@code root}, and how many it has; none when it holds that package itself. */
    static int[] users(Path jar, String root) {
        int users = 0, all = 0;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry e : zip.stream().filter(n -> n.getName().endsWith(".class")).toList()) {
                if (e.getName().startsWith(root)) return new int[] {0, 0};
                all++;
                try (InputStream in = zip.getInputStream(e)) {
                    ClassReader r = new ClassReader(in.readAllBytes());
                    char[] buf = new char[r.getMaxStringLength()];
                    for (int i = 1; i < r.getItemCount(); i++) {
                        int at = r.getItem(i);
                        if (at == 0 || r.readByte(at - 1) != 7) continue; // CONSTANT_Class
                        String n = r.readUTF8(at, buf);
                        if (n == null || !n.startsWith(root)) continue;
                        users++;
                        break;
                    }
                } catch (RuntimeException bad) {
                    // a class file ASM cannot read: the translator reports it
                }
            }
        } catch (IOException e) {
            return new int[] {0, 0};
        }
        return new int[] {users, all};
    }

    /** The classes the jar uses but does not hold whose package names the mod ({@code com/x/<id>legacy/...}). */
    static Set<String> named(Path jar, String id) {
        String want = plain(id);
        return used(jar, n -> {
            int slash = n.lastIndexOf('/');
            return slash > 0 && plain(n.substring(0, slash)).contains(want);
        });
    }

    /** The classes of the library's jar that the other jar uses and does not hold itself, whatever their package is called. */
    static Set<String> ofLibrary(Path jar, Path library) {
        Set<String> held = new HashSet<>();
        try (ZipFile zip = new ZipFile(library.toFile())) {
            zip.stream().map(ZipEntry::getName).filter(n -> n.endsWith(".class")).forEach(n -> held.add(n.substring(0, n.length() - 6)));
        } catch (IOException e) {
            return new TreeSet<>();
        }
        return used(jar, held::contains);
    }

    private static Set<String> used(Path jar, Predicate<String> wanted) {
        Set<String> used = new TreeSet<>(), own = new HashSet<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry e : zip.stream().filter(n -> n.getName().endsWith(".class")).toList()) {
                own.add(e.getName().substring(0, e.getName().length() - 6));
                try (InputStream in = zip.getInputStream(e)) {
                    ClassReader r = new ClassReader(in.readAllBytes());
                    char[] buf = new char[r.getMaxStringLength()];
                    for (int i = 1; i < r.getItemCount(); i++) {
                        int at = r.getItem(i);
                        if (at == 0 || r.readByte(at - 1) != 7) continue; // CONSTANT_Class
                        String n = r.readUTF8(at, buf);
                        if (n != null && !n.startsWith("[") && wanted.test(n)) used.add(n);
                    }
                } catch (RuntimeException bad) {
                    // a class file ASM cannot read: the translator reports it
                }
            }
        } catch (IOException e) {
            return new TreeSet<>();
        }
        used.removeAll(own);
        return used;
    }

    private static void removeDonated(LegacyApiDonors.Donor donor, Set<String> classes) {
        try (ZipFile zip = new ZipFile(donor.source().path.toFile())) {
            classes.removeIf(c -> LegacyApiDonors.matches(donor.patterns(), c + ".class") && zip.getEntry(c + ".class") != null);
        } catch (IOException e) {
            // unreadable: the translator reports it
        }
    }

    private static void removePresent(Path jar, Set<String> classes) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            classes.removeIf(c -> zip.getEntry(c + ".class") != null);
        } catch (IOException e) {
            // unreadable: FML reports it
        }
    }

    private static String plain(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/]", "");
    }
}
