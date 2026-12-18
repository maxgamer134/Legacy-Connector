package org.kylepitcock.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Minecraft 1.18.2 (Forge 38 to 40) jars: recognised among the {@code mods.toml} jars the inspector takes for the in-place Forge chain, and marked
 * {@link LegacyJar#sourceVersion} = {@link LegacyVersion#V1_18_2}. The hosted version stays {@link LegacyVersion#V1_20_1}; the marker makes the transformer
 * run forward stage B (1.18.2 to 1.19.2, tables in {@code legacyconnector/forward/1.18.2/}) and stage C before stage D, with the 1.18.2 SRG names under the
 * 1.19.2 and 1.20.1 ones. 1.18 and 1.18.1 jars are taken too (their API is 1.18.2's but for a handful of members). See docs/wiki/Legacy-1.18.2.md.
 *
 * <p>The inspector asks this class before {@link Mc1192Jars}: a 1.18.2 jar with a wide range also matches 1.19.2's class markers
 * ({@code com.mojang.math} exists in both).</p>
 *
 * <p>Switching it off ({@code versions.minecraft1182=false}) keeps the old behaviour: such jars are translated as if they were 1.20.1 (or 1.19.2) jars.</p>
 */
public final class Mc1182Jars {
    /** The folder {@code mods/1.18.2/} holds 1.18.2 jars only. */
    public static final String FOLDER = "1.18.2";
    public static final String CONFIG_KEY = "versions.minecraft1182";

    private static volatile boolean configured = true;

    private Mc1182Jars() {}

    /** Reads the toggle from the layer's config (next to the mods folder); called once per startup by the locator. */
    public static void configure(Properties config) {
        String v = config.getProperty(CONFIG_KEY);
        configured = v == null || v.isBlank() || !v.trim().equalsIgnoreCase("false");
    }

    /** THE question "is 1.18.2 handling on": the system property when set, else the config key; default true. */
    public static boolean enabled() {
        String prop = LoaderFlags.MC1182.get();
        if (prop != null && !prop.isBlank()) return Boolean.parseBoolean(prop.trim());
        return configured;
    }

    /**
     * Why a {@code mods.toml} jar is a Minecraft 1.18.x jar, or null. {@code mc} is the {@code minecraft} dependency range (null: none declared),
     * {@code forgeMajor} the lower bound of the Forge (or loader) range (-1: none).
     * <ol>
     *   <li>a {@code minecraft} range that contains a 1.18 version and no 1.19 or 1.20 one ({@code [1.18.2,1.19)}, {@code [1.18,1.19)}, {@code 1.18.2});</li>
     *   <li>Forge 41 or later: not 1.18 (left to {@link Mc1192Jars} and the 1.20.1 rules); a range that only names 1.19 or later: not 1.18;</li>
     *   <li>Forge 38 to 40 (the Forge of 1.18 to 1.18.2) with no range or one over several versions ({@code [1.18.2,)}), unless the classes use API
     *       added in 1.19 or later;</li>
     *   <li>otherwise (no Forge bound, an older one left from a template, a range of only older versions or a build placeholder): classes that use
     *       API 1.19 removed ({@link #classEvidence}) or SRG ids only 1.18.2 has ({@link #srgEvidence}), or the file sitting in {@code mods/1.18.2/}.</li>
     * </ol>
     */
    static String evidence(ZipFile zip, Path path, String mc, int forgeMajor) throws IOException {
        if (!enabled()) return null;
        if (mc != null && mc.contains("${")) mc = null;
        boolean wide = mc == null || mc.isBlank() || mc.strip().equals("*");
        boolean has118 = !wide && names118(mc);
        boolean newer = !wide && namesNewer(mc);
        if (has118 && !newer) return "mods.toml depends on minecraft " + mc.strip();
        if (forgeMajor >= 41) return null;
        if (newer && !has118) return null;
        if (forgeMajor >= 38) {
            // a template left-over bound (loaderVersion [38,) in a 1.19.2 jar): 1.19 API or SRG ids only 1.19.2 has outweigh it
            if (newerApi(zip) != null || srgIds(zip, Mc1192Jars.FOLDER, FOLDER) != null) return null;
            // SRG ids that 1.20.1 dropped and both 1.18.2 and 1.19.2 have, with no range: the bound alone does not choose between the two (Mc1192Jars
            // takes such a jar as 1.19.2), so 1.18 needs its own evidence
            if (wide && Mc1192Jars.srgEvidence(zip) != null) {
                String own = classEvidence(zip);
                if (own == null) own = srgEvidence(zip);
                return own == null ? null : "needs Forge " + forgeMajor + " and " + own;
            }
            return (wide ? "" : "mods.toml depends on minecraft " + mc.strip() + " and ") + "needs Forge " + forgeMajor + " (Minecraft 1.18 to 1.18.2)";
        }
        if (wide && forgeMajor < 0 && inFolder(path)) return "the file is in mods/" + FOLDER + "/";
        String classes = classEvidence(zip);
        if (classes == null) classes = srgEvidence(zip);
        return classes;
    }

    /** Minimum supported 1.18 release declared by an inclusive dependency bound (not the jar's build version). */
    static String sourceVersionDetail(String mc) {
        if (mc == null) return null;
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("^\\s*\\[\\s*(1\\.18(?:\\.[0-2])?)\\s*[,\\]]").matcher(mc);
        if (!matcher.find()) return null;
        String version = matcher.group(1);
        return version.equals("1.18") ? "1.18.0" : version;
    }

    /** True when a Maven range contains 1.18, 1.18.1 or 1.18.2, or a bare version list (no brackets) names one of them. */
    static boolean names118(String mc) {
        for (int[] v : new int[][] {{1, 18, 2}, {1, 18, 1}, {1, 18, 0}}) if (LegacyJarInspector.rangeContains(mc, v)) return true;
        if (mc.indexOf('[') >= 0 || mc.indexOf('(') >= 0) return false;
        for (String part : mc.split(",")) if (part.strip().matches("1\\.18(\\.[0-2])?")) return true;
        return false;
    }

    /** True when a range contains 1.19 or later (1.19, 1.19.2, 1.20.1). */
    static boolean namesNewer(String mc) {
        for (int[] v : new int[][] {{1, 19, 0}, {1, 19, 2}, {1, 20, 1}}) if (LegacyJarInspector.rangeContains(mc, v)) return true;
        return false;
    }

    /**
     * Mojang-named packages (1.17 and later): class evidence counts only in a jar that references one, so that a Forge 1.16.5 jar (MCP names; its Forge
     * event packages are the same as 1.18.2's) is never taken for a 1.18.2 jar.
     */
    private static final String[] MOJANG_PACKAGES = {
            "net/minecraft/world/level/", "net/minecraft/world/entity/", "net/minecraft/world/item/", "net/minecraft/network/chat/",
            "net/minecraft/resources/ResourceLocation", "net/minecraft/client/gui/screens/"};

    /**
     * Constant pool markers of 1.18-only API: internal names of classes (or package prefixes) that 1.19 removed or renamed, so a jar that names one was
     * built against 1.18 (or 1.17). Text component classes, the Forge registry entry base, {@code RegistryEvent}, the {@code event.world} package, the
     * old overlay GUI, {@code StructureFeature}, the biome category.
     */
    static final String[] REMOVED_IN_119 = {
            "net/minecraft/network/chat/TextComponent", "net/minecraft/network/chat/TranslatableComponent", "net/minecraft/network/chat/BaseComponent",
            "net/minecraftforge/registries/ForgeRegistryEntry", "net/minecraftforge/registries/IForgeRegistryEntry", "net/minecraftforge/event/RegistryEvent",
            "net/minecraftforge/event/world/", "net/minecraftforge/client/gui/ForgeIngameGui", "net/minecraftforge/client/gui/IIngameOverlay",
            "net/minecraftforge/client/ClientRegistry", "net/minecraftforge/client/event/RenderGameOverlayEvent", "net/minecraftforge/client/event/ColorHandlerEvent",
            "net/minecraftforge/client/event/ModelRegistryEvent", "net/minecraftforge/client/event/ParticleFactoryRegisterEvent",
            "net/minecraftforge/event/entity/EntityJoinWorldEvent", "net/minecraftforge/event/entity/living/LivingEvent$LivingUpdateEvent",
            "net/minecraft/world/level/levelgen/feature/StructureFeature", "net/minecraft/world/level/levelgen/feature/ConfiguredStructureFeature",
            "net/minecraft/world/level/biome/Biome$BiomeCategory"};

    /** Classes added in 1.19 or later: a jar that references one is not a 1.18 jar, whatever its metadata says. */
    static final String[] ADDED_IN_119_OR_LATER = {
            "net/minecraft/util/RandomSource", "net/minecraft/network/chat/contents/", "net/minecraftforge/event/level/", "net/minecraftforge/registries/RegisterEvent",
            "net/minecraftforge/client/event/RegisterGuiOverlaysEvent", "net/minecraftforge/client/event/RegisterColorHandlersEvent",
            "net/minecraftforge/common/world/BiomeModifier", "net/minecraft/core/registries/BuiltInRegistries", "net/minecraft/client/gui/GuiGraphics",
            "org/joml/Vector3f"};

    /** The first 1.19+ marker of the jar's classes, or null. */
    static String newerApi(ZipFile zip) throws IOException {
        for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
            String bytes = classBytes(zip, en.nextElement());
            if (bytes == null) continue;
            for (String marker : ADDED_IN_119_OR_LATER) if (bytes.contains(marker)) return marker;
        }
        return null;
    }

    /** Report text naming the first 1.18-only class the jar's classes use, or null (also when the jar uses API added in 1.19 or is not Mojang-named). */
    static String classEvidence(ZipFile zip) throws IOException {
        String found = null;
        boolean mojang = false;
        for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
            String bytes = classBytes(zip, en.nextElement());
            if (bytes == null) continue;
            for (String marker : ADDED_IN_119_OR_LATER) if (bytes.contains(marker)) return null;
            if (!mojang) for (String p : MOJANG_PACKAGES) if (bytes.contains(p)) mojang = true;
            if (found == null) {
                for (String marker : REMOVED_IN_119) {
                    if (bytes.contains(marker)) {
                        found = marker;
                        break;
                    }
                }
            }
        }
        return found != null && mojang ? "classes use " + found.replace('/', '.') + " (removed in 1.19)" : null;
    }

    /** Distinct SRG ids that only 1.18.2 has, referenced by the classes, before a jar counts as compiled against 1.18.2. */
    static final int SRG_EVIDENCE = 2;

    /**
     * SRG ids that 1.18.2's table has and neither 1.19.2's nor 1.20.1's does: a jar built against a later version cannot reference them. Report text when
     * at least {@link #SRG_EVIDENCE} distinct ones occur in the class files, else null (also when the tables are not built in).
     */
    static String srgEvidence(ZipFile zip) throws IOException {
        return srgIds(zip, FOLDER, Mc1192Jars.FOLDER);
    }

    /**
     * Report text when the classes reference at least {@link #SRG_EVIDENCE} distinct SRG ids that {@code version}'s table has and neither 1.20.1's nor
     * {@code absentFrom}'s does, else null.
     */
    static String srgIds(ZipFile zip, String version, String absentFrom) throws IOException {
        Set<String> only = org.kylepitcock.legacyconnector.loader.mapping.SrgMojangTable.onlyIn(version, absentFrom);
        if (only.isEmpty()) return null;
        Set<String> found = new TreeSet<>();
        java.util.regex.Pattern id = java.util.regex.Pattern.compile("(?<![A-Za-z0-9_$])[mf]_\\d+_(?![A-Za-z0-9_$])");
        for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
            String bytes = classBytes(zip, en.nextElement());
            if (bytes == null) continue;
            for (var m = id.matcher(bytes); m.find(); ) if (only.contains(m.group())) found.add(m.group());
            if (found.size() >= SRG_EVIDENCE) return "classes use SRG ids only " + version + " has (" + String.join(", ", found) + ")";
        }
        return null;
    }

    private static String classBytes(ZipFile zip, ZipEntry e) throws IOException {
        if (e.isDirectory() || !e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) return null;
        try (InputStream in = zip.getInputStream(e)) {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }

    private static boolean inFolder(Path path) {
        return path != null && path.getParent() != null && path.getParent().getFileName() != null && path.getParent().getFileName().toString().equals(FOLDER);
    }
}
