package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;

/**
 * Mods that bring features of newer Minecraft versions to an old one, all of which Minecraft 1.21.1 has itself ({@code backport-mods.tsv}). They are left
 * out like the engine mods ({@link LibraryBridges#obsoleteReason}): for every other mod they are not installed. The differences: a jar is matched by the mod
 * ids it declares AND by the mod version (another version may bring something the game lacks, so it loads, with a note), the pack can load them
 * ({@link #KEY}), and a mod that requires one and uses its classes is not started, with a message that names the switch.
 */
public final class BackportMods {
    /** {@code true} loads all of them, a comma separated list of legacy mod ids those; {@code false} (default) none. */
    public static final String KEY = "mods.loadBackports";
    private static final String CONFIG = "config/legacyconnector.properties";

    /** One row: {@code checked} are the mod versions (lower case) compared with Minecraft 1.21.1, {@code content} says what the mod
     * brings, {@code own} what of it the game does not have (empty: nothing). */
    public record Row(String id, Set<String> versions, List<String> names, Set<String> checked, String content, String own) {}

    private static final Map<String, Row> ROWS = load();
    private static volatile boolean loadAll;
    private static volatile Set<String> loadIds = Set.of();

    private BackportMods() {}

    private static Map<String, Row> load() {
        Map<String, Row> out = new LinkedHashMap<>();
        try (java.io.InputStream in = BackportMods.class.getResourceAsStream("/legacyconnector/backport-mods.tsv")) {
            if (in == null) throw new IllegalStateException("backport-mods.tsv is missing from the loader");
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] c = line.split("\t", -1);
                if (c.length < 5) throw new IllegalStateException("backport-mods.tsv: " + line);
                String id = lower(c[0]);
                out.put(id, new Row(id, Set.of(c[1].trim().split(",")), c[2].isBlank() ? List.of() : List.of(c[2].split("\\|")),
                        Set.of(lower(c[3]).split(",")), c[4].trim(), c.length > 5 ? c[5].trim() : ""));
            }
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return Collections.unmodifiableMap(out);
    }

    /** The table (lower-case mod id to row). */
    public static Map<String, Row> table() {
        return ROWS;
    }

    /** Reads {@link #KEY} (called when the config is read at startup). */
    static void configure(Properties config) {
        String prop = LoaderFlags.LOAD_BACKPORTS.get();
        String value = lower(prop != null && !prop.isBlank() ? prop : config.getProperty(KEY, "false"));
        loadAll = value.equals("true");
        Set<String> ids = new HashSet<>();
        if (!loadAll && !value.equals("false")) for (String id : value.split(",")) if (!id.isBlank()) ids.add(id.trim());
        loadIds = Set.copyOf(ids);
    }

    private static boolean wanted(String id) {
        return loadAll || loadIds.contains(lower(id));
    }

    /** The row for a mod of this jar whatever its version, or null (another mod, another Minecraft version). */
    private static Row row(LegacyModDecl mod, LegacyJar jar) {
        Row r = mod.legacyId == null ? null : ROWS.get(lower(mod.legacyId));
        if (r == null) return null;
        // a source version (1.18.2, 1.8.9) names the jar better than the version that hosts it
        LegacyVersion mc = jar.sourceVersion != null ? jar.sourceVersion : jar.version;
        return mc != null && r.versions().contains(mc.id()) ? r : null;
    }

    private static boolean compared(LegacyModDecl mod, Row row, LegacyJar jar) {
        String version = version(mod, jar);
        return version != null && row.checked().contains(lower(version));
    }

    /** The version the mod declares; Forge's {@code ${file.jarVersion}} is the {@code Implementation-Version} of the jar's manifest. */
    static String version(LegacyModDecl mod, LegacyJar jar) {
        if (!"${file.jarVersion}".equals(mod.version)) return mod.version;
        try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
            ZipEntry manifest = zip.getEntry("META-INF/MANIFEST.MF");
            if (manifest == null) return null;
            try (var in = zip.getInputStream(manifest)) {
                return new java.util.jar.Manifest(in).getMainAttributes().getValue("Implementation-Version");
            }
        } catch (IOException unreadable) {
            return null; // not known, so not compared: it loads
        }
    }

    /** Why the jar is not loaded: every mod in it is a compared back-port and the pack did not ask for one of them; else null. */
    static String reason(LegacyJar jar) {
        Row first = null;
        for (LegacyModDecl mod : jar.mods) {
            Row r = row(mod, jar);
            if (r == null || !compared(mod, r, jar) || wanted(mod.legacyId)) return null;
            if (first == null) first = r;
        }
        return first == null ? null : "back-port of features Minecraft 1.21.1 has (" + first.content() + ")"
                + (first.own().isEmpty() ? "" : "; its own content that goes with it: " + first.own()) + "; " + KEY + " = " + first.id() + " in " + CONFIG
                + " loads it";
    }

    /** The report line for a listed mod that loads because this version of it was never compared with Minecraft 1.21.1, or null. */
    static String uncheckedNote(LegacyJar jar) {
        for (LegacyModDecl mod : jar.mods) {
            Row r = row(mod, jar);
            if (r != null && !compared(mod, r, jar) && !wanted(mod.legacyId)) {
                return "back-port mod (" + r.content() + ") whose version " + version(mod, jar) + " has not been compared with Minecraft 1.21.1: it loads, and its"
                        + " content may double the game's; mods.skip = " + r.id() + " in " + CONFIG + " leaves it out";
            }
        }
        return null;
    }

    /** What to do about a missing mod that is on the list and would not load by itself, or null. */
    static String hint(String id) {
        Row r = ROWS.get(lower(id));
        return r == null || wanted(id) ? null : "Not loaded by default, Minecraft 1.21.1 has its features. Set " + KEY + " = " + r.id() + " in " + CONFIG;
    }

    /**
     * The mods of {@code checked} that declare a left-out back-port of {@code all} as required and use its classes. A declared requirement alone counts as
     * met: the features are there.
     */
    static List<LegacyDependencies.Problem> requirements(List<LegacyJar> checked, List<LegacyJar> all, boolean client) {
        Map<String, LegacyJar> out = new LinkedHashMap<>();
        for (LegacyJar j : all) if (reason(j) != null) for (LegacyModDecl m : j.mods) out.put(lower(m.legacyId), j);
        List<LegacyDependencies.Problem> problems = new ArrayList<>();
        if (out.isEmpty()) return problems;
        for (LegacyJar jar : checked) {
            for (LegacyModDecl mod : jar.mods) {
                for (LegacyDependencies.Dep dep : LegacyDependencies.parse(mod.dependencies)) {
                    LegacyJar left = out.get(lower(LibraryBridges.alias(dep.id())));
                    if (left == null || !dep.required() || dep.otherSide(client)) continue;
                    if (!uses(jar.existing(), left.existing())) continue;
                    problems.add(new LegacyDependencies.Problem(mod, dep, (mod.name != null && !mod.name.isBlank() ? mod.name : mod.legacyId) + " requires "
                            + dep.id() + " and uses its code, but that mod is not loaded because Minecraft 1.21.1 has its features; " + KEY + " = "
                            + lower(dep.id()) + " in " + CONFIG + " loads it", true));
                }
            }
        }
        return problems;
    }

    /** Whether a class of {@code user} names a class that {@code owner} holds and {@code user} does not (a copy of its API is the mod's own). */
    static boolean uses(Path user, Path owner) {
        try (ZipFile from = new ZipFile(user.toFile()); ZipFile to = new ZipFile(owner.toFile())) {
            for (ZipEntry e : from.stream().filter(n -> n.getName().endsWith(".class")).toList()) {
                byte[] bytes;
                try (var in = from.getInputStream(e)) {
                    bytes = in.readAllBytes();
                }
                try {
                    for (String name : classNames(new ClassReader(bytes))) {
                        if (to.getEntry(name + ".class") != null && from.getEntry(name + ".class") == null) return true;
                    }
                } catch (RuntimeException unreadable) {
                    // a class file ASM cannot read: the translator reports it
                }
            }
        } catch (IOException unreadable) {
            return true; // not readable, so not known to do without it
        }
        return false;
    }

    /** The class entries of the constant pool (internal names, array types as their element). */
    private static List<String> classNames(ClassReader reader) {
        List<String> out = new ArrayList<>();
        char[] buffer = new char[reader.getMaxStringLength()];
        for (int i = 1; i < reader.getItemCount(); i++) {
            int at = reader.getItem(i);
            if (at == 0 || reader.readByte(at - 1) != 7) continue; // 7: CONSTANT_Class; an item's offset is behind its tag
            String name = reader.readUTF8(at, buffer);
            if (name == null) continue;
            if (name.startsWith("[")) {
                int l = name.indexOf('L');
                if (l < 0 || !name.endsWith(";")) continue;
                name = name.substring(l + 1, name.length() - 1);
            }
            out.add(name);
        }
        return out;
    }

    private static String lower(String s) {
        return s.trim().toLowerCase(Locale.ROOT);
    }
}
