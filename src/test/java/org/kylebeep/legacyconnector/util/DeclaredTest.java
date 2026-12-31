package org.kylebeep.legacyconnector.util;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.invoke.MethodType;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.transformer.throwables.MixinTransformerError;

/** A mod's block entity that names a screen in one method; on a dedicated server Mixin gives up on that screen with an error of its own. */
class DeclaredTest {
    /** Loads the mod's class; for the screen it throws what the test asks for, and counts how often it was asked. */
    static final class Mod extends ClassLoader {
        final Throwable onScreen;
        /** Of the method that takes the screen: a question for the public methods passes over a private one. */
        final int access;
        int asked;

        Mod(Throwable onScreen) {
            this(onScreen, Opcodes.ACC_PRIVATE);
        }

        Mod(Throwable onScreen, int access) {
            super(DeclaredTest.class.getClassLoader());
            this.onScreen = onScreen;
            this.access = access;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            if (name.equals("testmod.Screen")) {
                asked++;
                if (onScreen instanceof RuntimeException e) throw e;
                throw (Error) onScreen;
            }
            if (!name.equals("testmod.Tile")) throw new ClassNotFoundException(name);
            byte[] b = tile();
            return defineClass(name, b, 0, b.length);
        }

        @Override
        public java.io.InputStream getResourceAsStream(String name) {
            return name.equals("testmod/Tile.class") ? new java.io.ByteArrayInputStream(tile()) : super.getResourceAsStream(name);
        }

        private byte[] tile() {
            ClassWriter cw = new ClassWriter(0);
            cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "testmod/Tile", null, "java/lang/Object", null);
            MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
            init.visitCode();
            init.visitVarInsn(Opcodes.ALOAD, 0);
            init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            init.visitInsn(Opcodes.RETURN);
            init.visitMaxs(1, 1);
            init.visitEnd();
            MethodVisitor id = cw.visitMethod(Opcodes.ACC_PUBLIC, "id", "()I", null, null);
            id.visitCode();
            id.visitLabel(new Label());
            id.visitIntInsn(Opcodes.BIPUSH, 7);
            id.visitInsn(Opcodes.IRETURN);
            id.visitMaxs(1, 1);
            id.visitEnd();
            MethodVisitor open = cw.visitMethod(access, "open", "(Ltestmod/Screen;)V", null, null);
            open.visitCode();
            open.visitInsn(Opcodes.RETURN);
            open.visitMaxs(0, 2);
            open.visitEnd();
            cw.visitEnd();
            return cw.toByteArray();
        }
    }

    private static Error mixinGaveUp() {
        return new MixinTransformerError("An unexpected critical error was encountered", new RuntimeException("Attach error"));
    }

    /** The loader's own words (RuntimeDistCleaner). */
    private static RuntimeException refusedOnAServer() {
        return new RuntimeException("Attempted to load class testmod/Screen for invalid dist DEDICATED_SERVER");
    }

    @Test
    void aClientClassOnAServerIsAnUnloadableType() throws Exception {
        RuntimeException refused = refusedOnAServer();
        Class<?> tile = new Mod(refused, Opcodes.ACC_PUBLIC).loadClass("testmod.Tile");
        assertSame(refused, assertThrows(NoClassDefFoundError.class, () -> Declared.publicMethod(tile, "id")).getCause());
        assertThrows(NoClassDefFoundError.class, () -> Declared.method(tile, "id"));
        assertThrows(NoClassDefFoundError.class, () -> Declared.publicMethods(tile));
        RuntimeException other = new IllegalStateException("something else");
        Class<?> broken = new Mod(other, Opcodes.ACC_PUBLIC).loadClass("testmod.Tile");
        assertSame(other, assertThrows(IllegalStateException.class, () -> Declared.publicMethod(broken, "id")));
    }

    @Test
    void whoOverridesAMethodIsAnsweredWithoutTheOtherMethods() throws Exception {
        for (Throwable t : new Throwable[] {refusedOnAServer(), new NoClassDefFoundError("testmod/Screen"), mixinGaveUp()}) {
            Class<?> tile = new Mod(t, Opcodes.ACC_PUBLIC).loadClass("testmod.Tile");
            assertThrows(Throwable.class, () -> tile.getMethod("id"), "what the plain question does");
            assertSame(tile, Declared.publicOwner(tile, "id"));
            assertSame(Object.class, Declared.publicOwner(tile, "toString"), "inherited");
            assertThrows(NoSuchMethodException.class, () -> Declared.publicOwner(tile, "id", int.class));
            assertThrows(NoSuchMethodException.class, () -> Declared.publicOwner(tile, "open", Object.class), "takes a screen");
        }
        assertSame(java.util.AbstractCollection.class, Declared.publicOwner(java.util.ArrayDeque.class, "containsAll", java.util.Collection.class));
        assertSame(java.util.ArrayDeque.class.getMethod("stream").getDeclaringClass(), Declared.publicOwner(java.util.ArrayDeque.class, "stream"));
        assertSame(java.util.Collection.class, OwnMethods.publicOwner(java.util.ArrayDeque.class, "stream"), "an interface's default");
    }

    interface Plain {
        default void m() {
        }
    }

    interface Closer extends Plain {
        @Override
        default void m() {
        }

        static void s() {
        }
    }

    static class Both implements Plain, Closer {
    }

    static class Lower implements Closer {
    }

    static class LowerFirst extends Lower implements Plain {
    }

    static class Upper implements Plain {
    }

    static class CloserBelow extends Upper implements Closer {
    }

    /** The class files answer as {@link Class#getMethod} does: the most specific interface of those a class has, and no static method of one. */
    @Test
    void theClassFilesNameTheInterfaceJavaNames() throws Exception {
        for (Class<?> c : new Class<?>[] {Both.class, Lower.class, LowerFirst.class, Upper.class, CloserBelow.class}) {
            assertSame(c.getMethod("m").getDeclaringClass(), OwnMethods.publicOwner(c, "m"), c.getSimpleName());
        }
        assertThrows(NoSuchMethodException.class, () -> Both.class.getMethod("s"), "what Java answers");
        assertNull(OwnMethods.publicOwner(Both.class, "s"));
        assertSame(Closer.class, OwnMethods.publicOwner(Closer.class, "s"), "asked of the interface itself");
    }

    @Test
    void theClassFileIsAskedBeforeTheScreenIsAskedForAgain() throws Exception {
        Mod mod = new Mod(refusedOnAServer(), Opcodes.ACC_PUBLIC);
        Class<?> tile = mod.loadClass("testmod.Tile");
        assertSame(tile, Declared.publicOwner(tile, "id"));
        assertEquals(1, mod.asked, "one refusal, and so one line of the loader's in the log");
    }

    @Test
    void mixinsErrorIsAnUnloadableType() throws Exception {
        Error mixin = mixinGaveUp();
        Class<?> tile = new Mod(mixin).loadClass("testmod.Tile");
        assertThrows(MixinTransformerError.class, () -> tile.getDeclaredMethod("id"), "what the plain question does");
        assertSame(mixin, assertThrows(NoClassDefFoundError.class, () -> Declared.method(tile, "id")).getCause());
        assertThrows(NoClassDefFoundError.class, () -> Declared.methods(tile));
    }

    @Test
    void theAskedMethodIsStillFound() throws Exception {
        Mod mod = new Mod(mixinGaveUp());
        Class<?> tile = mod.loadClass("testmod.Tile");
        var id = OwnMethods1201.declared(tile, "id", int.class);
        assertNotNull(id);
        assertEquals(7, OwnMethods1201.invoke(id, tile.getConstructor().newInstance()));
        assertNull(OwnMethods1201.declared(tile, "missing", int.class));
        assertTrue(OwnMethods.declares(tile, "id"));
        assertEquals(2, OwnMethods.of(tile).size());
    }

    @Test
    void theFallbackDoesNotAskForTheScreenAgain() throws Exception {
        Mod mod = new Mod(mixinGaveUp());
        Class<?> tile = mod.loadClass("testmod.Tile");
        assertNotNull(OwnMethods1201.resolved(tile, "id", MethodType.methodType(int.class)));
        assertEquals(0, mod.asked);
    }

    @Test
    void aMethodThatTakesTheScreenItselfIsNotReached() throws Exception {
        Class<?> tile = new Mod(mixinGaveUp()).loadClass("testmod.Tile");
        assertNull(OwnMethods.own(tile, s -> s.name().equals("open")));
    }

    @Test
    void otherErrorsPass() throws Exception {
        for (Error e : new Error[] {new OutOfMemoryError(), new StackOverflowError(), new ThreadDeath()}) {
            Class<?> tile = new Mod(e).loadClass("testmod.Tile");
            assertSame(e, assertThrows(e.getClass(), () -> OwnMethods1201.declared(tile, "id", int.class)));
        }
    }
}
