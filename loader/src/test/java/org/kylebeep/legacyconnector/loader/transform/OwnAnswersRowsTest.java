package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Methods a helper stands for now: a call asks the mod's own method, {@code super} the game's answer and never the mod's method again. */
class OwnAnswersRowsTest {
    private static final String P = "org/kylebeep/legacyconnector/", LIVING = "Lnet/minecraft/world/entity/LivingEntity;", STACK = "Lnet/minecraft/world/item/ItemStack;";
    private static final String PLAYER = "Lnet/minecraft/world/entity/player/Player;", HAND = "Lnet/minecraft/world/InteractionHand;";

    private static ClassNode subclass(String source, String owner, String name, String desc) {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V1_8;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "mod/Sub";
        n.superName = owner;
        MethodNode own = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
        call(own, Opcodes.INVOKESPECIAL, owner, name, desc, 1);
        MethodNode ask = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "ask", "(L" + owner + ";" + desc.substring(1), null, null);
        call(ask, Opcodes.INVOKEVIRTUAL, owner, name, desc, 1);
        n.methods.addAll(List.of(own, ask));
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource(source));
        return n;
    }

    private static void call(MethodNode m, int opcode, String owner, String name, String desc, int slot) {
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new MethodInsnNode(opcode, owner, name, desc, false));
        m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(Opcodes.IRETURN)));
        m.maxStack = m.maxLocals = slot + 1;
    }

    private static List<String> calls(ClassNode n, String method, String desc) {
        MethodNode m = n.methods.stream().filter(x -> x.name.equals(method) && x.desc.equals(desc)).findFirst().orElseThrow();
        return Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode).map(i -> ((MethodInsnNode) i).owner + "." + ((MethodInsnNode) i).name).toList();
    }

    private static ClassNode check(String source, String owner, String name, String desc, String helper, String asked) {
        ClassNode n = subclass(source, owner, name, desc);
        // the loader marks a super call around the helper (SuperCalls); of the helper only the game's answer may be asked
        assertEquals(List.of(P + helper + "." + asked + "Super"), calls(n, name, desc).stream().filter(c -> c.startsWith(P + helper + ".")).toList(), source + " super");
        assertEquals(List.of(P + helper + "." + asked), calls(n, "ask", "(L" + owner + ";" + desc.substring(1)), source + " call");
        return n;
    }

    @Test
    void theReachOfAMob() {
        for (String source : List.of("1.18.2", "1.19.2", "1.20.1")) {
            check(source, "net/minecraft/world/entity/Mob", "getMeleeAttackRangeSqr", "(" + LIVING + ")D", "v1_18_2/migrate/WorldMembers1182", "meleeAttackRangeSqr");
        }
    }

    @Test
    void theTickDelayOfABlock() {
        for (String source : List.of("1.13.2", "1.14.4", "1.15.2")) {
            check(source, "net/minecraft/world/level/block/Block", "getTickDelay", "(Lnet/minecraft/world/level/LevelReader;)I", "v1_15_2/migrate/Misc1152", "tickDelay");
        }
        check("1.16.5", "net/minecraft/world/level/block/Block", "getTickDelay", "(Lnet/minecraft/world/level/LevelReader;)I", "v1_15_2/migrate/Misc1152", "tickDelay1165");
    }

    @Test
    void feedingAnAnimalAsksItsOwnMethod() {
        String now = "(" + PLAYER + HAND + STACK + ")V";
        for (String source : List.of("1.13.2", "1.14.4", "1.15.2", "1.16.5")) {
            ClassNode n = check(source, "net/minecraft/world/entity/animal/Animal", "usePlayerItem", "(" + PLAYER + STACK + ")V", "v1_16_5/migrate/EntityAi1165", "usePlayerItem");
            assertEquals(1, calls(n, "usePlayerItem", now).stream().filter("mod/Sub.usePlayerItem"::equals).count(), source + " the game's call");
        }
    }

    @Test
    void aDamageSourceAsksTheStandInForSuper() {
        String source = "net/minecraft/world/damagesource/DamageSource";
        ClassNode n = new ClassNode();
        n.version = Opcodes.V1_8;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "mod/Infection";
        n.superName = source;
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(Ljava/lang/String;)V", null, null);
        call(init, Opcodes.INVOKESPECIAL, source, "<init>", "(Ljava/lang/String;)V", 1);
        MethodNode own = new MethodNode(Opcodes.ACC_PUBLIC, "isBypassArmor", "()Z", null, null);
        call(own, Opcodes.INVOKESPECIAL, source, "isBypassArmor", "()Z", 1);
        n.methods.addAll(List.of(init, own));
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource("1.16.5"));
        assertEquals(P + "v1_19_2/migrate/LegacyDamageSource1192", n.superName);
        assertEquals(List.of(n.superName + ".isBypassArmor"), calls(n, "isBypassArmor", "()Z"));
    }
}
