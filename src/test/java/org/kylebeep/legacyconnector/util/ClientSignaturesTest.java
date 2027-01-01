package org.kylebeep.legacyconnector.util;

import static org.junit.jupiter.api.Assertions.*;

import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** An item of a mod with its armour model in a method: on a dedicated server each question for its methods made the loader log an error. */
class ClientSignaturesTest {
    private static final String MODEL = "net/minecraft/client/model/HumanoidModel";

    private BooleanSupplier before;

    @BeforeEach
    void aServer() {
        before = Declared.server;
        Declared.server = () -> true;
    }

    @AfterEach
    void back() {
        Declared.server = before;
    }

    /** {@code testmod.Item} with {@code id()} and a method that takes the model; {@code testmod.Sub} below it with {@code own()}. */
    private static final class Mod extends ClassLoader {
        final int access;
        final String name;
        final boolean onlyIn;
        int asked;

        Mod(int access, String name, boolean onlyIn) {
            super(ClientSignaturesTest.class.getClassLoader());
            this.access = access;
            this.name = name;
            this.onlyIn = onlyIn;
        }

        @Override
        protected Class<?> loadClass(String c, boolean resolve) throws ClassNotFoundException {
            if (!c.equals(MODEL.replace('/', '.'))) return super.loadClass(c, resolve);
            asked++;
            throw new RuntimeException("Attempted to load class " + MODEL + " for invalid dist DEDICATED_SERVER");
        }

        @Override
        protected Class<?> findClass(String c) throws ClassNotFoundException {
            if (!c.startsWith("testmod.")) throw new ClassNotFoundException(c);
            byte[] b = bytes(c.replace('.', '/'));
            return defineClass(c, b, 0, b.length);
        }

        @Override
        public java.io.InputStream getResourceAsStream(String path) {
            return path.startsWith("testmod/") ? new java.io.ByteArrayInputStream(bytes(path.replace(".class", ""))) : super.getResourceAsStream(path);
        }

        private byte[] bytes(String c) {
            boolean sub = c.equals("testmod/Sub");
            ClassWriter cw = new ClassWriter(0);
            cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, c, null, sub ? "testmod/Item" : "java/lang/Object", null);
            empty(cw, Opcodes.ACC_PUBLIC, sub ? "own" : "id", "()V", false);
            if (!sub) empty(cw, access, name, "(IL" + MODEL + ";)V", onlyIn);
            cw.visitEnd();
            return cw.toByteArray();
        }

        private static void empty(ClassWriter cw, int access, String name, String desc, boolean onlyIn) {
            MethodVisitor m = cw.visitMethod(access, name, desc, null, null);
            if (onlyIn) m.visitAnnotation("Lnet/neoforged/api/distmarker/OnlyIn;", true).visitEnd();
            m.visitCode();
            m.visitInsn(Opcodes.RETURN);
            m.visitMaxs(0, 3);
            m.visitEnd();
        }
    }

    @Test
    void theLoaderIsNotAskedForTheClientClass() throws Exception {
        Mod mod = new Mod(Opcodes.ACC_PUBLIC, "pose", false);
        Class<?> item = mod.loadClass("testmod.Item");
        for (int i = 0; i < 4; i++) assertThrows(NoClassDefFoundError.class, () -> Declared.methods(item));
        assertThrows(NoClassDefFoundError.class, () -> Declared.method(item, "id"));
        assertThrows(NoClassDefFoundError.class, () -> Declared.publicMethods(item));
        assertThrows(NoClassDefFoundError.class, () -> Declared.publicMethod(item, "id"));
        assertSame(item, Declared.publicOwner(item, "id"));
        assertSame(Object.class, Declared.publicOwner(item, "toString"));
        assertEquals(2, OwnMethods.of(item).size(), "the class file's own list");
        assertEquals(0, mod.asked, "each of these was an error line of the loader's");
    }

    @Test
    void aMethodFoundBelowTheOneWithTheModelIsReached() throws Exception {
        Mod mod = new Mod(Opcodes.ACC_PUBLIC, "pose", false);
        Class<?> sub = mod.loadClass("testmod.Sub");
        assertSame(sub, Declared.publicMethod(sub, "own").getDeclaringClass());
        assertEquals(1, Declared.methods(sub).length);
        assertThrows(NoClassDefFoundError.class, () -> Declared.publicMethod(sub, "id"));
        assertEquals(0, mod.asked);
    }

    /** A private method is no matter for the public ones, and one the loader removes on a server is no matter at all. */
    @Test
    void whatReflectionDoesNotLoadIsNotRefused() throws Exception {
        Class<?> hidden = new Mod(Opcodes.ACC_PRIVATE, "pose", false).loadClass("testmod.Item");
        assertSame(hidden, Declared.publicMethod(hidden, "id").getDeclaringClass());
        assertEquals(MODEL, ClientSignatures.declared(hidden));
        Class<?> marked = new Mod(Opcodes.ACC_PUBLIC, "pose", true).loadClass("testmod.Item");
        assertNull(ClientSignatures.declared(marked));
        assertNull(ClientSignatures.publicMethods(marked));
    }

    @Test
    void aClientAsksReflectionAsEver() throws Exception {
        Declared.server = () -> false;
        Mod mod = new Mod(Opcodes.ACC_PUBLIC, "pose", false);
        Class<?> item = mod.loadClass("testmod.Item");
        assertThrows(NoClassDefFoundError.class, () -> Declared.methods(item));
        assertEquals(1, mod.asked);
    }

    @Test
    void descriptors() {
        assertEquals(MODEL, ClientSignatures.clientClass("(ILjava/util/List;L" + MODEL + ";)V"));
        assertEquals("com/mojang/blaze3d/vertex/PoseStack", ClientSignatures.clientClass("()[Lcom/mojang/blaze3d/vertex/PoseStack;"));
        assertNull(ClientSignatures.clientClass("(LmyL/net/minecraft/client/X;IJ)Lnet/minecraft/world/Level;"));
        assertNull(ClientSignatures.clientClass("()V"));
    }
}
