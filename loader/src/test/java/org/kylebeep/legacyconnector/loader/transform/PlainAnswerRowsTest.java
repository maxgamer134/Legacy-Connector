package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** Which versions' mods get the older answer of a plain call ({@code PlainAnswers1192}), and that the later ones keep today's. */
class PlainAnswerRowsTest implements Opcodes {
    private static final String OLD = "org/kylebeep/legacyconnector/v1_19_2/migrate/PlainAnswers1192.", NAME = "net/minecraft/resources/ResourceLocation";
    private static final List<String> UP_TO_1192 = List.of("1.13.2", "1.14.4", "1.15.2", "1.16.1", "1.16.5", "1.17.1", "1.18.1", "1.18.2", "1.19.2");

    private static List<String> after(String version, String superName, boolean constructor, AbstractInsnNode... body) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = "test/Caller";
        n.superName = superName;
        MethodNode m = new MethodNode(ACC_PUBLIC, constructor ? "<init>" : "test", "()V", null, null);
        for (AbstractInsnNode in : body) m.instructions.add(in);
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 10;
        m.maxLocals = 1;
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.loadChain(ForwardStage.chainFrom(version)));
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode call) out.add(call.owner + "." + call.name + call.desc);
        return out;
    }

    private static List<String> call(String version, String owner, String name, String desc) {
        List<AbstractInsnNode> body = new ArrayList<>();
        for (Type t : Type.getArgumentTypes(desc)) body.add(new InsnNode(t == Type.LONG_TYPE ? LCONST_0 : ICONST_0));
        body.add(new MethodInsnNode(INVOKESTATIC, owner, name, desc, false));
        return after(version, "java/lang/Object", false, body.toArray(AbstractInsnNode[]::new));
    }

    @Test
    void clampUntil1193() {
        String mth = "net/minecraft/util/Mth";
        for (String v : UP_TO_1192) {
            assertEquals(List.of(OLD + "clamp(III)I"), call(v, mth, "clamp", "(III)I"), v);
            assertEquals(List.of(OLD + "clamp(JJJ)J"), call(v, mth, "clamp", "(JJJ)J"), v);
        }
        assertEquals(List.of(OLD + "clamp(III)I"), call("1.19.3", mth, "clamp", "(III)I"));
        assertEquals(List.of(OLD + "clamp(JJJ)J"), call("1.19.3", mth, "clamp", "(JJJ)J"));
        for (String v : List.of("1.19.4", "1.20.1")) assertEquals(List.of(mth + ".clamp(III)I"), call(v, mth, "clamp", "(III)I"), v);
    }

    @Test
    void timeUntil1192() {
        String util = "net/minecraft/util/StringUtil", desc = "(I)Ljava/lang/String;";
        for (String v : UP_TO_1192) assertEquals(List.of(OLD + "formatTickDuration" + desc), call(v, util, "formatTickDuration", desc), v);
        for (String v : List.of("1.19.3", "1.19.4", "1.20.1")) {
            assertEquals(List.of("org/kylebeep/legacyconnector/v1_20_1/migrate/MiddleCompat.formatTickDuration" + desc), call(v, util, "formatTickDuration", desc), v);
        }
    }

    @Test
    void emptyNamespaceUntil1192() {
        String two = "(Ljava/lang/String;Ljava/lang/String;)V", namespace = OLD + "namespace(Ljava/lang/String;)Ljava/lang/String;";
        for (boolean itself : new boolean[] {false, true}) {
            for (String v : UP_TO_1192) assertEquals(List.of(namespace, NAME + ".<init>" + two), named(v, itself, two), v + itself);
            for (String v : List.of("1.19.3", "1.19.4", "1.20.1")) assertEquals(List.of(NAME + ".<init>" + two), named(v, itself, two), v + itself);
        }
    }

    /** {@code new ResourceLocation(a, b)}, or {@code super(a, b)} of a mod's own. */
    private static List<String> named(String version, boolean itself, String desc) {
        List<AbstractInsnNode> body = new ArrayList<>();
        if (itself) body.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        else body.add(new TypeInsnNode(NEW, NAME));
        body.add(new InsnNode(ACONST_NULL));
        body.add(new InsnNode(ACONST_NULL));
        body.add(new MethodInsnNode(INVOKESPECIAL, NAME, "<init>", desc, false));
        if (!itself) body.add(new InsnNode(POP));
        return after(version, itself ? NAME : "java/lang/Object", itself, body.toArray(AbstractInsnNode[]::new));
    }
}
