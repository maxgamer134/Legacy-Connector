package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectorCopy;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * A mixin that registers dimensions when the server starts (1.16.5 to 1.18.1): a handler at the head of {@code MinecraftServer.loadLevel()} that adds to
 * {@code getWorldData().worldGenSettings().dimensions()}. 1.21.1 has read its dimension types and dimensions from data and frozen them by then, so such a
 * mixin moves as a whole onto the layer's stand-in of the server's start (runtime {@code ServerStart1165}), which is asked when the data is written.
 * <p>
 * Only a mixin that needs nothing else of the server moves: every injector is an {@code @Inject} at that head, the only shadows are {@code getWorldData()}
 * and {@code registryAccess()}, it adds no interface, and its code never names the server's class. Any other mixin stays on the server.
 */
final class ServerStartMixins {
    private static final String SERVER = "net/minecraft/server/MinecraftServer";
    static final String STAND_IN = "org/kylebeep/legacyconnector/v1_16_5/world/ServerStart1165";

    /** What the stand-in answers: 1.16's and 1.17's {@code registryAccess()}, and 1.18's. */
    private static final Set<String> ANSWERED = Set.of("getWorldData()Lnet/minecraft/world/level/storage/WorldData;",
            "registryAccess()Lnet/minecraft/core/RegistryAccess;", "registryAccess()Lnet/minecraft/core/RegistryAccess$Frozen;");

    private ServerStartMixins() {}

    /** Moves {@code node} onto the stand-in when it is such a mixin; whether it did. */
    static boolean move(ClassNode node, Mixin1201.Stats st, Map<String, String> srg) {
        if (!Mixin1201.targetsOf(node).equals(List.of(SERVER)) || !registersDimensions(node, srg)) return false;
        AnnotationNode mixin = Mixin1201.find(node.invisibleAnnotations, Mixin1201.MIXIN);
        if (mixin == null) mixin = Mixin1201.find(node.visibleAnnotations, Mixin1201.MIXIN);
        for (int i = 0; i + 1 < mixin.values.size(); i += 2) {
            if ("value".equals(mixin.values.get(i))) mixin.values.set(i + 1, new ArrayList<>(List.of(Type.getObjectType(STAND_IN))));
            else if ("targets".equals(mixin.values.get(i))) mixin.values.set(i + 1, new ArrayList<>(List.of(STAND_IN)));
        }
        st.repair.notes.add("Mixin " + node.name + ": registers dimensions when the server starts, which 1.21.1 reads from data; it runs when the layer writes"
                + " them, on " + STAND_IN);
        return true;
    }

    private static boolean registersDimensions(ClassNode node, Map<String, String> srg) {
        if (node.interfaces != null && !node.interfaces.isEmpty() || !"java/lang/Object".equals(node.superName)) return false;
        for (FieldNode f : node.fields) if (shadow(f.visibleAnnotations) || shadow(f.invisibleAnnotations)) return false;
        boolean hooked = false, dimensions = false;
        for (MethodNode m : node.methods) {
            for (List<AnnotationNode> list : Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list == null) continue;
                for (AnnotationNode a : list) {
                    if (InjectorCopy.isInjector(a)) {
                        if (!atTheHeadOfLoadLevel(a, srg)) return false;
                        hooked = true;
                    } else if (a.desc.equals("Lorg/spongepowered/asm/mixin/Shadow;")) {
                        if (!ANSWERED.contains(Mixin1201.srgName(m.name, srg) + m.desc)) return false;
                    } else if (a.desc.equals("Lorg/spongepowered/asm/mixin/Overwrite;") || a.desc.startsWith("Lorg/spongepowered/asm/mixin/gen/")) {
                        return false;
                    }
                }
            }
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof TypeInsnNode t && t.desc.equals(SERVER)) return false;
                if (!(in instanceof MethodInsnNode c)) continue;
                if (c.owner.equals(SERVER)) return false;
                dimensions |= readsDimensions(c, srg);
            }
        }
        return hooked && dimensions;
    }

    /** {@code WorldGenSettings.dimensions()} as 1.16.5 to 1.18.1 had it (a registry to add to), or the layer's call it is redirected to. */
    private static boolean readsDimensions(MethodInsnNode c, Map<String, String> srg) {
        return c.desc.endsWith(")Lnet/minecraft/core/MappedRegistry;") && Mixin1201.srgName(c.name, srg).equals("dimensions")
                && (c.owner.equals("net/minecraft/world/level/levelgen/WorldGenSettings") || c.owner.equals("org/kylebeep/legacyconnector/v1_16_5/world/Generators1165"));
    }

    private static boolean shadow(List<AnnotationNode> annotations) {
        return Mixin1201.find(annotations, "Lorg/spongepowered/asm/mixin/Shadow;") != null;
    }

    private static boolean atTheHeadOfLoadLevel(AnnotationNode a, Map<String, String> srg) {
        if (!a.desc.equals("Lorg/spongepowered/asm/mixin/injection/Inject;")) return false;
        List<String> selectors = InjectorCopy.selectors(a);
        if (selectors.isEmpty()) return false;
        for (String s : selectors) {
            int paren = s.indexOf('(');
            if (!Mixin1201.srgName(paren < 0 ? s : s.substring(0, paren), srg).equals("loadLevel") || paren >= 0 && !s.substring(paren).equals("()V")) return false;
        }
        List<AnnotationNode> points = new ArrayList<>();
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (!"at".equals(a.values.get(i))) continue;
            if (a.values.get(i + 1) instanceof AnnotationNode one) points.add(one);
            else if (a.values.get(i + 1) instanceof List<?> list) for (Object o : list) if (o instanceof AnnotationNode at) points.add(at);
        }
        if (points.isEmpty()) return false;
        for (AnnotationNode at : points) {
            int i = at.values == null ? -1 : at.values.indexOf("value");
            if (i < 0 || !"HEAD".equals(at.values.get(i + 1))) return false;
        }
        return true;
    }
}
