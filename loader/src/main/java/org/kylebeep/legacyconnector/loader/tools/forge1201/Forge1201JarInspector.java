package org.kylebeep.legacyconnector.loader.tools.forge1201;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Detects Forge 1.20.1 (47.x) mods from META-INF/mods.toml and reads their dependency blocks (offline report tool).
 * Ported from a contributor's fork; the real jar detection lives in {@code LegacyJarInspector}.
 */
public final class Forge1201JarInspector {
    private Forge1201JarInspector() {}

    /**
     * Recognizes the narrow Forge 1.20.1 target family without sending it through the legacy 1.7/1.12
     * bytecode remapper. This is intentionally a detection-only path until the 1.20.1 API bridge exists.
     */
    public static Forge1201JarInfo inspectForge1201(Path path) throws IOException {
        try (ZipFile zip = new ZipFile(path.toFile())) {
            if (zip.getEntry("org/kylebeep/legacyconnector/loader/LegacyModLocator.class") != null
                    || zip.getEntry(org.kylebeep.legacyconnector.loader.Provenance.RESOURCE) != null
                    || zip.getEntry("META-INF/neoforge.mods.toml") != null
                    || zip.getEntry("fabric.mod.json") != null
                    || zip.getEntry("quilt.mod.json") != null) {
                return null;
            }

            ZipEntry entry = zip.getEntry("META-INF/mods.toml");
            if (entry == null) return null;
            String toml;
            try (InputStream in = zip.getInputStream(entry)) {
                toml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }

            return inspectForge1201Metadata(path, toml);
        }
    }

    /**
     * Parses a Forge metadata document already read from an archive. The caller is responsible for
     * checking loader-marker files (for example neoforge.mods.toml) before using this Forge-specific
     * recognizer. This overload allows bounded in-memory inspection of Jar-in-Jar archives.
     */
    public static Forge1201JarInfo inspectForge1201Metadata(Path path, String toml) {
        List<TomlSection> sections = parseTomlSections(toml);
        Map<String, String> root = sections.stream()
                .filter(section -> section.name().isEmpty())
                .map(TomlSection::values)
                .findFirst()
                .orElse(Map.of());
        String modLoader = root.get("modLoader");
        String loaderVersion = root.get("loaderVersion");
        if (!"javafml".equalsIgnoreCase(modLoader) || !allowsForge47(loaderVersion)) {
            return null;
        }

        String minecraftRange = dependencyRange(sections, "minecraft");
        String forgeRange = dependencyRange(sections, "forge");
        if (!hasRangeLowerBound(minecraftRange, "1.20.1")
                || !allowsForge47(forgeRange)) {
            return null;
        }

        List<Forge1201JarInfo.Mod> mods = readModMetadata(sections);
        if (mods.isEmpty()) return null;
        return new Forge1201JarInfo(path, modLoader, loaderVersion, minecraftRange, forgeRange, mods);
    }

    /**
     * Reads scalar mod declarations from either Forge or NeoForge mods.toml text.
     * Unsupported TOML constructs remain the caller's responsibility to disclose.
     */
    /** Reads mod and legacy mandatory-flag dependency metadata from Forge mods.toml. */
    public static List<Forge1201JarInfo.Mod> readModMetadata(String toml) {
        return readModMetadata(parseTomlSections(toml), false);
    }

    /** Reads mod and typed dependency metadata from NeoForge neoforge.mods.toml. */
    public static List<Forge1201JarInfo.Mod> readNeoForgeModMetadata(String toml) {
        return readModMetadata(parseTomlSections(toml), true);
    }

    private static List<Forge1201JarInfo.Mod> readModMetadata(List<TomlSection> sections) {
        return readModMetadata(sections, false);
    }

    private static List<Forge1201JarInfo.Mod> readModMetadata(
            List<TomlSection> sections, boolean neoForgeMetadata) {
        List<Forge1201JarInfo.Mod> mods = new ArrayList<>();
        for (TomlSection section : sections) {
            if (!section.name().equals("mods")) continue;
            String modId = section.values().get("modId");
            if (modId == null || !modId.matches("[a-z][a-z0-9_]{1,63}")) continue;
            mods.add(new Forge1201JarInfo.Mod(
                    modId,
                    section.values().getOrDefault("version", "unspecified"),
                    section.values().getOrDefault("displayName", modId),
                    dependenciesForMod(sections, modId, neoForgeMetadata)));
        }
        return List.copyOf(mods);
    }

    private static List<Forge1201JarInfo.Dependency> dependenciesForMod(
            List<TomlSection> sections, String ownerModId, boolean neoForgeMetadata) {
        List<Forge1201JarInfo.Dependency> dependencies = new ArrayList<>();
        String prefix = "dependencies.";
        for (TomlSection section : sections) {
            if (!section.name().startsWith(prefix)
                    || !section.name().substring(prefix.length()).equals(ownerModId)) {
                continue;
            }
            Map<String, String> values = section.values();
            String dependencyId = values.get("modId");
            if (dependencyId == null || dependencyId.isBlank()) continue;
            String declaredType = values.get("type");
            Forge1201JarInfo.DependencyType dependencyType;
            if (neoForgeMetadata && (declaredType == null || declaredType.isBlank())) {
                // NeoForge defaults to required; the legacy Forge mandatory key is not its dependency-type field.
                dependencyType = Forge1201JarInfo.DependencyType.REQUIRED;
            } else if (!neoForgeMetadata && (declaredType == null || declaredType.isBlank())) {
                dependencyType = "false".equalsIgnoreCase(values.getOrDefault("mandatory", "true"))
                        ? Forge1201JarInfo.DependencyType.OPTIONAL
                        : Forge1201JarInfo.DependencyType.REQUIRED;
            } else {
                try {
                    dependencyType = Forge1201JarInfo.DependencyType.valueOf(
                            declaredType.trim().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException exception) {
                    dependencyType = Forge1201JarInfo.DependencyType.UNKNOWN;
                }
            }
            dependencies.add(new Forge1201JarInfo.Dependency(
                    dependencyId,
                    values.getOrDefault("versionRange", "*"),
                    dependencyType,
                    values.getOrDefault("ordering", "NONE"),
                    values.getOrDefault("side", "BOTH")));
        }
        return List.copyOf(dependencies);
    }

    private static String dependencyRange(List<TomlSection> sections, String dependencyId) {
        for (TomlSection section : sections) {
            if (!section.name().startsWith("dependencies.")) continue;
            Map<String, String> values = section.values();
            if (!dependencyId.equalsIgnoreCase(values.get("modId"))) continue;
            if ("false".equalsIgnoreCase(values.get("mandatory"))) continue;
            String range = values.get("versionRange");
            if (range != null) return range;
        }
        return null;
    }

    private static boolean hasRangeLowerBound(String range, String expected) {
        return expected.equals(rangeLowerBound(range));
    }

    /**
     * A Forge or loader range that holds Forge 47: it starts there, or it starts lower and is open above ({@code [1,)}, what a multi-loader build
     * writes: Fragmentum 5.6). Which Minecraft version the jar is for is asked separately, by its own range.
     */
    private static boolean allowsForge47(String range) {
        String lowerBound = rangeLowerBound(range);
        if (lowerBound == null) return false;
        if (lowerBound.equals("47") || lowerBound.startsWith("47.")) return true;
        String value = range.trim();
        int comma = value.indexOf(',');
        if (comma < 0 || !value.substring(comma + 1).trim().matches("[)\\]]")) return false;
        var major = java.util.regex.Pattern.compile("^(\\d{1,4})(\\D.*)?$").matcher(lowerBound);
        return major.matches() && Integer.parseInt(major.group(1)) < 47;
    }

    private static String rangeLowerBound(String range) {
        if (range == null || range.isBlank()) return null;
        String value = range.trim();
        if (value.startsWith("[") || value.startsWith("(")) value = value.substring(1).trim();
        int comma = value.indexOf(',');
        if (comma >= 0) value = value.substring(0, comma).trim();
        else if (value.endsWith("]") || value.endsWith(")")) value = value.substring(0, value.length() - 1).trim();
        return value;
    }

    private record TomlSection(String name, Map<String, String> values) {}

    private static List<TomlSection> parseTomlSections(String toml) {
        return org.kylebeep.legacyconnector.loader.ModsToml.parse(toml).stream().map(t -> new TomlSection(t.name(), t.values())).toList();
    }
}
