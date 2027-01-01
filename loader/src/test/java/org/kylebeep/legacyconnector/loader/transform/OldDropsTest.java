package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * What a player drops, by the version the mod was written for. 1.3.2 to 1.6.4: {@code dropPlayerItem} posts Forge's toss event,
 * {@code dropPlayerItemWithRandomChoice} is the bare drop with its scatter. 1.7.10: the second name posts the event. 1.2.5 and older: no event at all.
 */
class OldDropsTest implements Opcodes {
    private static final String P = "legacyconnector/v1_7_10/net/minecraft/";
    private static final String PLAYER = P + "entity/player/EntityPlayer", SERVER_PLAYER = P + "entity/player/EntityPlayerMP";
    private static final String STACK = "L" + P + "item/ItemStack;", DROPPED = "L" + P + "entity/item/EntityItem;";
    private static final String TOSS = "(" + STACK + ")" + DROPPED, CHOICE = "(" + STACK + "Z)" + DROPPED, RAW = "(" + STACK + "ZZ)" + DROPPED;
    private static final List<LegacyVersion> OLD = List.of(LegacyVersion.V1_6_4, LegacyVersion.V1_5_2, LegacyVersion.V1_4_7);

    private static Hierarchy hierarchy(LegacyVersion version) {
        Map<String, ClassInfo> shim = new HashMap<>();
        ClassInfo player = new ClassInfo(PLAYER, "java/lang/Object", List.of(), ACC_PUBLIC);
        player.methods.put("dropPlayerItemWithRandomChoice" + CHOICE, ACC_PUBLIC);
        player.methods.put("func_146097_a" + RAW, ACC_PUBLIC);
        for (ClassInfo c : List.of(new ClassInfo("java/lang/Object", null, List.of(), ACC_PUBLIC), player,
                new ClassInfo(SERVER_PLAYER, PLAYER, List.of(), ACC_PUBLIC), new ClassInfo(P + "item/ItemStack", "java/lang/Object", List.of(), ACC_PUBLIC),
                new ClassInfo(P + "entity/item/EntityItem", "java/lang/Object", List.of(), ACC_PUBLIC))) shim.put(c.name, c);
        return new Hierarchy(new ShimIndex(shim), null, Map.of(), version);
    }

    /** A mod class whose method makes one call on {@code owner}: with the receiver, a stack and, for {@link #CHOICE}, "scatter" on the stack. */
    private static ClassNode caller(String owner, String name, String desc) {
        ClassNode node = new ClassNode();
        node.name = "mod/Drops";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "drop", "(L" + owner + ";" + STACK + ")V", null, null);
        m.maxLocals = 2;
        m.maxStack = 3;
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        if (desc.startsWith("(L")) m.instructions.add(new VarInsnNode(ALOAD, 1));
        if (desc.equals(CHOICE)) m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, owner, name, desc));
        if (!desc.endsWith("V")) m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        node.methods.add(m);
        return node;
    }

    /** The passes in the transformer's order; {@code before13}: the jar was a 1.2.5 one, hosted as 1.4.7. */
    private static ClassNode translate(ClassNode node, Hierarchy h, LegacyVersion version, boolean before13) {
        if (before13) Pre13Drops.apply(node, h);
        BridgeMethods.apply(node, h, version);
        ForwardCalls.apply(node, h, version);
        return node;
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode c) out.add(c.name + c.desc);
        return out;
    }

    /** The constants pushed by the method, in order. */
    private static List<Integer> flags(MethodNode m) {
        List<Integer> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) if (i.getOpcode() == ICONST_0 || i.getOpcode() == ICONST_1) out.add(i.getOpcode() - ICONST_0);
        return out;
    }

    @Test
    void theBareDropOfOldModsStaysBareAndScattered() {
        for (LegacyVersion v : OLD) for (String owner : List.of(PLAYER, SERVER_PLAYER)) {
            MethodNode m = translate(caller(owner, "dropPlayerItemWithRandomChoice", CHOICE), hierarchy(v), v, false).methods.get(0);
            assertEquals(List.of("func_146097_a" + RAW), calls(m), v.id());
            assertEquals(List.of(1, 0), flags(m), v.id() + ": scatter as asked, no thrower");
        }
    }

    @Test
    void theTossOfOldModsPostsTheEvent() {
        for (LegacyVersion v : OLD) {
            MethodNode m = translate(caller(PLAYER, "dropPlayerItem", TOSS), hierarchy(v), v, false).methods.get(0);
            assertEquals(List.of("dropPlayerItemWithRandomChoice" + CHOICE), calls(m), v.id());
            List<Integer> pushed = flags(m);
            assertEquals(1, pushed.size(), v.id());
            assertEquals(0, pushed.get(0), v.id() + ": thrown forward");
        }
    }

    @Test
    void a1710ModKeepsTheEvent() {
        for (LegacyVersion v : List.of(LegacyVersion.V1_7_10, LegacyVersion.V1_7_2)) {
            MethodNode m = translate(caller(PLAYER, "dropPlayerItemWithRandomChoice", CHOICE), hierarchy(v), v, false).methods.get(0);
            assertEquals(List.of("dropPlayerItemWithRandomChoice" + CHOICE), calls(m), v.id());
        }
    }

    @Test
    void before13NothingPostsTheEvent() {
        LegacyVersion v = LegacyVersion.V1_4_7;
        MethodNode toss = translate(caller(PLAYER, "dropPlayerItem", TOSS), hierarchy(v), v, true).methods.get(0);
        assertEquals(List.of("func_146097_a" + RAW), calls(toss));
        assertEquals(List.of(0, 0), flags(toss));
        MethodNode choice = translate(caller(PLAYER, "dropPlayerItemWithRandomChoice", CHOICE), hierarchy(v), v, true).methods.get(0);
        assertEquals(List.of("func_146097_a" + RAW), calls(choice));
        assertEquals(List.of(1, 0), flags(choice));
        assertEquals(List.of("mcc125$dropHeld()" + DROPPED), calls(translate(caller(PLAYER, "mcc125$dropItem", "()" + DROPPED), hierarchy(v), v, true).methods.get(0)));
        assertEquals(List.of("mcc125$dropItem()" + DROPPED), calls(translate(caller(PLAYER, "mcc125$dropItem", "()" + DROPPED), hierarchy(v), v, false).methods.get(0)), "1.3.2");
    }

    /** 1.0 and 1.1: the drop key's method returned nothing, the shim's returns the item. */
    @Test
    void theHeldDropWithoutAResultLeavesNothingOnTheStack() {
        LegacyVersion v = LegacyVersion.V1_4_7;
        MethodNode m = translate(caller(PLAYER, "mcc125$dropItem", "()V"), hierarchy(v), v, true).methods.get(0);
        assertEquals(List.of("mcc125$dropHeld()" + DROPPED), calls(m));
        List<Integer> codes = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) codes.add(i.getOpcode());
        assertEquals(List.of(ALOAD, INVOKEVIRTUAL, POP, RETURN), codes);
    }

    /** A mod's own player (a machine's) that overrides the drop is asked by both ways, and its super call is the bare drop. */
    @Test
    void anOverrideOfTheBareDropIsReached() {
        LegacyVersion v = LegacyVersion.V1_6_4;
        Hierarchy h = hierarchy(v);
        ClassNode own = new ClassNode();
        own.version = V1_8;
        own.name = "mod/Machine";
        own.superName = PLAYER;
        MethodNode drop = new MethodNode(ACC_PUBLIC, "dropPlayerItemWithRandomChoice", CHOICE, null, null);
        drop.maxLocals = drop.maxStack = 3;
        drop.instructions.add(new VarInsnNode(ALOAD, 0));
        drop.instructions.add(new VarInsnNode(ALOAD, 1));
        drop.instructions.add(new VarInsnNode(ILOAD, 2));
        drop.instructions.add(new MethodInsnNode(INVOKESPECIAL, PLAYER, "dropPlayerItemWithRandomChoice", CHOICE, false));
        drop.instructions.add(new InsnNode(ARETURN));
        own.methods.add(drop);
        h.addLocal(ClassInfo.of(own));
        translate(own, h, v, false);
        assertEquals(List.of("func_146097_a" + RAW), calls(drop));
        List<MethodNode> bridges = own.methods.stream().filter(m -> m.name.equals("func_146097_a") && m.desc.equals(RAW)).toList();
        assertEquals(1, bridges.size());
        assertEquals(List.of("dropPlayerItemWithRandomChoice" + CHOICE), calls(bridges.get(0)));
        MethodNode user = translate(caller("mod/Machine", "dropPlayerItemWithRandomChoice", CHOICE), h, v, false).methods.get(0);
        assertEquals(List.of("dropPlayerItemWithRandomChoice" + CHOICE), calls(user));
        ClassNode toss = caller("mod/Machine", "dropPlayerItem", TOSS);
        assertTrue(ForwardCalls.apply(toss, h, v) == 1);
        assertEquals(List.of("dropPlayerItemWithRandomChoice" + CHOICE), calls(toss.methods.get(0)));
    }
}
