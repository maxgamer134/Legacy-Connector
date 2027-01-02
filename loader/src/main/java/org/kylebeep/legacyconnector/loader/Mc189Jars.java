package org.kylebeep.legacyconnector.loader;

import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;

/**
 * Minecraft 1.8.9 (Forge 11.15.x; jars for 1.8 and 1.8.8 too, they share the code shape) jars: recognised among the jars the inspector files under 1.12.2 and
 * marked {@link LegacyJar#sourceVersion} = {@link LegacyVersion#V1_8_9}. The jar's hosted version stays 1.12.2 (same shim, same platform); the marker makes the
 * transformer read the chain of forward tables {@code legacyconnector/forward/1.8.9/} (its own, 1.8.9 to 1.9.4), then 1.9.4, 1.10.2 and 1.11.2, and the 1.8.9 MCP
 * names. See docs/wiki/Legacy-1.8.9-Estimate.md.
 *
 * <p>Switching it off ({@code versions.minecraft189=false}) keeps the old behaviour: such jars are translated as plain 1.12.2 jars.</p>
 */
public final class Mc189Jars {
    /** The folder {@code mods/1.8.9/} holds 1.8.x jars only. */
    public static final String FOLDER = "1.8.9";
    public static final String CONFIG_KEY = "versions.minecraft189";
    public static final String PROPERTY = LoaderFlags.MC189.property();

    private static volatile boolean configured = true;

    private Mc189Jars() {}

    /** Reads the toggle from the layer's config (next to the mods folder); called once per startup by the locator. */
    public static void configure(Properties config) {
        String v = config.getProperty(CONFIG_KEY);
        configured = v == null || v.isBlank() || !v.trim().equalsIgnoreCase("false");
    }

    /** THE question "is 1.8.9 handling on": the system property when set, else the config key; default true. */
    public static boolean enabled() {
        String prop = LoaderFlags.MC189.get();
        if (prop != null && !prop.isBlank()) return Boolean.parseBoolean(prop.trim());
        return configured;
    }

    /** Evidence text when the jar (already judged a 1.12.2-family jar) is a 1.8.x jar, else null. */
    static String evidence(ZipFile zip, LegacyJar jar, Map<String, JsonObject> infos) {
        if (!enabled()) return null;
        boolean declaredNewer = false;
        String declared18 = null;
        for (LegacyModDecl decl : jar.mods) {
            Boolean r = declares18(decl.acceptedMinecraftVersions);
            if (r == null) continue;
            if (r) declared18 = "@Mod(acceptedMinecraftVersions=" + decl.acceptedMinecraftVersions + ")";
            else declaredNewer = true;
        }
        for (JsonObject info : infos.values()) {
            if (!info.has("mcversion")) continue;
            String mc = info.get("mcversion").getAsString().strip();
            Boolean r = declares18(mc);
            if (r == null) continue;
            if (r) {
                if (declared18 == null) declared18 = "mcmod.info mcversion=" + mc;
            } else declaredNewer = true;
        }
        if (declaredNewer) return null;
        if (declared18 != null) return declared18;
        Path path = jar.path;
        if (path != null && path.getParent() != null && path.getParent().getFileName() != null && path.getParent().getFileName().toString().equals(FOLDER)) {
            return "the file is in mods/" + FOLDER + "/";
        }
        return classEvidence(zip);
    }

    /**
     * True when a version spec names a 1.8 version (1.8, 1.8.8, 1.8.9) and nothing newer, false when it names 1.9 or newer (up to 1.12), null when it names neither
     * (or is absent). Ranges follow Maven's syntax ({@code [1.8,1.9)} stops before 1.9); a plain string is read by its text.
     */
    static Boolean declares18(String spec) {
        if (spec == null || spec.isBlank()) return null;
        boolean ranged = spec.indexOf('[') >= 0 || spec.indexOf('(') >= 0;
        boolean newer;
        boolean has18;
        if (ranged) {
            newer = false;
            for (int[] v : new int[][] {{1, 9, 4}, {1, 10, 2}, {1, 11, 2}, {1, 12, 2}}) newer |= LegacyJarInspector.rangeContains(spec, v);
            has18 = LegacyJarInspector.rangeContains(spec, new int[] {1, 8, 9}) || LegacyJarInspector.rangeContains(spec, new int[] {1, 8, 8}) || LegacyJarInspector.rangeContains(spec, new int[] {1, 8});
        } else {
            newer = java.util.regex.Pattern.compile("1\\.(9|1[0-2])(?![0-9])").matcher(spec).find();
            has18 = java.util.regex.Pattern.compile("1\\.8(?![0-9])").matcher(spec).find();
        }
        if (newer) return false;
        return has18 ? Boolean.TRUE : null;
    }

    /**
     * A jar that declares no version: the 1.8 API names it uses give it away. {@code net/minecraft/util/BlockPos}, {@code IChatComponent},
     * {@code MovingObjectPosition} and {@code AxisAlignedBB} in {@code net.minecraft.util} (1.9 moved the first and last to {@code util.math} and renamed the
     * others) mean 1.8 or older; {@code EnumHand}, {@code SoundEvent}, {@code util/math/BlockPos} and anything of 1.12 ({@code RegistryEvent$Register}) mean 1.9 or newer.
     */
    private static String classEvidence(ZipFile zip) {
        List<String> old = only18(zip);
        return old.isEmpty() ? null : "uses the 1.8 classes " + named(old) + " and none that 1.9 brought";
    }

    /** Classes 1.9 removed or renamed. */
    private static final String[] OLD = {"net/minecraft/util/BlockPos", "net/minecraft/util/IChatComponent", "net/minecraft/util/ChatComponentText",
            "net/minecraft/util/EnumChatFormatting", "net/minecraft/util/MovingObjectPosition", "net/minecraft/util/AxisAlignedBB",
            "net/minecraft/util/EnumWorldBlockLayer"};
    /** Classes, and packages, 1.9 or newer brought. */
    private static final String[] NEWER = {"net/minecraft/util/EnumHand", "net/minecraft/util/SoundEvent", "net/minecraft/util/math/",
            "net/minecraft/util/text/", "net/minecraftforge/event/RegistryEvent$Register"};

    /**
     * The classes that show the code can only be 1.8.x, or none: it uses classes 1.9 removed or renamed and none that 1.9 or newer brought, so it cannot run
     * on a later version whatever it declares. Only classes the code really refers to count: a name inside a string, as a mixin's target selector has it,
     * says nothing.
     */
    static List<String> only18(ZipFile zip) {
        if (!enabled()) return List.of();
        Set<String> hits = new TreeSet<>();
        try {
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory() || !e.getName().endsWith(".class")) continue;
                byte[] b;
                try (var in = zip.getInputStream(e)) {
                    b = in.readAllBytes();
                }
                if (!anyIn(b, NEWER) && !anyIn(b, OLD)) continue;
                for (String used : referenced(b)) {
                    for (String n : NEWER) if (n.endsWith("/") ? used.startsWith(n) : used.equals(n)) return List.of();
                    for (String n : OLD) if (used.equals(n)) hits.add(n);
                }
            }
        } catch (java.io.IOException | RuntimeException e) {
            return List.of();
        }
        return List.copyOf(hits);
    }

    /** The first few of the classes, by their dotted names. */
    static String named(List<String> classes) {
        List<String> first = classes.subList(0, Math.min(3, classes.size()));
        return String.join(", ", first).replace('/', '.') + (classes.size() > 3 ? ", ..." : "");
    }

    /** True for a {@code mods/} sub-folder that names a Minecraft version from 1.9 to 1.12: the player's choice stands over what the classes say. */
    static boolean chosenLaterFolder(Path jar) {
        Path folder = jar == null || jar.getParent() == null ? null : jar.getParent().getFileName();
        return folder != null && folder.toString().matches("1\\.(9|10|11|12)(\\.\\d+)?");
    }

    private static boolean anyIn(byte[] b, String[] names) {
        for (String n : names) if (indexOf(b, bytes(n))) return true;
        return false;
    }

    /** The classes a class refers to by type: in signatures, instructions and class constants, not in strings. */
    private static Set<String> referenced(byte[] b) {
        Set<String> out = new HashSet<>();
        new ClassReader(b).accept(new ClassRemapper(new ClassNode(), new Remapper() {
            @Override
            public String map(String name) {
                out.add(name);
                return name;
            }
        }), ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return out;
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static boolean indexOf(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= haystack.length; i++) {
            if (haystack[i] != needle[0]) continue;
            for (int j = 1; j < needle.length; j++) if (haystack[i + j] != needle[j]) continue outer;
            return true;
        }
        return false;
    }
}
