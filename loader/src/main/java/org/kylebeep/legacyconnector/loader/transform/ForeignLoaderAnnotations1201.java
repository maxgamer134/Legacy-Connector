package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Drops the NeoForge 1.21 FML annotations a Forge build carries on leftover classes of its sibling project (a {@code @EventBusSubscriber} class for
 * {@code RegisterClientExtensionsEvent}, a second config listener). Forge ignores an annotation whose type it does not have, so those classes are dead code
 * there; NeoForge would register them and run code that reads fields the Forge build never had. Runs BEFORE the Forge to NeoForge renames, which give the
 * jar's real Forge annotations the same names.
 */
final class ForeignLoaderAnnotations1201 extends ClassVisitor {
    ForeignLoaderAnnotations1201(ClassVisitor next) {
        super(Opcodes.ASM9, next);
    }

    /** Whether the jar is a Forge build: one of its classes carries Forge's {@code @Mod}. A 1.20.x NeoForge jar has none, and keeps its annotations. */
    static boolean declaresForgeMod(java.util.Collection<byte[]> classes) {
        return mentions(classes, "Lnet/minecraftforge/fml/common/Mod;");
    }

    /** Whether a class of the jar as it came names either loader's {@code @Mod}. */
    static boolean declaresMod(java.util.Collection<byte[]> classes) {
        return declaresForgeMod(classes) || mentions(classes, "Lnet/neoforged/fml/common/Mod;");
    }

    static boolean hasMod(java.util.List<org.objectweb.asm.tree.ClassNode> nodes) {
        return nodes.stream().anyMatch(n -> n.visibleAnnotations != null && n.visibleAnnotations.stream().anyMatch(a -> a.desc.equals("Lnet/neoforged/fml/common/Mod;")));
    }

    private static boolean mentions(java.util.Collection<byte[]> classes, String descriptor) {
        return classes.stream().anyMatch(b -> new String(b, java.nio.charset.StandardCharsets.ISO_8859_1).contains(descriptor));
    }

    private static boolean foreign(String desc) {
        return desc.startsWith("Lnet/neoforged/fml/common/") || desc.equals("Lnet/neoforged/bus/api/SubscribeEvent;");
    }

    @Override
    public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
        return foreign(desc) ? null : super.visitAnnotation(desc, visible);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
        if (mv == null) return null;
        return new MethodVisitor(Opcodes.ASM9, mv) {
            @Override
            public AnnotationVisitor visitAnnotation(String d, boolean visible) {
                return foreign(d) ? null : super.visitAnnotation(d, visible);
            }
        };
    }
}
