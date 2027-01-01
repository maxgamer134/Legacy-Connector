package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.MethodHandles;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Which classes a mod's mixin waits in. */
class MixedIn1122Test {
    private static int made;

    /** A class with one method, as Mixin leaves it: marked with the mixin it came from, or plain (the annotation is not for source code). */
    private static Class<?> with(String method, String mixin) throws Exception {
        ClassWriter c = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, MixedIn1122Test.class.getPackageName().replace('.', '/') + "/MixedInMade" + made++, null, "java/lang/Object", null);
        MethodVisitor m = c.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, method, "()V", null, null);
        if (mixin != null) {
            var a = m.visitAnnotation("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;", true);
            a.visit("mixin", mixin);
            a.visit("priority", 1000);
            a.visitEnd();
        }
        m.visitCode();
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        c.visitEnd();
        return MethodHandles.lookup().defineClass(c.toByteArray());
    }

    @Test
    void anInjectorOfAModIsSeen() throws Exception {
        assertTrue(MixedIn1122.in(with("handler$zza000$some_mod$read", "some.mod.mixin.ReaderMixin")));
    }

    @Test
    void anOverwrittenMethodCountsWhenItIsAskedFor() throws Exception {
        Class<?> type = with("load", "some.mod.mixin.ReaderMixin");
        assertTrue(MixedIn1122.in(type, "load"));
        assertFalse(MixedIn1122.in(type, "other"), "an accessor a mixin adds waits for nobody");
    }

    @Test
    void theLayersOwnMixinsAndPlainMethodsDoNotCount() throws Exception {
        assertFalse(MixedIn1122.in(with("handler$zza000$load", "org.kylebeep.legacyconnector.mixin.SomeMixin"), "load"));
        assertFalse(MixedIn1122.in(with("load", null), "load"));
    }
}
