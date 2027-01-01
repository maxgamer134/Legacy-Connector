package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** An {@code @Inject} at the end of a constructor 1.21.1 replaced moves to the constructor that replaced it (#659). */
class ReplacedConstructorTest {
    private static final String CI = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";

    private static HostIndex host(String... constructors) {
        return new HostIndex() {
            @Override public boolean hasClass(String owner) { return owner.startsWith("net/minecraft/"); }
            @Override public Lookup methods(String owner, String name) { return new Lookup(List.of(constructors), List.of(constructors), true); }
            @Override public Boolean isStatic(String owner, String name, String desc) { return false; }
            @Override public Boolean hasField(String owner, String name) { return null; }
        };
    }

    private static AnnotationNode inject(String selector) {
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "RETURN"));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(selector)), "at", new ArrayList<>(List.of(at))));
        return a;
    }

    /** {@code void hook(float scale, boolean slim, CallbackInfo ci) { this.scale = scale; this.slim = slim; }} */
    private static MethodNode reading() {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "hook", "(FZ" + CI + ")V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.FLOAD, 1));
        m.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, "example/Hooked", "scale", "F"));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.ILOAD, 2));
        m.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, "example/Hooked", "slim", "Z"));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 2;
        m.maxLocals = 4;
        return m;
    }

    private static boolean apply(MethodNode m, AnnotationNode a, HostIndex host) {
        return ReplacedConstructor.apply(m, List.of(a), List.of("net/minecraft/client/model/PlayerModel"), host, "id", new InjectionRepair.Counts());
    }

    @Test
    void oldPrimitivesComeFromTheArgumentOfTheSameTypeElseZero() throws Exception {
        MethodNode hook = reading();
        AnnotationNode a = inject("<init>");
        assertTrue(apply(hook, a, host("(Ljava/lang/Object;Z)V")));
        assertEquals("(Ljava/lang/Object;Z" + CI + ")V", hook.desc);
        assertArrayEquals(new Object[] {"<init>(Ljava/lang/Object;Z)V"}, ((List<?>) a.values.get(1)).toArray());

        hook.desc = hook.desc.replace(CI, "Ljava/lang/Object;"); // Mixin is not on the class path of the tests
        ClassNode node = new ClassNode();
        node.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "example/Hooked", null, "java/lang/Object", null);
        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "scale", "F", null, 7F));
        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "slim", "Z", null, null));
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(init);
        node.methods.add(hook);
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        node.accept(w);
        byte[] bytes = w.toByteArray();
        Class<?> c = new ClassLoader(getClass().getClassLoader()) {
            Class<?> define() {
                return defineClass("example.Hooked", bytes, 0, bytes.length);
            }
        }.define();
        Object o = c.getConstructor().newInstance();
        var method = java.util.Arrays.stream(c.getMethods()).filter(x -> x.getName().equals("hook")).findFirst().orElseThrow();
        c.getField("scale").setFloat(o, 7F);
        method.invoke(o, null, true, null);
        assertEquals(0F, c.getField("scale").getFloat(o));
        assertTrue(c.getField("slim").getBoolean(o));
    }

    @Test
    void aHandlerThatReadsNothingTakesTheCallbackAlone() {
        MethodNode hook = new MethodNode(Opcodes.ACC_PRIVATE, "hook", "(Ljava/util/function/Function;FFII" + CI + ")V", null, null);
        hook.instructions.add(new InsnNode(Opcodes.RETURN));
        hook.maxLocals = 7;
        AnnotationNode a = inject("<init>(Ljava/util/function/Function;FFII)V");
        assertTrue(apply(hook, a, host("(Ljava/lang/Object;)V", "(Ljava/lang/Object;Ljava/util/function/Function;)V")));
        assertEquals("(" + CI + ")V", hook.desc);
        assertArrayEquals(new Object[] {"<init>(Ljava/lang/Object;Ljava/util/function/Function;)V"}, ((List<?>) a.values.get(1)).toArray());
    }

    @Test
    void whatOtherRepairsOrNobodyCanDoIsLeft() {
        // the old arguments are still there, with one more: not a replaced constructor
        assertFalse(apply(reading(), inject("<init>"), host("(FZI)V")));
        // two constructors of which neither leads to the other
        assertFalse(apply(reading(), inject("<init>"), host("(Ljava/lang/Object;)V", "(Ljava/lang/String;)V")));
        // an old object the handler reads
        MethodNode object = new MethodNode(Opcodes.ACC_PRIVATE, "hook", "(Ljava/lang/String;" + CI + ")V", null, null);
        object.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        object.instructions.add(new InsnNode(Opcodes.POP));
        object.instructions.add(new InsnNode(Opcodes.RETURN));
        assertFalse(apply(object, inject("<init>"), host("(Ljava/lang/Object;)V")));
        assertEquals(Type.getMethodDescriptor(Type.VOID_TYPE, Type.getType(String.class), Type.getType(CI)), object.desc);
    }
}
