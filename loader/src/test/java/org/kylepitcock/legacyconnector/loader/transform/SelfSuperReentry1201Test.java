package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/**
 * A mod method whose super call of its own name and descriptor a row sends to a static helper: the helper may call the method on the object again, which is
 * the mod's own override (a 1.19.2 geometry's {@code super.getMaterials} recursed until the stack ran out). The loader marks the call and puts a guard at
 * the start of the method that answers a second entry as the super class does.
 */
class SelfSuperReentry1201Test implements Opcodes {
    private static final String CALLS = "org/kylepitcock/legacyconnector/v1_20_1/migrate/SuperCalls";
    private static final String RECIPES = "net/minecraft/world/item/crafting/RecipeManager";
    private static final String SPRITE = "net/minecraft/client/renderer/texture/TextureAtlasSprite";

    private static ClassNode cls(String name, String sup) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = sup;
        return n;
    }

    private static MethodNode method(ClassNode n, String name, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        n.methods.add(m);
        return m;
    }

    private static int count(MethodNode m, String owner, String name) {
        int n = 0;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode c && c.owner.equals(owner) && c.name.equals(name)) n++;
        }
        return n;
    }

    private static void apply(ClassNode node) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h);
    }

    private static void verifies(ClassNode node, MethodNode m) throws Exception {
        m.maxLocals = Math.max(m.maxLocals, 1 + Type.getArgumentsAndReturnSizes(m.desc) / 4 + 2);
        m.maxStack = Math.max(m.maxStack, 16);
        new Analyzer<>(new BasicVerifier()).analyze(node.name, m);
    }

    @Test
    void aSelfSuperCallIsMarkedAndTheMethodGuardedOnce() throws Exception {
        ClassNode node = cls("test/MyRecipes", RECIPES);
        MethodNode replace = method(node, "replaceRecipes", "(Ljava/lang/Iterable;)V");
        for (int i = 0; i < 2; i++) {   // two super calls: still one guard
            replace.instructions.add(new VarInsnNode(ALOAD, 0));
            replace.instructions.add(new VarInsnNode(ALOAD, 1));
            replace.instructions.add(new MethodInsnNode(INVOKESPECIAL, RECIPES, "replaceRecipes", "(Ljava/lang/Iterable;)V", false));
        }
        replace.instructions.add(new InsnNode(RETURN));

        apply(node);

        assertEquals(2, count(replace, CALLS, "enter"), "each redirected super call is marked");
        assertEquals(2, count(replace, CALLS, "exit"));
        assertEquals(1, count(replace, CALLS, "reentered"), "one guard per method");
        assertEquals(1, count(replace, CALLS, "invokeSuper"));
        assertTrue(replace.instructions.getFirst() instanceof VarInsnNode, "the guard is the first thing the method does");
        LdcInsnNode owner = null;
        for (AbstractInsnNode in : replace.instructions) {
            if (in instanceof LdcInsnNode l && l.cst instanceof Type t && t.getSort() == Type.OBJECT) owner = l;
        }
        assertNotNull(owner, "the class is a constant, so renames of later stages reach it");
        assertEquals("test/MyRecipes", ((Type) owner.cst).getInternalName());
        verifies(node, replace);
    }

    @Test
    void aPrimitiveMethodIsBoxedAndUnboxed() throws Exception {
        ClassNode node = cls("test/MySprite", SPRITE);
        MethodNode u = method(node, "getUOffset", "(F)F");
        u.instructions.add(new VarInsnNode(ALOAD, 0));
        u.instructions.add(new VarInsnNode(FLOAD, 1));
        u.instructions.add(new MethodInsnNode(INVOKESPECIAL, SPRITE, "getUOffset", "(F)F", false));
        u.instructions.add(new InsnNode(FRETURN));

        apply(node);

        assertEquals(1, count(u, CALLS, "reentered"));
        assertEquals(1, count(u, "java/lang/Float", "valueOf"));
        assertEquals(1, count(u, "java/lang/Float", "floatValue"));
        verifies(node, u);
    }

    @Test
    void aSuperCallOfAnotherMethodGetsNoGuard() {
        ClassNode node = cls("test/OtherRecipes", RECIPES);
        MethodNode other = method(node, "reload", "(Ljava/lang/Iterable;)V");
        other.instructions.add(new VarInsnNode(ALOAD, 0));
        other.instructions.add(new VarInsnNode(ALOAD, 1));
        other.instructions.add(new MethodInsnNode(INVOKESPECIAL, RECIPES, "replaceRecipes", "(Ljava/lang/Iterable;)V", false));
        other.instructions.add(new InsnNode(RETURN));

        apply(node);

        assertEquals(0, count(other, CALLS, "reentered"), "another method's super call cannot come back to this one");
    }
}
