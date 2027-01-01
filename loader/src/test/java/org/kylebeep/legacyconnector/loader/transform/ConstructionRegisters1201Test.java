package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/** A register class of a main class's constructor that cannot be loaded does not take the ones after it with it. */
class ConstructionRegisters1201Test {
    private static final String BUS = "net/neoforged/bus/api/IEventBus", API = "legacyconnector/v1_20_1/ForgeApi1201";
    private static final String MAIN = "test/reg/Main", BROKEN = "test/reg/Broken", GOOD = "test/reg/Good";
    private static final String DESC = "(L" + BUS + ";)V";

    @Test
    void theRegistersAfterAFailedOneAreStillAttached() throws Exception {
        byte[] main = main();
        ClassNode node = new ClassNode();
        new ClassReader(main).accept(node, 0);
        assertEquals(3, ConstructionRegisters1201.apply(node, Set.of(MAIN, BROKEN, GOOD)));
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(cw);
        assertEquals(List.of("field", "call"), attach(cw.toByteArray()));
    }

    @SuppressWarnings("unchecked")
    private static List<String> attach(byte[] main) throws Exception {
        Map<String, byte[]> defs = new HashMap<>();
        defs.put(MAIN, main);
        defs.put(BUS, bus());
        defs.put(API, api());
        defs.put(BROKEN, registers(BROKEN, true));
        defs.put(GOOD, registers(GOOD, false));
        ClassLoader loader = new ClassLoader(ConstructionRegisters1201Test.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                synchronized (getClassLoadingLock(name)) {
                    Class<?> c = findLoadedClass(name);
                    if (c != null) return c;
                    byte[] b = defs.get(name.replace('.', '/'));
                    return b == null ? super.loadClass(name, resolve) : defineClass(name, b, 0, b.length);
                }
            }
        };
        Class<?> bus = loader.loadClass(BUS.replace('/', '.'));
        Class<?> api = loader.loadClass(API.replace('/', '.'));
        loader.loadClass(MAIN.replace('/', '.')).getConstructor(bus).newInstance((Object) null);
        return (List<String>) api.getField("DONE").get(null);
    }

    /** {@code Main(IEventBus bus) { once(Broken.REGISTRY, bus); Broken.register(bus); once(Good.REGISTRY, bus); Good.register(bus); }}, as translated. */
    private static byte[] main() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, MAIN, null, "java/lang/Object", null);
        cw.visitAnnotation("Lnet/neoforged/fml/common/Mod;", true).visitEnd();
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", DESC, null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        once(mv, BROKEN);
        once(mv, GOOD);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, GOOD, "register", DESC, false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static void once(MethodVisitor mv, String owner) {
        mv.visitFieldInsn(Opcodes.GETSTATIC, owner, "REGISTRY", "Ljava/lang/String;");
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, API, "registerOnce", "(Ljava/lang/String;L" + BUS + ";)V", false);
    }

    private static byte[] bus() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, BUS, null, "java/lang/Object", null);
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** A register class; the broken one needs a class that is not there. */
    private static byte[] registers(String name, boolean broken) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "REGISTRY", "Ljava/lang/String;", null, null).visitEnd();
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        mv.visitCode();
        if (broken) {
            mv.visitTypeInsn(Opcodes.NEW, "test/reg/Absent");
        } else {
            mv.visitLdcInsn("field");
            mv.visitFieldInsn(Opcodes.PUTSTATIC, name, "REGISTRY", "Ljava/lang/String;");
        }
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "register", DESC, null, null);
        mv.visitCode();
        MethodVisitor call = mv;
        done(call, () -> call.visitLdcInsn("call"));
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static void done(MethodVisitor mv, Runnable value) {
        mv.visitFieldInsn(Opcodes.GETSTATIC, API, "DONE", "Ljava/util/List;");
        value.run();
        mv.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/List", "add", "(Ljava/lang/Object;)Z", true);
        mv.visitInsn(Opcodes.POP);
    }

    /** The layer's two helpers, as the runtime writes them: each attach in its own try. */
    private static byte[] api() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, API, null, "java/lang/Object", null);
        cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "DONE", "Ljava/util/List;", null, null).visitEnd();
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        mv.visitCode();
        mv.visitTypeInsn(Opcodes.NEW, "java/util/ArrayList");
        mv.visitInsn(Opcodes.DUP);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/ArrayList", "<init>", "()V", false);
        mv.visitFieldInsn(Opcodes.PUTSTATIC, API, "DONE", "Ljava/util/List;");
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        helper(cw, "registerOnceContained", "(Ljava/util/function/Supplier;L" + BUS + ";)V", m -> done(m, () -> {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/function/Supplier", "get", "()Ljava/lang/Object;", true);
        }));
        helper(cw, "registerCallContained", "(L" + BUS + ";Ljava/util/function/Consumer;)V", m -> {
            m.visitVarInsn(Opcodes.ALOAD, 1);
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/function/Consumer", "accept", "(Ljava/lang/Object;)V", true);
        });
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static void helper(ClassWriter cw, String name, String desc, Consumer<MethodVisitor> body) {
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, desc, null, null);
        Label start = new Label(), end = new Label(), handler = new Label();
        mv.visitCode();
        mv.visitTryCatchBlock(start, end, handler, "java/lang/LinkageError");
        mv.visitLabel(start);
        body.accept(mv);
        mv.visitLabel(end);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitLabel(handler);
        mv.visitInsn(Opcodes.POP);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
    }
}
