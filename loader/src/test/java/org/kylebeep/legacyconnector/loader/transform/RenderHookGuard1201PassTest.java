package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.objectweb.asm.Opcodes.*;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A legacy mixin's handler in a render class answers as without the mod once the guard left it out (RenderHookGuard1201Pass). */
class RenderHookGuard1201PassTest {
    private static final String GUARD = RenderHookGuard1201Pass.GUARD;
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/injection/";

    private static ClassNode mixin(String target) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "m/LightMixin";
        n.superName = "java/lang/Object";
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        a.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(a));
        return n;
    }

    /** A static handler that fails as one whose mod's class cannot be initialized does. */
    private static void broken(ClassNode n, String name, String desc, String injector) {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, name, desc, null, null);
        m.instructions.add(new TypeInsnNode(NEW, "java/lang/NoClassDefFoundError"));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new LdcInsnNode("Could not initialize class m.Blocks"));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, "java/lang/NoClassDefFoundError", "<init>", "(Ljava/lang/String;)V", false));
        m.instructions.add(new InsnNode(ATHROW));
        AnnotationNode a = new AnnotationNode(MIXIN + injector + ";");
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of("update"))));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        m.maxLocals = Type.getArgumentsAndReturnSizes(desc) >> 2;
        n.methods.add(m);
    }

    /** Stands in for the runtime guard: leaves out the handler it was told about last. */
    private static ClassNode fakeGuard() {
        ClassNode g = new ClassNode();
        g.version = V17;
        g.access = ACC_PUBLIC;
        g.name = GUARD;
        g.superName = "java/lang/Object";
        g.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC, "any", "Z", null, null));
        g.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC, "told", "I", null, null));
        g.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC, "last", "Ljava/lang/String;", null, null));
        MethodNode failed = new MethodNode(ACC_PUBLIC | ACC_STATIC, "failed", "(Ljava/lang/Throwable;Ljava/lang/String;Ljava/lang/String;)V", null, null);
        failed.instructions.add(new VarInsnNode(ALOAD, 1));
        failed.instructions.add(new FieldInsnNode(PUTSTATIC, GUARD, "last", "Ljava/lang/String;"));
        failed.instructions.add(new InsnNode(ICONST_1));
        failed.instructions.add(new FieldInsnNode(PUTSTATIC, GUARD, "any", "Z"));
        failed.instructions.add(new FieldInsnNode(GETSTATIC, GUARD, "told", "I"));
        failed.instructions.add(new InsnNode(ICONST_1));
        failed.instructions.add(new InsnNode(IADD));
        failed.instructions.add(new FieldInsnNode(PUTSTATIC, GUARD, "told", "I"));
        failed.instructions.add(new InsnNode(RETURN));
        g.methods.add(failed);
        MethodNode dead = new MethodNode(ACC_PUBLIC | ACC_STATIC, "dead", "(Ljava/lang/String;)Z", null, null);
        dead.instructions.add(new VarInsnNode(ALOAD, 0));
        dead.instructions.add(new FieldInsnNode(GETSTATIC, GUARD, "last", "Ljava/lang/String;"));
        dead.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false));
        dead.instructions.add(new InsnNode(IRETURN));
        g.methods.add(dead);
        return g;
    }

    private static Class<?>[] load(ClassNode... nodes) throws ClassNotFoundException {
        var loader = new ClassLoader(RenderHookGuard1201PassTest.class.getClassLoader()) {
            Class<?> define(ClassNode n) {
                ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
                    @Override
                    protected String getCommonSuperClass(String a, String b) {
                        return "java/lang/Object";
                    }
                };
                n.accept(w);
                byte[] bytes = w.toByteArray();
                return defineClass(null, bytes, 0, bytes.length);
            }
        };
        Class<?>[] out = new Class<?>[nodes.length];
        for (int i = 0; i < nodes.length; i++) out[i] = loader.define(nodes[i]);
        return out;
    }

    @Test
    void valueModifierAnswersTheValueItWasHanded() throws Exception {
        ClassNode n = mixin("net/minecraft/client/renderer/LightTexture");
        broken(n, "brightness", "(FJ)F", "ModifyVariable");
        broken(n, "arg", "(ILjava/lang/String;I)Ljava/lang/String;", "ModifyArg");
        broken(n, "hook", "(I)V", "Inject");
        assertEquals(3, RenderHookGuard1201Pass.apply(n, List.of("m"), new ArrayList<>()));
        Class<?>[] c = load(fakeGuard(), n);
        var brightness = c[1].getMethod("brightness", float.class, long.class);
        assertEquals(0.5f, brightness.invoke(null, 0.5f, 7L), "the first failure");
        assertEquals(0.25f, brightness.invoke(null, 0.25f, 7L), "left out: answered at the start");
        assertEquals("v", c[1].getMethod("arg", int.class, String.class, int.class).invoke(null, 1, "v", 2));
        c[1].getMethod("hook", int.class).invoke(null, 1);
        assertEquals(3, c[0].getField("told").getInt(null), "each handler failed once; the second call of the first did not run it");
    }

    @Test
    void onlyLinkageErrorsAreCaught() throws Exception {
        ClassNode n = mixin("net/minecraft/client/gui/Gui");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "hook", "()V", null, null);
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ATHROW));
        m.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(MIXIN + "Inject;")));
        n.methods.add(m);
        RenderHookGuard1201Pass.apply(n, List.of("m"), new ArrayList<>());
        Class<?>[] c = load(fakeGuard(), n);
        var hook = c[1].getMethod("hook");
        assertThrows(InvocationTargetException.class, () -> hook.invoke(null));
    }

    @Test
    void otherTargetsAndHooksWithoutAnAnswerStay() {
        ClassNode server = mixin("net/minecraft/world/entity/Entity");
        broken(server, "hook", "()V", "Inject");
        assertEquals(0, RenderHookGuard1201Pass.apply(server, List.of("m"), new ArrayList<>()));
        ClassNode render = mixin("net/minecraft/client/renderer/GameRenderer");
        broken(render, "redirect", "(F)F", "Redirect");
        broken(render, "modify", "(I)F", "ModifyArg");
        assertEquals(0, RenderHookGuard1201Pass.apply(render, List.of("m"), new ArrayList<>()));
    }

    /** Sinytra Connector's adapter asks for the one instruction behind each argument of a call and ends the mod where there is none (Zenith Renewed). */
    @Test
    void everyArgumentOfACallHasItsInstruction() throws Exception {
        ClassNode n = mixin("net/minecraft/client/gui/Gui");
        broken(n, "wrap", "(IFLcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)V", "Inject");
        broken(n, "value", "(JI)J", "ModifyVariable");
        assertEquals(2, RenderHookGuard1201Pass.apply(n, List.of("m"), new ArrayList<>()));
        for (MethodNode m : n.methods) {
            m.maxStack = 12;
            var frames = new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.SourceInterpreter()).analyze(n.name, m);
            for (int i = 0; i < frames.length; i++) {
                if (!(m.instructions.get(i) instanceof MethodInsnNode call) || frames[i] == null) continue;
                int operands = Type.getArgumentTypes(call.desc).length + (call.getOpcode() == INVOKESTATIC ? 0 : 1);
                for (int k = 1; k <= operands; k++) {
                    assertEquals(1, frames[i].getStack(frames[i].getStackSize() - k).insns.size(), m.name + ": argument of " + call.name);
                }
            }
        }
    }
}
