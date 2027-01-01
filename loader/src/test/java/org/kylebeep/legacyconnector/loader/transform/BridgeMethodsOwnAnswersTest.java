package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.ForwardMembers;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Methods of mods for 1.6.4, 1.5.2 and 1.4.7 the game of that version asked and the 1.7.10 shim asks for in another shape: the shim's question reaches the mod's
 * method, its {@code super} call reaches the shim's default, and another class's call reaches the override.
 */
class BridgeMethodsOwnAnswersTest implements Opcodes {
    private static final String N = "legacyconnector/v1_7_10/net/minecraft/", OWN = "legacyconnector/v1_6_4/net/minecraft/";
    private static final String BLOCK = N + "block/Block", WORLD = N + "world/World", ACCESS = N + "world/IBlockAccess", LIVING = N + "entity/EntityLivingBase",
            ENTITY = N + "entity/Entity", PLAYER = N + "entity/player/EntityPlayer", ITEM = N + "item/Item", STACK = N + "item/ItemStack", ICON = N + "util/IIcon",
            SOURCE = N + "util/DamageSource", CHAT = N + "util/IChatComponent", MESSAGE = OWN + "util/ChatMessageComponent", SENDER = N + "command/ICommandSender",
            VEC = N + "util/Vec3", LIGHT = N + "world/EnumSkyBlock", BOSS = N + "entity/boss/IBossDisplayData", FACADE = "legacyconnector/v1_6_4/facade/net/minecraft/block/Block",
            DIRECTION = "legacyconnector/v1_7_10/net/minecraftforge/common/util/ForgeDirection", CHATS = "org/kylebeep/legacyconnector/v1_6_4/bridge/Redirects164";

    private static Hierarchy hierarchy(LegacyVersion version) {
        Map<String, ClassInfo> shim = new HashMap<>();
        shim.put("java/lang/Object", new ClassInfo("java/lang/Object", null, List.of(), ACC_PUBLIC));
        for (String c : List.of(ACCESS, CHAT, SENDER, ICON, BOSS)) shim.put(c, new ClassInfo(c, "java/lang/Object", List.of(), ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT));
        for (String c : List.of(BLOCK, ITEM, STACK, SOURCE, MESSAGE, VEC, LIGHT, DIRECTION)) shim.put(c, new ClassInfo(c, "java/lang/Object", List.of(), ACC_PUBLIC));
        shim.put(WORLD, new ClassInfo(WORLD, "java/lang/Object", List.of(ACCESS), ACC_PUBLIC));
        shim.put(ENTITY, new ClassInfo(ENTITY, "java/lang/Object", List.of(SENDER), ACC_PUBLIC));
        shim.put(LIVING, new ClassInfo(LIVING, ENTITY, List.of(), ACC_PUBLIC));
        shim.put(PLAYER, new ClassInfo(PLAYER, LIVING, List.of(), ACC_PUBLIC));
        ClassInfo ids = new ClassInfo(FACADE, "java/lang/Object", List.of(), ACC_PUBLIC);
        ids.methods.put("mcc$get$blockID(L" + BLOCK + ";)I", ACC_PUBLIC | ACC_STATIC);
        ids.methods.put("mcc$fromId(I)L" + BLOCK + ";", ACC_PUBLIC | ACC_STATIC);
        shim.put(FACADE, ids);
        return new Hierarchy(new ShimIndex(shim), null, Map.of(), version);
    }

    /** {@code class mod/Own extends parent}: its method of the old shape answers what super answers. */
    private static ClassNode own(String parent, String name, String desc, String... interfaces) {
        ClassNode n = new ClassNode();
        n.version = V1_6;
        n.access = ACC_PUBLIC;
        n.name = "mod/Own";
        n.superName = parent;
        n.interfaces = new ArrayList<>(List.of(interfaces));
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        call(m, INVOKESPECIAL, parent, name, desc);
        n.methods.add(m);
        return n;
    }

    private static void call(MethodNode m, int op, String owner, String name, String desc) {
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        int slot = 1;
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new MethodInsnNode(op, owner, name, desc, false));
        m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(IRETURN)));
        m.maxLocals = slot;
        m.maxStack = slot + 1;
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode c) out.add(c.getOpcode() + " " + c.owner + "." + c.name + c.desc);
        return out;
    }

    private static MethodNode find(ClassNode n, String name, String desc) {
        for (MethodNode m : n.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    /** All three ways of one method; {@code others}: whether the bridge pass also turns the call of another class (else a redirect or facade does). */
    private static ClassNode check(LegacyVersion version, String parent, String oldName, String oldDesc, String newName, String newDesc, boolean others, String... interfaces) {
        String what = version.id() + " " + oldName + oldDesc;
        Hierarchy h = hierarchy(version);
        ClassNode n = own(parent, oldName, oldDesc, interfaces);
        MethodNode mine = n.methods.get(0);
        h.addLocal(ClassInfo.of(n));
        BridgeMethods.apply(n, h, version);
        MethodNode asked = find(n, newName, newDesc);
        assertNotNull(asked, what + ": the shim's question reaches nobody");
        assertTrue(calls(asked).contains(INVOKEVIRTUAL + " mod/Own." + oldName + oldDesc), what + " " + calls(asked));
        assertTrue(calls(mine).contains(INVOKESPECIAL + " " + parent + "." + newName + newDesc), what + " super: " + calls(mine));

        ClassNode user = new ClassNode();
        user.version = V1_6;
        user.access = ACC_PUBLIC;
        user.name = "mod/User";
        user.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC, "use", oldDesc, null, null);
        call(m, INVOKEVIRTUAL, parent, oldName, oldDesc);
        user.methods.add(m);
        h.addLocal(ClassInfo.of(user));
        BridgeMethods.apply(user, h, version);
        assertEquals(others, calls(m).contains(INVOKEVIRTUAL + " " + parent + "." + newName + newDesc), what + " call: " + calls(m));
        return n;
    }

    private static final List<LegacyVersion> ALL = List.of(LegacyVersion.V1_6_4, LegacyVersion.V1_5_2, LegacyVersion.V1_4_7);

    @Test
    void whatAPlaceAsksABlock() {
        String w = "(L" + WORLD + ";", a = "(L" + ACCESS + ";", living = "L" + LIVING + ";)Z", side = "L" + DIRECTION + ";)Z";
        for (LegacyVersion v : ALL) {
            check(v, BLOCK, "isBlockSolidOnSide", w + "III" + side, "isSideSolid", a + "III" + side, true);
            check(v, BLOCK, "isLadder", w + "III" + living, "isLadder", a + "III" + living, true);
            check(v, BLOCK, "isBed", w + "III" + living, "isBed", a + "III" + living, true);
            check(v, BLOCK, "onNeighborTileChange", w + "IIIIII)V", "onNeighborChange", a + "IIIIII)V", true);
            check(v, BLOCK, "weakTileChanges", "()Z", "getWeakChanges", a + "III)Z", true);
        }
    }

    @Test
    void whatAnItemLeavesAndHowFastItDigs() {
        String stack = "(L" + STACK + ";", digs = stack + "L" + BLOCK + ";I)F";
        for (LegacyVersion v : ALL) {
            check(v, ITEM, "getContainerItemStack", stack + ")L" + STACK + ";", "getContainerItem", stack + ")L" + STACK + ";", true);
            check(v, ITEM, "getStrVsBlock", digs, "getDigSpeed", digs, true);
        }
    }

    @Test
    void theLineOfADeath() {
        String now = "(L" + LIVING + ";)L" + CHAT + ";";
        ClassNode n = check(LegacyVersion.V1_6_4, SOURCE, "getDeathMessage", "(L" + LIVING + ";)L" + MESSAGE + ";", "getDeathMessage", now, true);
        assertTrue(calls(find(n, "getDeathMessage", now)).contains(INVOKESTATIC + " " + CHATS + ".messageToChat(Ljava/lang/Object;)Ljava/lang/Object;"));
        assertTrue(calls(n.methods.get(0)).contains(INVOKESTATIC + " " + CHATS + ".chatToMessage(Ljava/lang/Object;)Ljava/lang/Object;"));
        n = check(LegacyVersion.V1_5_2, SOURCE, "getDeathMessage", "(L" + LIVING + ";)Ljava/lang/String;", "getDeathMessage", now, true);
        assertTrue(calls(find(n, "getDeathMessage", now)).contains(INVOKESTATIC + " " + CHATS + ".textToChat(Ljava/lang/Object;)Ljava/lang/Object;"));
        assertTrue(calls(n.methods.get(0)).contains(INVOKESTATIC + " " + CHATS + ".chatToText(Ljava/lang/Object;)Ljava/lang/Object;"));
        // 1.4.7 asked for players only: any other victim is answered by the shim's source
        n = check(LegacyVersion.V1_4_7, SOURCE, "getDeathMessage", "(L" + PLAYER + ";)Ljava/lang/String;", "getDeathMessage", now, true);
        assertEquals(INVOKESPECIAL + " " + SOURCE + ".getDeathMessage" + now, calls(find(n, "getDeathMessage", now)).get(0));
    }

    @Test
    void whatASenderOfTheModIsTold() {
        String now = "(L" + CHAT + ";)V";
        ClassNode n = check(LegacyVersion.V1_6_4, PLAYER, "sendChatToPlayer", "(L" + MESSAGE + ";)V", "addChatMessage", now, false);
        assertTrue(calls(find(n, "addChatMessage", now)).contains(INVOKESTATIC + " " + CHATS + ".chatToMessage(Ljava/lang/Object;)Ljava/lang/Object;"));
        assertTrue(calls(n.methods.get(0)).contains(INVOKESTATIC + " " + CHATS + ".messageToChat(Ljava/lang/Object;)Ljava/lang/Object;"));
        for (LegacyVersion v : List.of(LegacyVersion.V1_5_2, LegacyVersion.V1_4_7)) check(v, PLAYER, "sendChatToPlayer", "(Ljava/lang/String;)V", "addChatMessage", now, false);
    }

    @Test
    void theCamerasPlaceWasAVector() {
        for (LegacyVersion v : ALL) {
            ClassNode n = check(v, ENTITY, "isInRangeToRenderVec3D", "(L" + VEC + ";)Z", "isInRangeToRender3d", "(DDD)Z", true);
            assertTrue(calls(find(n, "isInRangeToRender3d", "(DDD)Z")).contains(INVOKESTATIC + " " + VEC + ".createVectorHelper(DDD)L" + VEC + ";"));
            List<String> read = new ArrayList<>();
            for (AbstractInsnNode i : n.methods.get(0).instructions) if (i instanceof FieldInsnNode f) read.add(f.name);
            assertEquals(List.of("xCoord", "yCoord", "zCoord"), read);
        }
    }

    @Test
    void aWorldOfTheMod() {
        for (LegacyVersion v : ALL) {
            check(v, WORLD, "setBlock", "(IIIIII)Z", "setBlock", "(IIIL" + BLOCK + ";II)Z", false);
            check(v, WORLD, "updateAllLightTypes", "(III)V", "updateAllLightTypes", "(III)Z", true);
            check(v, WORLD, "updateLightByType", "(L" + LIGHT + ";III)V", "updateLightByType", "(L" + LIGHT + ";III)Z", true);
        }
    }

    @Test
    void theHealthOfTheBossBar() {
        for (var c : Map.of(LegacyVersion.V1_5_2, "getBossHealth", LegacyVersion.V1_4_7, "getDragonHealth").entrySet()) {
            Hierarchy h = hierarchy(c.getKey());
            ClassNode n = own(LIVING, c.getValue(), "()I", BOSS);
            n.methods.get(0).instructions.clear();
            n.methods.get(0).instructions.add(new InsnNode(ICONST_5));
            n.methods.get(0).instructions.add(new InsnNode(IRETURN));
            h.addLocal(ClassInfo.of(n));
            BridgeMethods.apply(n, h, c.getKey());
            MethodNode asked = find(n, "mcc$bossHealth", "()F");
            assertNotNull(asked, c.getValue());
            assertEquals(List.of(INVOKEVIRTUAL + " mod/Own." + c.getValue() + "()I"), calls(asked));
            assertNull(find(n, "getHealth", "()F"), "the health it has is another question");
        }
    }

    @Test
    void theTileOfAnItemInUse() {
        String takes = "(L" + STACK + ";IL" + PLAYER + ";L" + STACK + ";I)";
        Hierarchy h = hierarchy(LegacyVersion.V1_4_7);
        ClassNode n = own(ITEM, "getIconIndex", takes + "I");
        h.addLocal(ClassInfo.of(n));
        BridgeMethods.apply(n, h, LegacyVersion.V1_4_7);
        MethodNode asked = find(n, "getIcon", takes + "L" + ICON + ";");
        assertNotNull(asked);
        assertEquals(INVOKEVIRTUAL + " mod/Own.getIconIndex" + takes + "I", calls(asked).get(0));
        // the facade knows the default's tile (mcc$super$getIconIndex)
        assertEquals(List.of(INVOKESPECIAL + " " + ITEM + ".getIconIndex" + takes + "I"), calls(n.methods.get(0)));
    }

    @Test
    void namesOf147() {
        ForwardMembers t = ForwardMembers.forVersion(LegacyVersion.V1_4_7);
        assertEquals("getMaxRenderDistanceSquared", t.method("net/minecraft/tileentity/TileEntity", "func_82115_m", "()D", null));
        assertEquals("makePortal", t.method("net/minecraft/world/Teleporter", "func_85188_a", "(Lnet/minecraft/entity/Entity;)Z", null));
        assertEquals("onFoodEaten", t.method("net/minecraft/item/ItemFood", "func_77849_c",
                "(Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;)V", null));
    }
}
