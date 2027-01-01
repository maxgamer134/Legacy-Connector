package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * A translated mod whose required library is installed as its NeoForge 1.21.1 build, which lacks much of what the mod calls: the mod's classes then fail
 * one after the other in the game, and only a line of the report said why. The player and the server's operator are told which mod, which library and
 * which version to put in instead ({@link LegacyModLocator}, {@code warnings.nativeLibraries}).
 *
 * <p>Judged by the translator's own result (the {@code Soft link:} lines of the mod's link report, after every relinking and adapter), so a reference the
 * layer reconnects does not count.</p>
 */
final class LibraryMismatch {
    /** The runtime shows this file in chat ({@code EventBridge1710.showNotice}). */
    static final String NOTICE_FILE = "pending-library-notice.txt";
    /** From here on the library's core is missing, not a corner of it: a mod that lacks one or two members mostly works. */
    static final int CLASSES = 3, METHODS = 12;
    /** Parts of a library a mod can do without, on a server above all: screens, models and other mods' plugins. */
    private static final Set<String> OPTIONAL = Set.of("client", "gui", "screen", "screens", "render", "renderer", "rendering", "model", "models", "jei", "emi", "rei",
            "jade", "waila", "plugin", "plugins", "compat", "integration", "datagen");
    private static final String CLASS_LINE = "note: Soft link: class ", METHOD_LINE = "note: Soft link: method ";

    /** Installed native mods: id, display name, version and jar, and the ids each of them requires. */
    record NativeMod(String id, String name, String version, Path jar, Set<String> requires) {}

    /** @param legacyCopy file name of the library's old copy when the pack has it too (left out for the native build), else null */
    record Finding(String mod, String modVersion, String mcVersion, String library, String installed, String wanted, int classes, int methods, String legacyCopy,
            List<String> nativeUsers) {}

    private LibraryMismatch() {}

    /** Missing classes and methods of the library's core among the lines of a link report. */
    static int[] coreMisses(String report, Predicate<String> ofLibrary) {
        int classes = 0, methods = 0;
        for (String line : report.split("\n")) {
            String l = line.strip();
            boolean cls = l.startsWith(CLASS_LINE);
            if (!cls && !l.startsWith(METHOD_LINE)) continue;
            String name = l.substring((cls ? CLASS_LINE : METHOD_LINE).length());
            int end = cls ? name.indexOf(' ') : name.indexOf('(');
            if (end < 0) continue;
            name = name.substring(0, end);
            if (!cls) name = name.substring(0, Math.max(0, name.endsWith(".<init>") ? name.length() - 7 : name.lastIndexOf('.')));
            name = name.replace('.', '/');
            if (!ofLibrary.test(name) || optional(name)) continue;
            if (cls) classes++;
            else methods++;
        }
        return new int[] {classes, methods};
    }

    static boolean matters(int classes, int methods) {
        return classes >= CLASSES || methods >= METHODS;
    }

    static boolean optional(String internalName) {
        String[] parts = internalName.split("/");
        for (int i = 0; i < parts.length - 1; i++) if (OPTIONAL.contains(parts[i].toLowerCase(Locale.ROOT))) return true;
        return false;
    }

    /** The first two package segments of a jar's classes (three below a host such as {@code com/github}): a package the native build dropped counts too. */
    static Set<String> roots(Path jar) {
        Set<String> out = new TreeSet<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (n.endsWith(".class") && !n.startsWith("META-INF/")) out.add(root(n));
            }
        } catch (IOException | RuntimeException ignored) {
            // unreadable: FML reports it
        }
        out.remove("");
        return out;
    }

    static String root(String name) {
        String[] p = name.split("/");
        int n = name.startsWith("com/github/") || name.startsWith("io/github/") || name.startsWith("com/gitlab/") ? 3 : 2;
        return p.length <= n ? "" : String.join("/", List.of(p).subList(0, n)) + "/";
    }

    static Map<String, NativeMod> nativeMods(List<Path> jars) {
        Map<String, NativeMod> out = new TreeMap<>();
        for (Path jar : jars) {
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                ZipEntry e = zip.getEntry("META-INF/neoforge.mods.toml");
                if (e == null) continue;
                String toml = new String(zip.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8);
                Set<String> requires = new TreeSet<>();
                ModsToml.dependencies(toml, "CLIENT".equals(LegacyModLocator.side())).forEach((id, mandatory) -> {
                    if (mandatory) requires.add(id);
                });
                for (ModsToml.Table t : ModsToml.parse(toml)) {
                    if (!t.name().equals("mods") || t.values().get("modId") == null) continue;
                    String id = t.values().get("modId").toLowerCase(Locale.ROOT), version = t.values().getOrDefault("version", "");
                    if (version.isBlank() || version.contains("${")) {
                        ZipEntry mf = zip.getEntry("META-INF/MANIFEST.MF");
                        String v = mf == null ? null : new java.util.jar.Manifest(zip.getInputStream(mf)).getMainAttributes().getValue("Implementation-Version");
                        version = v == null ? "" : v;
                    }
                    String name = t.values().getOrDefault("displayName", "");
                    out.putIfAbsent(id, new NativeMod(id, name.isBlank() || name.contains("${") ? id : name, version, jar, requires));
                }
            } catch (IOException | RuntimeException ignored) {
                // unreadable: FML reports it
            }
        }
        return out;
    }

    /** What a mod's version range asks for, in words: {@code [1.11.113,)} is "1.11.113 or newer"; empty when the range says nothing. */
    static String wanted(String range) {
        if (range == null) return "";
        String r = range.strip();
        if (r.isEmpty() || r.equals("*") || r.contains("${")) return "";
        if (!r.startsWith("[") && !r.startsWith("(")) return r + " or newer"; // Maven: a bare version is the recommended one
        String[] ends = r.substring(1, r.length() - (r.endsWith("]") || r.endsWith(")") ? 1 : 0)).split(",", -1);
        String low = ends[0].strip(), high = ends[ends.length - 1].strip();
        if (r.indexOf('[', 1) > 0 || r.indexOf('(', 1) > 0) return r;
        if (ends.length == 1) return low;
        if (low.isEmpty()) return high.isEmpty() ? "" : r.endsWith("]") ? "up to " + high : "older than " + high;
        return high.isEmpty() ? low + " or newer" : low + (r.endsWith("]") ? " to " + high : " or newer, older than " + high);
    }

    /** The findings of one translated mod: about every mod it requires, a content mod it adds to as well as the libraries of the table. */
    static List<Finding> judge(LegacyJar jar, String report, List<LegacyJar> legacy, Map<String, NativeMod> natives) {
        List<Finding> out = new ArrayList<>();
        if (jar.version != LegacyVersion.V1_20_1 || jar.mods.isEmpty() || !report.contains("note: Soft link: ")) return out;
        for (var dep : NativeLibraries1201.dependencies(jar).entrySet()) {
            if (!dep.getValue()) continue; // an optional library: the mod was written to run without it
            NativeLibraries1201.Library lib = NativeLibraries1201.table().get(dep.getKey());
            NativeMod installed = natives.get(dep.getKey());
            if (installed == null || lib != null && lib.nativeOnly()) continue;
            Set<String> roots = roots(installed.jar());
            Set<String> own = classNames(jar.existing());
            int[] n = coreMisses(report, c -> roots.contains(root(c)) && !own.contains(c));
            if (!matters(n[0], n[1])) continue;
            String copy = null;
            for (LegacyJar j : legacy) for (LegacyModDecl m : j.mods) if (j.version == LegacyVersion.V1_20_1 && m.modernId().equals(dep.getKey())) copy = j.fileName();
            List<String> users = new ArrayList<>();
            for (NativeMod m : natives.values()) if (m.requires().contains(dep.getKey())) users.add(m.id());
            LegacyModDecl mod = jar.mods.get(0);
            out.add(new Finding(mod.name == null || mod.name.isBlank() ? mod.legacyId : mod.name, mod.version == null ? "" : mod.version,
                    (jar.sourceVersion == null ? jar.version : jar.sourceVersion).id(), lib == null ? installed.name() : lib.name(), installed.version(), wanted(range(jar, dep.getKey())), n[0], n[1], copy, users));
        }
        return out;
    }

    private static Set<String> classNames(Path jar) {
        Set<String> out = new java.util.HashSet<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (n.endsWith(".class")) out.add(n.substring(0, n.length() - 6));
            }
        } catch (IOException | RuntimeException ignored) {
            // unreadable: the translator reports it
        }
        return out;
    }

    private static String range(LegacyJar jar, String id) {
        try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
            ZipEntry e = zip.getEntry("META-INF/mods.toml");
            if (e == null) return null;
            for (ModsToml.Table t : ModsToml.parse(new String(zip.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8)))
                if (t.name().startsWith("dependencies") && id.equalsIgnoreCase(t.values().get("modId"))) return t.values().get("versionRange");
        } catch (IOException | RuntimeException ignored) {
            // no range named in the message then
        }
        return null;
    }

    /** One paragraph per mod and library, in plain words; null when there is nothing to say. */
    static String message(List<Finding> findings) {
        if (findings.isEmpty()) return null;
        StringBuilder sb = new StringBuilder("Legacy Connector: ").append(findings.size() == 1 ? "a mod does" : findings.size() + " mods do")
                .append(" not work with the version of a library that is installed.");
        for (Finding f : findings) sb.append("\n- ").append(text(f));
        return sb.append("\nShown once for this set of mods; warnings.nativeLibraries = false turns it off.").toString();
    }

    /** At most this many left-out mods are named; the report has all of them. */
    static final int LEFT_OUT_SHOWN = 10;

    /**
     * The mods that were left out and that no loading screen names, by file name with the reason; null when there are none. Told with
     * {@link #message}'s text (one notice, {@link #NOTICE_FILE}): the player otherwise finds a mod missing and the reason only in the log.
     */
    static String leftOut(Map<String, String> mods) {
        if (mods.isEmpty()) return null;
        StringBuilder sb = new StringBuilder("Legacy Connector: ").append(mods.size() == 1 ? "a mod was" : mods.size() + " mods were").append(" left out.");
        int shown = 0;
        for (var e : new TreeMap<>(mods).entrySet()) {
            if (shown++ == LEFT_OUT_SHOWN) break;
            String why = e.getValue().startsWith("not loaded: ") ? e.getValue().substring("not loaded: ".length()) : e.getValue();
            sb.append("\n- ").append(e.getKey()).append(": ").append(why);
        }
        if (mods.size() > LEFT_OUT_SHOWN) sb.append("\n- ").append(mods.size() - LEFT_OUT_SHOWN).append(" more, see logs/legacyconnector-report.txt");
        return sb.append("\nShown once for this set of mods; warnings.nativeLibraries = false turns it off.").toString();
    }

    static String text(Finding f) {
        String installed = f.library() + (f.installed().isEmpty() ? "" : " " + f.installed());
        String wanted = f.library() + " for Minecraft " + f.mcVersion() + (f.wanted().isEmpty() ? "" : " (" + f.wanted() + ")");
        StringBuilder sb = new StringBuilder(f.mod()).append(" (for Minecraft ").append(f.mcVersion()).append(") needs ").append(wanted).append(". Installed is ").append(installed)
                .append(" for 1.21.1, which lacks ").append(f.classes()).append(" classes and ").append(f.methods()).append(" methods the mod uses, so much of the mod will fail. ");
        if (f.legacyCopy() != null) sb.append("Both versions are in the mods folder and the one for 1.21.1 is used: remove it, and ").append(f.legacyCopy()).append(" is used instead.");
        else sb.append("Remove it and put ").append(wanted).append(" into the mods folder instead.");
        if (!f.nativeUsers().isEmpty()) sb.append(" But these mods need the one for 1.21.1: ").append(String.join(", ", f.nativeUsers())).append("; they cannot run together with ")
                .append(f.mod()).append('.');
        return sb.toString();
    }
}
