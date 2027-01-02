package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forge's event bus (4.0 for 1.16.5 to 6.0 for 1.20.1) loaded every class through its {@code EventAccessTransformer}: each non-private
 * {@code @SubscribeEvent} method became public, and so did its class. Its {@code register(Class)} then took the public static methods
 * ({@code getMethods()}), so a package-private handler ran: Tinkers' Construct's {@code static void commonSetup} sets up its material registry
 * there, and without it no tool has materials. The layer registers subscriber statics the way Forge's bus read them (public methods), so the
 * translated class gets the same access change Forge made at load. Private handlers of a Forge jar stay as they were (Forge logged them and left them out).
 * NeoForge's bus takes every declared static handler, private ones too, so a NeoForge jar (1.20.2 to 1.20.6) gets those made public as well: without it
 * a mod that registers its container screens in a {@code private static} handler of its client subscriber opens no screen.
 */
final class SubscriberAccess1201 {
    private SubscriberAccess1201() {}

    private static final String SUBSCRIBE = "Lnet/neoforged/bus/api/SubscribeEvent;";

    /** @return the number of methods made public */
    static int apply(ClassNode node, boolean neoForge) {
        int changed = 0;
        for (MethodNode m : node.methods) {
            if (!subscribes(m)) continue;
            if ((m.access & Opcodes.ACC_PRIVATE) != 0 && !(neoForge && (m.access & Opcodes.ACC_STATIC) != 0)) continue;
            if ((m.access & Opcodes.ACC_PUBLIC) == 0) {
                m.access = toPublic(m.access);
                changed++;
            }
            node.access = toPublic(node.access);
        }
        return changed;
    }

    private static boolean subscribes(MethodNode m) {
        if (m.visibleAnnotations == null) return false;
        for (AnnotationNode a : m.visibleAnnotations) if (SUBSCRIBE.equals(a.desc)) return true;
        return false;
    }

    private static int toPublic(int access) {
        return (access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC;
    }
}
