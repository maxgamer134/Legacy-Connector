package org.kylepitcock.legacyconnector.loader;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Minecraft 1.16.5 (Forge 36; 1.16.1 to 1.16.4 jars, Forge 32 to 35, are taken too) jars: recognised among the {@code mods.toml} jars the inspector takes
 * for the in-place Forge chain, and marked {@link LegacyJar#sourceVersion} = {@link LegacyVersion#V1_16_5}. The hosted version stays
 * {@link LegacyVersion#V1_20_1}; the marker makes the transformer rename the jar's MCP class names and {@code func_}/{@code field_} ids to Mojang's 1.16.5
 * names ({@code transform.Mcp1165Names}) and run forward stage A1 (1.16.5 to 1.17.1, tables in {@code legacyconnector/forward/1.16.5/}) in front of stages
 * A2, B, C and D. See docs/wiki/Legacy-1.16.5.md.
 *
 * <p>The inspector asks this class before {@link Mc1171Jars}. Switching it off ({@code versions.minecraft1165=false}) leaves such jars alone, as before:
 * the game then refuses them.</p>
 */
public final class Mc1165Jars {
    /** The folder {@code mods/1.16.5/} holds 1.16.5 jars only. */
    public static final String FOLDER = "1.16.5";
    public static final String CONFIG_KEY = "versions.minecraft1165";

    private static volatile boolean configured = true;

    private Mc1165Jars() {}

    /** Reads the toggle from the layer's config (next to the mods folder); called once per startup by the locator. */
    public static void configure(Properties config) {
        String v = config.getProperty(CONFIG_KEY);
        configured = v == null || v.isBlank() || !v.trim().equalsIgnoreCase("false");
    }

    /** THE question "is 1.16.5 handling on": the system property when set, else the config key; default true. */
    public static boolean enabled() {
        String prop = LoaderFlags.MC1165.get();
        if (prop != null && !prop.isBlank()) return Boolean.parseBoolean(prop.trim());
        return configured;
    }

    /**
     * Why a {@code mods.toml} jar is a Minecraft 1.16.x jar, or null. {@code mc} is the {@code minecraft} dependency range (null: none declared),
     * {@code forgeMajor} the lower bound of the Forge (or loader) range (-1: none).
     * <ol>
     *   <li>a {@code minecraft} range that contains a 1.16 version and no 1.17 or later one ({@code [1.16.5,1.17)}, {@code 1.16.5});</li>
     *   <li>Forge 37 or later, or a range that names only other versions: not 1.16;</li>
     *   <li>Forge 32 to 36 (the Forge of 1.16.1 to 1.16.5) with no range or a wide one, unless the classes use Mojang-named packages (1.17 and later);</li>
     *   <li>otherwise: classes that use MCP class names only 1.16 has ({@link #classEvidence}), then classes that use MCP names at all and no
     *       Mojang ones ({@link #mcpNames}: a {@code mods.toml} jar with MCP names is 1.13 to 1.16, never 1.17+; jars that declare Forge 28 to 31 or an
     *       open range such as {@code [1.16.1,)} are hosted as 1.16.5, the only one of them the layer has), or the file sitting in
     *       {@code mods/1.16.5/}.</li>
     * </ol>
     */
    static String evidence(ZipFile zip, Path path, String mc, int forgeMajor) throws IOException {
        if (!enabled()) return null;
        if (mc != null && mc.contains("${")) mc = null;
        boolean wide = mc == null || mc.isBlank() || mc.strip().equals("*");
        boolean has116 = !wide && names116(mc);
        boolean other = !wide && namesOther(mc);
        if (has116 && !other) return "mods.toml depends on minecraft " + mc.strip();
        if (forgeMajor >= 37) return null;
        if (other && !has116) return null;
        if (forgeMajor >= 32) {
            if (mojangApi(zip) != null) return null;
            return (wide ? "" : "mods.toml depends on minecraft " + mc.strip() + " and ") + "needs Forge " + forgeMajor + " (Minecraft 1.16)";
        }
        String classes = classEvidence(zip);
        if (classes != null) return classes;
        String mcp = mcpNames(zip);
        if (mcp != null) return "classes use MCP names (" + mcp.replace('/', '.') + "...), so the jar was built for Minecraft 1.16 or earlier";
        if (wide && forgeMajor < 0 && inFolder(path) && mojangApi(zip) == null) return "the file is in mods/" + FOLDER + "/";
        return null;
    }

    /** True when a Maven range contains a 1.16 version, or a bare version list names one. */
    static boolean names116(String mc) {
        for (int patch = 5; patch >= 0; patch--) if (LegacyJarInspector.rangeContains(mc, new int[] {1, 16, patch})) return true;
        if (mc.indexOf('[') >= 0 || mc.indexOf('(') >= 0) return false;
        for (String part : mc.split(",")) if (part.strip().matches("1\\.16(\\.[0-5])?")) return true;
        return false;
    }

    /** True when a range contains a version other than 1.16: 1.15.2 and older, or 1.17 and later. */
    static boolean namesOther(String mc) {
        for (int[] v : new int[][] {{1, 14, 4}, {1, 15, 2}, {1, 17, 1}, {1, 18, 2}, {1, 19, 2}, {1, 20, 1}}) if (LegacyJarInspector.rangeContains(mc, v)) return true;
        return false;
    }

    /** Mojang-named packages (1.17 and later): a jar that references one is not a 1.16 jar (Mojang's names arrived at run time with 1.17). */
    static final String[] MOJANG_PACKAGES = {
            "net/minecraft/world/level/", "net/minecraft/world/entity/", "net/minecraft/world/item/", "net/minecraft/network/chat/",
            "net/minecraft/client/gui/screens/", "net/minecraft/world/inventory/"};

    /**
     * MCP class names (the names Forge 1.16 mods run with) that only 1.16 has: 1.16 moved the vectors to {@code util.math.vector}, split
     * {@code AbstractBlock} out of {@code Block}, added {@code RegistryKey} and the formattable text components. 1.15 and older jars do not carry them,
     * 1.17 and later jars use Mojang's names.
     */
    static final String[] MCP_116 = {
            "net/minecraft/util/math/vector/Vector3d", "net/minecraft/util/math/vector/Vector3i", "net/minecraft/util/math/vector/Matrix4f",
            "net/minecraft/block/AbstractBlock", "net/minecraft/util/RegistryKey", "net/minecraft/util/text/IFormattableTextComponent",
            "net/minecraft/world/server/ServerWorld", "net/minecraft/util/math/vector/Quaternion", "net/minecraft/world/ISeedReader"};

    /**
     * The first Mojang-named (1.17+) package the jar's classes reference, or null. Only real references count: class entries and the descriptors of
     * member references in the constant pool. Strings do not: 1.16 mixins name their targets in strings, some in Mojang's names (Architectury's), and
     * such a string is no evidence that the jar was built against 1.17.
     */
    static String mojangApi(ZipFile zip) throws IOException {
        for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
            String refs = ClassRefs.of(zip, en.nextElement());
            if (refs == null) continue;
            String p = mojangIn(refs);
            if (p != null) return p;
        }
        return null;
    }

    /** MCP classes that sit in a package that also exists under Mojang's names: no evidence of a 1.17+ jar. */
    private static final java.util.Set<String> MCP_IN_MOJANG_PACKAGES = java.util.Set.of("net/minecraft/world/level/ColorResolver");

    /**
     * The first Mojang-named (1.17+) package of a class's references ({@link ClassRefs}), or null. Only a name that starts there counts: a mod's own
     * extension classes named after vanilla ones ({@code mod/extensions/net/minecraft/world/entity/Entity/Ext}, Manifold style) are no 1.17 reference.
     */
    static String mojangIn(String refs) {
        for (String p : MOJANG_PACKAGES) {
            for (int at = refs.indexOf(p); at >= 0; at = refs.indexOf(p, at + 1)) {
                if (!nameStart(refs, at)) continue;
                int end = at + p.length();
                while (end < refs.length() && (Character.isJavaIdentifierPart(refs.charAt(end)) || refs.charAt(end) == '/')) end++;
                if (!MCP_IN_MOJANG_PACKAGES.contains(refs.substring(at, end))) return p;
            }
        }
        return null;
    }

    /** True when a class name starts at {@code at} of a reference list: a line start, or the {@code L} of a descriptor that follows no name part. */
    static boolean nameStart(String refs, int at) {
        if (at == 0) return true;
        char c = refs.charAt(at - 1);
        if (c == 'L') return at == 1 || !(Character.isJavaIdentifierPart(refs.charAt(at - 2)) || refs.charAt(at - 2) == '/');
        return !(Character.isJavaIdentifierPart(c) || c == '/');
    }

    /** MCP-only packages (1.13 to 1.16 Forge names; Mojang's names put these classes elsewhere). */
    static final String[] MCP_PACKAGES = {
            "net/minecraft/entity/", "net/minecraft/item/", "net/minecraft/block/", "net/minecraft/tileentity/", "net/minecraft/util/math/",
            "net/minecraft/util/text/", "net/minecraft/inventory/container/", "net/minecraft/world/World\n", "net/minecraft/world/World;", "net/minecraft/world/IWorld",
            "com/mojang/blaze3d/matrix/"};

    /** The first MCP-only package the jar's classes reference, or null (also when any class references a Mojang-named package). */
    static String mcpNames(ZipFile zip) throws IOException {
        String found = null;
        for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
            String refs = ClassRefs.of(zip, en.nextElement());
            if (refs == null) continue;
            if (mojangIn(refs) != null) return null;
            if (found == null) for (String p : MCP_PACKAGES) if (refs.contains(p)) { found = p; break; }
        }
        return found;
    }

    /** Report text naming the first 1.16-only MCP class the jar's classes use, or null (also when a class references a Mojang-named package; see {@link #mojangApi}). */
    static String classEvidence(ZipFile zip) throws IOException {
        String found = null;
        for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
            String refs = ClassRefs.of(zip, en.nextElement());
            if (refs == null) continue;
            if (mojangIn(refs) != null) return null;
            if (found == null) {
                for (String marker : MCP_116) {
                    if (refs.contains(marker)) {
                        found = marker;
                        break;
                    }
                }
            }
        }
        return found != null ? "classes use " + found.replace('/', '.') + " (Minecraft 1.16 MCP names)" : null;
    }

    private static boolean inFolder(Path path) {
        return path != null && path.getParent() != null && path.getParent().getFileName() != null && path.getParent().getFileName().toString().equals(FOLDER);
    }
}
