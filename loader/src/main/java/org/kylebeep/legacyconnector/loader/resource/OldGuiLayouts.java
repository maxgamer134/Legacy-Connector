package org.kylebeep.legacyconnector.loader.resource;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A jar's copy of one of the game's container pictures, drawn for a screen the game has since laid out anew, must not replace the game's: the slots of
 * today's smithing table sit beside the squares of the old picture (#934). The copy moves to a folder of the jar's own, and the jar's code that names
 * the picture is sent there, so its own screens still draw it. A retexture of a screen whose layout did not change stays where it is.
 */
public final class OldGuiLayouts {
    private static final String TEXTURES = "assets/minecraft/textures/";
    /** Container picture -> the first version with today's layout. */
    private static final Map<String, String> CHANGED = Map.of(
            "gui/container/enchanting_table.png", "1.8", // the lapis slot
            "gui/container/brewing_stand.png", "1.9", // the blaze powder slot
            "gui/container/inventory.png", "1.9", // the off hand slot and the crafting grid
            "gui/container/creative_inventory/tab_inventory.png", "1.9", // the off hand slot
            "gui/container/smithing.png", "1.20"); // the template slot and the armor stand
    private static final String VILLAGER = "gui/container/villager.png";

    private OldGuiLayouts() {
    }

    /**
     * The files of a jar made for {@code version} that move: original path -> new path.
     *
     * @param files the jar's files other than classes
     * @param id    the jar's own name in paths
     */
    public static Map<String, String> plan(Map<String, byte[]> files, String version, String id) {
        Map<String, String> moved = new LinkedHashMap<>();
        String own = TEXTURES + "legacyconnector_old/" + id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_") + "/";
        for (var file : files.entrySet()) {
            String name = file.getKey();
            String lower = name.toLowerCase(Locale.ROOT);
            if (!lower.startsWith(TEXTURES + "gui/")) continue;
            String texture = lower.substring(TEXTURES.length());
            if (texture.endsWith(".mcmeta")) texture = texture.substring(0, texture.length() - ".mcmeta".length());
            String since = CHANGED.get(texture);
            boolean old = since != null ? older(version, since) : texture.equals(VILLAGER) && !wide(files.get(name));
            if (old) moved.put(name, own + lower.substring(TEXTURES.length()));
        }
        return moved;
    }

    /** The trading screen's picture with the list of trades is twice as wide as high (at any resolution); the one before it is square. */
    private static boolean wide(byte[] png) {
        if (png == null || png.length < 24 || png[1] != 'P') return false;
        int width = java.nio.ByteBuffer.wrap(png, 16, 4).getInt(), height = java.nio.ByteBuffer.wrap(png, 20, 4).getInt();
        return width == height * 2;
    }

    static boolean older(String version, String than) {
        return Arrays.compare(numbers(version), numbers(than)) < 0;
    }

    private static int[] numbers(String version) {
        if (version.startsWith("b") || version.startsWith("a")) return new int[] {0};
        // a Fabric jar's chain is named by its folder, "fabric-1.20.1"
        return Arrays.stream(version.substring(version.lastIndexOf('-') + 1).split("\\.")).mapToInt(Integer::parseInt).toArray();
    }

    /** Sends the constants of the class that name a moved picture to where it is now; returns how many. */
    public static int rewrite(ClassNode node, Map<String, String> moved) {
        if (moved.isEmpty()) return 0;
        Map<String, String> names = new LinkedHashMap<>();
        moved.forEach((from, to) -> names.put(from.substring("assets/minecraft/".length()).toLowerCase(Locale.ROOT), to.substring("assets/minecraft/".length())));
        int changed = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (!(insn instanceof LdcInsnNode ldc) || !(ldc.cst instanceof String text)) continue;
                String lower = text.toLowerCase(Locale.ROOT);
                String prefix = lower.startsWith("minecraft:") ? "minecraft:" : "";
                String to = names.get(lower.substring(prefix.length()));
                if (to == null) continue;
                ldc.cst = prefix + to;
                changed++;
            }
        }
        return changed;
    }
}
