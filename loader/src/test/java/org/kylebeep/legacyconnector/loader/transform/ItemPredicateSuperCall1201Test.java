package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A mod's own item predicate that asks {@code super.matches(stack)}, translated and run: the game's answer once, not the mod's method for ever. */
class ItemPredicateSuperCall1201Test implements Opcodes {
    private static final String CRIT = "net/minecraft/advancements/critereon/", PRED = CRIT + "ItemPredicate", INTS = CRIT + "MinMaxBounds$Ints";
    private static final String PARTS = "net/minecraft/core/component/DataComponentPredicate", STACK = "net/minecraft/world/item/ItemStack", ASK = "(L" + STACK + ";)Z";

    private static ClassNode cls(String name, String sup) {
        var n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC | ACC_SUPER;
        n.name = name;
        n.superName = sup;
        return n;
    }

    private static MethodNode method(ClassNode n, int access, String name, String desc) {
        var m = new MethodNode(access, name, desc, null, null);
        n.methods.add(m);
        return m;
    }

    private static void constructor(ClassNode n, String desc) {
        var m = method(n, ACC_PUBLIC, "<init>", desc);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, n.superName, "<init>", "()V", false));
        m.instructions.add(new InsnNode(RETURN));
    }

    /** A predicate of a mod; {@code matches} counts its calls and answers what its super class does. */
    private static ClassNode predicate(String name, String sup, boolean matches) {
        var n = cls(name, sup);
        constructor(n, "()V");
        if (!matches) return n;
        n.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC, "asked", "I", null, null));
        var m = method(n, ACC_PUBLIC, "matches", ASK);
        m.instructions.add(new FieldInsnNode(GETSTATIC, name, "asked", "I"));
        m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new InsnNode(IADD));
        m.instructions.add(new FieldInsnNode(PUTSTATIC, name, "asked", "I"));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        // the names are mapped before the migration, by the class a call names and whatever its kind
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, sup, Mc1201Tables.get().renamedMember(sup, "matches", ASK), ASK, false));
        m.instructions.add(new InsnNode(IRETURN));
        return n;
    }

    private static byte[] written(ClassNode n) {
        var w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        n.accept(w);
        return w.toByteArray();
    }

    /** 1.21.1's classes as far as the stand-in asks for them: the predicate's {@code test} answers {@code answer}. */
    private static Map<String, byte[]> game(boolean answer) {
        var out = new HashMap<String, byte[]>();
        var pred = cls(PRED, "java/lang/Object");
        constructor(pred, "(Ljava/util/Optional;L" + INTS + ";L" + PARTS + ";Ljava/util/Map;)V");
        var test = method(pred, ACC_PUBLIC, "test", ASK);
        test.instructions.add(new InsnNode(answer ? ICONST_1 : ICONST_0));
        test.instructions.add(new InsnNode(IRETURN));
        var ints = cls(INTS, "java/lang/Object");
        ints.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC, "ANY", "L" + INTS + ";", null, null));
        var parts = cls(PARTS, "java/lang/Object");
        parts.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC, "EMPTY", "L" + PARTS + ";", null, null));
        for (var n : new ClassNode[] {pred, ints, parts, cls(STACK, "java/lang/Object")}) out.put(n.name, written(n));
        return out;
    }

    /** The predicate {@code mod[last]} asked by the game through {@code test}, after the translation of all of them. */
    private static void asksOnce(boolean answer, ClassNode... mod) throws Exception {
        var h = new Mc1201Hierarchy();
        for (var n : mod) h.add(n);
        var counts = new Mc1201Migration.Counts();
        // the last first: its parent still extends the game's class then
        for (int i = mod.length - 1; i >= 0; i--) counts.add(Mc1201Migration.apply(mod[i], h));
        var classes = game(answer);
        for (var n : mod) classes.put(n.name, written(n));
        for (String standIn : counts.itemPredicateStandIns) classes.put(standIn, ItemPredicateStandIn1201.generate(standIn));
        var loader = new ClassLoader(null) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                // the stand-in's constructors name the loader's own libraries
                if (name.startsWith("com.google.gson.")) return Class.forName(name);
                byte[] b = classes.get(name.replace('.', '/'));
                if (b == null) throw new ClassNotFoundException(name);
                return defineClass(name, b, 0, b.length);
            }
        };
        var type = loader.loadClass(mod[mod.length - 1].name.replace('/', '.'));
        var test = loader.loadClass(PRED.replace('/', '.')).getMethod("test", loader.loadClass(STACK.replace('/', '.')));
        assertEquals(answer, test.invoke(type.getConstructor().newInstance(), (Object) null));
        assertEquals(1, type.getField("asked").getInt(null));
    }

    @Test
    void theNamesAreMappedFirst() {
        assertEquals("test", Mc1201Tables.get().renamedMember(PRED, "matches", ASK));
        assertEquals("matches", Mc1201Tables.get().renamedMember("test/Base", "matches", ASK));
    }

    @Test
    void ofItsOwn() throws Exception {
        asksOnce(true, predicate("test/Shears", PRED, true));
        asksOnce(false, predicate("test/Shears", PRED, true));
    }

    @Test
    void belowAnotherOfTheMod() throws Exception {
        asksOnce(true, predicate("test/Base", PRED, false), predicate("test/Shears", "test/Base", true));
        asksOnce(false, predicate("test/Base", PRED, true), predicate("test/Shears", "test/Base", true));
    }
}
