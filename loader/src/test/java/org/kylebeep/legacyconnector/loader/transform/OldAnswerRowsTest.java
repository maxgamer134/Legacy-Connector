package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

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

/** Table rows for hooks of old mods that nothing called: an explosion's end of a block (1.4.7), a tab's icon by number, an enchantment's whole number (1.5.2). */
class OldAnswerRowsTest implements Opcodes {
    private static final String P7 = "legacyconnector/v1_7_10/net/minecraft/";
    private static final String P6 = "legacyconnector/v1_6_4/facade/net/minecraft/";
    private static final String BLOCK = P7 + "block/Block", ITEM = P7 + "item/Item", WORLD = P7 + "world/World", TAB = P7 + "creativetab/CreativeTabs";
    private static final String BLOWN_OLD = "(L" + WORLD + ";III)V", BLOWN_NEW = "(L" + WORLD + ";IIIL" + P7 + "world/Explosion;)V";

    private static ClassInfo cls(String name) {
        return new ClassInfo(name, "java/lang/Object", List.of(), ACC_PUBLIC);
    }

    private static Hierarchy hierarchy(LegacyVersion version) {
        Map<String, ClassInfo> shim = new HashMap<>();
        ClassInfo block = cls(BLOCK), item = cls(ITEM), tab = cls(TAB), fItem = cls(P6 + "item/Item");
        block.methods.put("onBlockDestroyedByExplosion" + BLOWN_NEW, ACC_PUBLIC);
        block.methods.put("onBlockDestroyedByExplosion" + BLOWN_OLD, ACC_PUBLIC);
        tab.methods.put("getTabIconItem()L" + ITEM + ";", ACC_PUBLIC);
        fItem.methods.put("mcc$get$itemID(L" + ITEM + ";)I", ACC_PUBLIC | ACC_STATIC);
        fItem.methods.put("mcc$fromId(I)L" + ITEM + ";", ACC_PUBLIC | ACC_STATIC);
        for (ClassInfo c : List.of(new ClassInfo("java/lang/Object", null, List.of(), ACC_PUBLIC), block, item, tab, fItem, cls(WORLD), cls(P7 + "world/Explosion"))) shim.put(c.name, c);
        return new Hierarchy(new ShimIndex(shim), null, Map.of(), version);
    }

    private static ClassNode mod(Hierarchy h, String sup, MethodNode method) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = "mod/Own";
        n.superName = sup;
        n.methods.add(method);
        h.addLocal(ClassInfo.of(n));
        return n;
    }

    private static MethodNode find(ClassNode n, String name, String desc) {
        for (MethodNode m : n.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    private static List<String> calls(MethodNode m) {
        var out = new java.util.ArrayList<String>();
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) if (i instanceof MethodInsnNode c) out.add(c.getOpcode() + ":" + c.owner + "." + c.name + c.desc);
        return out;
    }

    /** The mod's own is called with the game's shape, and its super call goes on to the game's: calling the old shape there would come back to the mod. */
    @Test
    void a147BlockHearsOfTheExplosion() {
        Hierarchy h = hierarchy(LegacyVersion.V1_4_7);
        MethodNode own = new MethodNode(ACC_PUBLIC, "onBlockDestroyedByExplosion", BLOWN_OLD, null, null);
        own.maxLocals = own.maxStack = 5;
        for (int i = 0; i < 5; i++) own.instructions.add(new VarInsnNode(i < 2 ? ALOAD : ILOAD, i));
        own.instructions.add(new MethodInsnNode(INVOKESPECIAL, BLOCK, "onBlockDestroyedByExplosion", BLOWN_OLD, false));
        own.instructions.add(new InsnNode(RETURN));
        ClassNode mod = mod(h, BLOCK, own);
        BridgeMethods.apply(mod, h, LegacyVersion.V1_4_7);
        MethodNode bridge = find(mod, "onBlockDestroyedByExplosion", BLOWN_NEW);
        assertNotNull(bridge);
        assertEquals(List.of(INVOKEVIRTUAL + ":mod/Own.onBlockDestroyedByExplosion" + BLOWN_OLD), calls(bridge));
        assertEquals(List.of(INVOKESPECIAL + ":" + BLOCK + ".onBlockDestroyedByExplosion" + BLOWN_NEW), calls(find(mod, "onBlockDestroyedByExplosion", BLOWN_OLD)));
    }

    @Test
    void aTabsIconByNumberIsItsItem() {
        for (LegacyVersion v : List.of(LegacyVersion.V1_6_4, LegacyVersion.V1_5_2, LegacyVersion.V1_4_7)) {
            Hierarchy h = hierarchy(v);
            MethodNode own = new MethodNode(ACC_PUBLIC, "getTabIconItemIndex", "()I", null, null);
            own.maxLocals = own.maxStack = 1;
            own.instructions.add(new InsnNode(ICONST_5));
            own.instructions.add(new InsnNode(IRETURN));
            ClassNode mod = mod(h, TAB, own);
            BridgeMethods.apply(mod, h, v);
            MethodNode bridge = find(mod, "getTabIconItem", "()L" + ITEM + ";");
            assertNotNull(bridge, v.id());
            assertEquals(List.of(INVOKEVIRTUAL + ":mod/Own.getTabIconItemIndex()I", INVOKESTATIC + ":" + P6 + "item/Item.mcc$fromId(I)L" + ITEM + ";"), calls(bridge), v.id());
            assertEquals("getTabIconItemIndex", org.kylebeep.legacyconnector.loader.mapping.ForwardMembers.forVersion(v).method("net/minecraft/creativetab/CreativeTabs", "getTabIconItemIndex", "()I", null),
                    "it is not the icon's metadata");
        }
    }

    @Test
    void anEnchantmentsWholeNumberHasTheOldFactors() {
        String owner = P7 + "enchantment/EnchantmentDamage", old = "(IL" + P7 + "entity/EntityLivingBase;)I";
        for (LegacyVersion v : List.of(LegacyVersion.V1_5_2, LegacyVersion.V1_4_7, LegacyVersion.V1_6_4)) {
            for (int opcode : new int[] {INVOKEVIRTUAL, INVOKESPECIAL}) {
                ClassNode node = new ClassNode();
                node.name = "mod/Own";
                node.superName = owner;
                MethodNode m = new MethodNode(ACC_PUBLIC, "run", "()V", null, null);
                m.instructions.add(new MethodInsnNode(opcode, owner, "calcModifierLiving", old, false));
                node.methods.add(m);
                if (v == LegacyVersion.V1_6_4) { // it had the float form
                    assertEquals(0, ForwardRedirects.apply(node, v));
                    continue;
                }
                assertEquals(1, ForwardRedirects.apply(node, v), v.id());
                var call = (MethodInsnNode) m.instructions.getFirst();
                assertEquals(INVOKESTATIC, call.getOpcode());
                assertEquals("legacyconnector/v1_6_4/forward/Forward152Calls", call.owner);
                assertEquals(opcode == INVOKESPECIAL ? "superCalcModifierLiving" : "calcModifierLiving", call.name);
                assertEquals("(Ljava/lang/Object;IL" + P7 + "entity/EntityLivingBase;)I", call.desc);
            }
        }
    }
}
