package org.kylebeep.legacyconnector.loader.transform;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;

/**
 * An {@code @Inject} hook of a mod in a class of the game or of an installed native library that hands over to the mod's own code: that code may use something
 * 1.21.1 or the installed library lacks (a loading screen mod registers its elements when FancyMenu starts and makes its own screen when the game's
 * loading overlay is made), and what it then throws would stop the game. The hook is guarded: such a failure is reported once and leaves out the hook's work,
 * every other exception goes on as it was. (A hook that names such a part itself is dropped at translation, {@link SoftLink1201}.)
 *
 * <p>The hooks in 1.16's biome layers ({@link #LAYERS}) are guarded against every exception: many mods hook the same pixel, and one that throws would take
 * the others' biomes with it.
 */
final class LibraryHookGuard1201 {
    /** The package of the stand-ins of 1.16's biome layers. */
    static final String LAYERS = "org/kylebeep/legacyconnector/v1_16_5/newbiome/layer/";

    private LibraryHookGuard1201() {}

    /** @return the number of hooks guarded */
    static int contain(ClassNode node) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0) return 0;
        List<String> targets = Mixin1201.targetsOf(node);
        boolean layer = targets.stream().anyMatch(t -> t.startsWith(LAYERS));
        if (!layer && targets.stream().noneMatch(t -> NativeClasses1201.declared(t) != null || t.startsWith("net/minecraft/") || t.startsWith("com/mojang/"))) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            if (!m.desc.endsWith(")V") || m.instructions == null || m.instructions.size() == 0 || !inject(m)) continue;
            if (!layer && !callsModCode(node, m, new HashSet<>())) continue;
            guard(node.name, m, layer ? "layerHookFailed" : "hookFailed");
            n++;
        }
        return n;
    }

    private static boolean inject(MethodNode m) {
        for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations))
            if (l != null) for (AnnotationNode a : l) if (a.desc.equals("Lorg/spongepowered/asm/mixin/injection/Inject;")) return true;
        return false;
    }

    /** Whether the method calls the mod's own classes, itself or through a method the mixin adds, or such a method holds a stand-in that throws. */
    private static boolean callsModCode(ClassNode mixin, MethodNode m, Set<String> seen) {
        for (var in : m.instructions) {
            if (!(in instanceof MethodInsnNode c)) continue;
            if (c.owner.equals(SoftLink1201.RUNTIME) && (c.name.equals("fail") || c.name.equals("unresolved"))) return true;
            if (!c.owner.equals(mixin.name)) {
                if (MixinStaticInit1201.modCode(c.owner) && NativeClasses1201.declared(c.owner) == null) return true;
            } else if (seen.add(c.name + c.desc)) {
                for (MethodNode h : mixin.methods) if (h.name.equals(c.name) && h.desc.equals(c.desc) && h.instructions != null && callsModCode(mixin, h, seen)) return true;
            }
        }
        return false;
    }

    private static void guard(String mixin, MethodNode m, String failed) {
        LabelNode start = new LabelNode(), end = new LabelNode(), handler = new LabelNode();
        m.instructions.insert(start);
        m.instructions.add(end);
        m.instructions.add(handler);
        m.instructions.add(new FrameNode(Opcodes.F_FULL, 0, new Object[0], 1, new Object[] {"java/lang/Throwable"}));
        Mixin1201.throughLocal(m);
        m.instructions.add(new LdcInsnNode(mixin + "." + m.name));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SoftLink1201.RUNTIME, failed, "(Ljava/lang/Throwable;Ljava/lang/String;)V", false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        // after the handler's own, which come first
        m.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
        m.maxStack = Math.max(m.maxStack, 2);
    }
}
