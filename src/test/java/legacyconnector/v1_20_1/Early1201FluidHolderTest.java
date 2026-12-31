package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** The holder of a fluid whose class names a type that is not there: the fluid itself stands in, as where the holder cannot be asked for another reason. */
class Early1201FluidHolderTest {
    @Test
    void aFluidOfAnAbsentModsTypesIsNotAnError() throws Exception {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "testmod/Fluid", null, "java/lang/Object", null);
        var init = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(1, 1);
        w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_NATIVE, "builtInRegistryHolder", "()Labsent/Holder;", null, null).visitEnd();
        byte[] b = w.toByteArray();
        Object fluid = new ClassLoader(getClass().getClassLoader()) {
            Class<?> it() {
                return defineClass("testmod.Fluid", b, 0, b.length);
            }
        }.it().getConstructor().newInstance();
        var holder = Early1201.class.getDeclaredMethod("fluidHolder", Object.class);
        holder.setAccessible(true);
        assertSame(fluid, holder.invoke(null, fluid));
    }
}
