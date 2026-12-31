package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** An override that calls super reaches the game's method, not itself again through the method generated for 1.21.1 (a mount's controlling passenger). */
class BridgedSuperCallTest {
    private static final String ENTITY = "net/minecraft/world/entity/Entity";

    /** A grid that implements the game's interface itself and passes the placing on: to the interface's own method, not to the grid again without end. */
    @Test
    void aSuperCallOfAnInterfacesMethodStaysOne() {
        String place = "net/minecraft/recipebook/PlaceRecipe", crafting = "Lnet/minecraft/world/item/crafting/";
        for (String source : List.of("1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1")) {
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "placeRecipe", "(III" + crafting + "Recipe;Ljava/util/Iterator;I)V", null, null);
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            for (int i = 1; i <= 6; i++) m.instructions.add(new VarInsnNode(i == 4 || i == 5 ? Opcodes.ALOAD : Opcodes.ILOAD, i));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, place, m.name, m.desc, true));
            m.instructions.add(new InsnNode(Opcodes.RETURN));
            m.maxStack = 7;
            m.maxLocals = 7;
            ClassNode node = new ClassNode();
            node.version = Opcodes.V1_8;
            node.access = Opcodes.ACC_PUBLIC;
            node.name = "mod/Grid";
            node.superName = "java/lang/Object";
            node.interfaces.add(place);
            node.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(node);
            Mc1201Migration.apply(node, h, Mc1201Tables.forSource(source));
            var onward = node.methods.stream().flatMap(x -> Arrays.stream(x.instructions.toArray())).filter(i -> i instanceof MethodInsnNode)
                    .map(i -> (MethodInsnNode) i).filter(c -> c.owner.equals(place) || c.owner.endsWith("LinkGaps1192")).toList();
            assertEquals(1, onward.size(), source);
            assertEquals(Opcodes.INVOKESPECIAL, onward.get(0).getOpcode(), source);
            assertEquals("(III" + crafting + "RecipeHolder;Ljava/util/Iterator;I)V", onward.get(0).desc, source);
        }
    }

    @Test
    void theGeneratedMethodPassesASuperCallOn() {
        for (String source : List.of("1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.18.2", "1.19.2")) {
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "getControllingPassenger", "()L" + ENTITY + ";", null, null);
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, ENTITY, m.name, m.desc, false));
            m.instructions.add(new InsnNode(Opcodes.ARETURN));
            m.maxStack = 2;
            m.maxLocals = 1;
            ClassNode node = new ClassNode();
            node.version = Opcodes.V1_8;
            node.access = Opcodes.ACC_PUBLIC;
            node.name = "mod/Mount";
            node.superName = ENTITY;
            node.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(node);
            Mc1201Migration.apply(node, h, Mc1201Tables.forSource(source));
            var generated = node.methods.stream().filter(x -> x.name.equals("getControllingPassenger") && x.desc.endsWith("LivingEntity;")).toList();
            assertEquals(1, generated.size(), source);
            var calls = Arrays.stream(generated.get(0).instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> (MethodInsnNode) i).toList();
            assertTrue(calls.stream().anyMatch(c -> c.name.equals("forward") && c.owner.endsWith("SuperCalls")), source);
            assertTrue(calls.stream().anyMatch(c -> c.getOpcode() == Opcodes.INVOKESPECIAL && c.owner.equals(ENTITY)), source);
        }
    }
}
