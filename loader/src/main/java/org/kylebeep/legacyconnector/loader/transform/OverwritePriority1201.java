package org.kylebeep.legacyconnector.loader.transform;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A translated mod's mixin that replaces a game method with {@code @Overwrite} at Mixin's default priority gets the priority just below it. Mixin lets a mixin
 * inject inside a replaced method only when its own priority is higher; at the same priority the game class does not load at all. In the mod's own game no other
 * mod of the pack had a hook there; the installed mods for 1.21.1 do (Pehkui's in {@code GameRenderer.bobView}, which SP-Backrooms Revamped replaces). The other
 * direction, a translated hook in a method an installed mod replaces, is {@link NativeOverwrites1201}'s.
 *
 * <p>Two replacements of one method: Mixin applies in the order of priorities and skips a later one of the same or a lower priority. Between translated mods
 * nothing changes. Against an installed mod's at 1000 the first config used to win; now the installed mod's always does, which is written for this game.
 * A priority the mod names, on the class or for its config ({@code mixinPriority}), stays.</p>
 */
final class OverwritePriority1201 {
    static final int BELOW_DEFAULT = 999;
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;", OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";

    private OverwritePriority1201() {}

    /** Changes the classes in place; returns the names of the mixins that got the lower priority. */
    static List<String> apply(Map<String, byte[]> classes, Map<String, byte[]> resources) {
        Set<String> stated = statedByConfig(resources);
        List<String> out = new ArrayList<>();
        for (var e : classes.entrySet()) {
            if (!e.getKey().endsWith(".class") || stated.contains(e.getKey().substring(0, e.getKey().length() - 6))) continue;
            if (!new String(e.getValue(), StandardCharsets.ISO_8859_1).contains(OVERWRITE)) continue;
            ClassReader reader = new ClassReader(e.getValue());
            ClassNode node = new ClassNode();
            reader.accept(node, 0);
            AnnotationNode mixin = mixin(node);
            if (mixin == null || states(mixin) || !replaces(node) || InjectorCopy.targets(node).stream().noneMatch(OverwritePriority1201::game)) continue;
            if (mixin.values == null) mixin.values = new ArrayList<>();
            mixin.values.add("priority");
            mixin.values.add(BELOW_DEFAULT);
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            e.setValue(writer.toByteArray());
            out.add(node.name);
        }
        return out;
    }

    private static boolean game(String target) {
        return target.startsWith("net/minecraft/") || target.startsWith("com/mojang/");
    }

    private static AnnotationNode mixin(ClassNode node) {
        for (List<AnnotationNode> l : java.util.Arrays.asList(node.visibleAnnotations, node.invisibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) if (a.desc.equals(MIXIN)) return a;
        }
        return null;
    }

    private static boolean states(AnnotationNode mixin) {
        for (int i = 0; mixin.values != null && i + 1 < mixin.values.size(); i += 2) if ("priority".equals(mixin.values.get(i))) return true;
        return false;
    }

    private static boolean replaces(ClassNode node) {
        for (MethodNode m : node.methods) {
            for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (l != null) for (AnnotationNode a : l) if (a.desc.equals(OVERWRITE)) return true;
            }
        }
        return false;
    }

    /** The mixins whose config gives them a priority. */
    private static Set<String> statedByConfig(Map<String, byte[]> resources) {
        Set<String> out = new HashSet<>();
        for (var e : resources.entrySet()) {
            if (!e.getKey().endsWith(".json") || e.getValue().length > 200_000) continue;
            String json = new String(e.getValue(), StandardCharsets.UTF_8);
            if (!json.contains("mixinPriority") || !json.contains("package")) continue;
            try {
                JsonObject o = JsonParser.parseString(json).getAsJsonObject();
                String pkg = o.get("package").getAsString().replace('.', '/') + "/";
                for (String side : List.of("mixins", "client", "server")) {
                    if (o.get(side) instanceof JsonArray l) for (JsonElement m : l) out.add(pkg + m.getAsString().replace('.', '/'));
                }
            } catch (RuntimeException ignored) {
                // not a mixin config
            }
        }
        return out;
    }
}
