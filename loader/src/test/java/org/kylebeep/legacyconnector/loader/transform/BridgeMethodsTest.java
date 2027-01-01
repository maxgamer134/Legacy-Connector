package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

/** Bridge methods for 1.6.4 overrides on synthetic class nodes (a fake 1.7.10 shim with Block, Item, World and the id facades). */
class BridgeMethodsTest implements Opcodes {
    private static final String P7 = "legacyconnector/v1_7_10/net/minecraft/";
    private static final String P6 = "legacyconnector/v1_6_4/facade/net/minecraft/";
    private static final String BLOCK = P7 + "block/Block";
    private static final String ITEM = P7 + "item/Item";
    private static final String WORLD = P7 + "world/World";
    private static final String ACCESS = P7 + "world/IBlockAccess";
    private static final String PLANTABLE = "legacyconnector/v1_7_10/net/minecraftforge/common/IPlantable";
    private static final String BREAK_OLD = "(L" + WORLD + ";IIIII)V";
    private static final String BREAK_NEW = "(L" + WORLD + ";IIIL" + BLOCK + ";I)V";
    private static final String NEIGHBOR_OLD = "(L" + WORLD + ";IIII)V";
    private static final String NEIGHBOR_NEW = "(L" + WORLD + ";IIIL" + BLOCK + ";)V";

    private static final String RF_CONN = "legacyconnector/v1_7_10/cofh/api/energy/IEnergyConnection";
    private static final String FD = "legacyconnector/v1_7_10/net/minecraftforge/common/util/ForgeDirection";

    private static ClassInfo cls(String name, String sup, String... itf) {
        return new ClassInfo(name, sup, List.of(itf), ACC_PUBLIC);
    }

    private static Hierarchy hierarchy(ClassInfo... more) {
        Map<String, ClassInfo> shim = new HashMap<>();
        ClassInfo obj = cls("java/lang/Object", null);
        ClassInfo block = cls(BLOCK, "java/lang/Object");
        block.methods.put("breakBlock" + BREAK_NEW, ACC_PUBLIC);
        block.methods.put("onNeighborBlockChange" + NEIGHBOR_NEW, ACC_PUBLIC);
        ClassInfo item = cls(ITEM, "java/lang/Object");
        ClassInfo world = cls(WORLD, "java/lang/Object", ACCESS);
        ClassInfo access = new ClassInfo(ACCESS, "java/lang/Object", List.of(), ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        ClassInfo plantable = new ClassInfo(PLANTABLE, "java/lang/Object", List.of(), ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        ClassInfo fBlock = cls(P6 + "block/Block", "java/lang/Object");
        fBlock.methods.put("mcc$get$blockID(L" + BLOCK + ";)I", ACC_PUBLIC | ACC_STATIC);
        fBlock.methods.put("mcc$fromId(I)L" + BLOCK + ";", ACC_PUBLIC | ACC_STATIC);
        ClassInfo fItem = cls(P6 + "item/Item", "java/lang/Object");
        fItem.methods.put("mcc$get$itemID(L" + ITEM + ";)I", ACC_PUBLIC | ACC_STATIC);
        fItem.methods.put("mcc$fromId(I)L" + ITEM + ";", ACC_PUBLIC | ACC_STATIC);
        ClassInfo rfConn = new ClassInfo(RF_CONN, "java/lang/Object", List.of(), ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        rfConn.methods.put("canConnectEnergy(L" + FD + ";)Z", ACC_PUBLIC | ACC_ABSTRACT);
        for (ClassInfo c : List.of(obj, block, item, world, access, plantable, fBlock, fItem, rfConn, cls(FD, "java/lang/Object"))) shim.put(c.name, c);
        for (ClassInfo c : more) shim.put(c.name, c);
        return new Hierarchy(new ShimIndex(shim), null, Map.of(), LegacyVersion.V1_6_4);
    }

    private static ClassNode mod(Hierarchy h, String name, String sup, java.util.function.Consumer<ClassNode> body) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = sup;
        body.accept(n);
        h.addLocal(ClassInfo.of(n));
        return n;
    }

    private static MethodNode method(ClassNode n, String name, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        m.instructions.add(new InsnNode(RETURN));
        n.methods.add(m);
        return m;
    }

    private static MethodNode find(ClassNode n, String name, String desc) {
        for (MethodNode m : n.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    private static List<String> ops(MethodNode m) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof MethodInsnNode c) out.add(c.getOpcode() + ":" + c.owner + "." + c.name + c.desc);
        }
        return out;
    }

    @Test
    void anIdOverrideGetsAShimShapedBridgeThatConvertsTheBlockToItsId() {
        Hierarchy h = hierarchy();
        ClassNode mod = mod(h, "mod/MyBlock", BLOCK, n -> method(n, "breakBlock", BREAK_OLD));
        assertEquals(1, BridgeMethods.apply(mod, h, LegacyVersion.V1_6_4));
        MethodNode bridge = find(mod, "breakBlock", BREAK_NEW);
        assertNotNull(bridge);
        assertEquals(List.of(INVOKESTATIC + ":" + P6 + "block/Block.mcc$get$blockID(L" + BLOCK + ";)I",
                INVOKEVIRTUAL + ":mod/MyBlock.breakBlock" + BREAK_OLD), ops(bridge));
        assertEquals(7, bridge.maxLocals); // this, world, x, y, z, block, meta
        assertTrue(bridge.maxStack >= 7);
        // the mod's own method is untouched
        assertNotNull(find(mod, "breakBlock", BREAK_OLD));
    }

    @Test
    void bridgesInheritedThroughAModSuperclassOnlyWhereDeclared() {
        Hierarchy h = hierarchy();
        ClassNode base = mod(h, "mod/Base", BLOCK, n -> method(n, "onNeighborBlockChange", NEIGHBOR_OLD));
        ClassNode sub = mod(h, "mod/Sub", "mod/Base", n -> {});
        ClassNode other = mod(h, "mod/Other", "java/lang/Object", n -> method(n, "onNeighborBlockChange", NEIGHBOR_OLD));
        assertEquals(1, BridgeMethods.apply(base, h, LegacyVersion.V1_6_4));
        assertEquals(0, BridgeMethods.apply(sub, h, LegacyVersion.V1_6_4));
        assertEquals(0, BridgeMethods.apply(other, h, LegacyVersion.V1_6_4)); // not a Block
        assertNull(find(other, "onNeighborBlockChange", NEIGHBOR_NEW));
    }

    /** Pipes and cables keep their tile entity over a metadata change by answering with block ids; the engine asks with blocks. */
    @Test
    void aTileEntitysShouldRefreshWithIdsIsAskedWithBlocks() {
        String tile = P7 + "tileentity/TileEntity";
        String old = "(IIIIL" + WORLD + ";III)Z";
        String now = "(L" + BLOCK + ";L" + BLOCK + ";IIL" + WORLD + ";III)Z";
        Hierarchy h = hierarchy(cls(tile, "java/lang/Object"));
        ClassNode mod = mod(h, "mod/PipeTile", tile, n -> method(n, "shouldRefresh", old));
        assertEquals(1, BridgeMethods.apply(mod, h, LegacyVersion.V1_6_4));
        MethodNode bridge = find(mod, "shouldRefresh", now);
        assertNotNull(bridge);
        String id = INVOKESTATIC + ":" + P6 + "block/Block.mcc$get$blockID(L" + BLOCK + ";)I";
        assertEquals(List.of(id, id, INVOKEVIRTUAL + ":mod/PipeTile.shouldRefresh" + old), ops(bridge));
    }

    @Test
    void anAlreadyShimShapedMethodGetsNoBridge() {
        Hierarchy h = hierarchy();
        ClassNode mod = mod(h, "mod/Fine", BLOCK, n -> method(n, "breakBlock", BREAK_NEW));
        assertEquals(0, BridgeMethods.apply(mod, h, LegacyVersion.V1_6_4));
        assertEquals(1, mod.methods.size());
    }

    @Test
    void resultsAreConvertedBackFromTheModsIdToAnItem() {
        Hierarchy h = hierarchy();
        String oldDesc = "(ILjava/util/Random;I)I";
        String newDesc = "(ILjava/util/Random;I)L" + ITEM + ";";
        ClassNode mod = mod(h, "mod/Ore", BLOCK, n -> method(n, "idDropped", oldDesc));
        assertEquals(1, BridgeMethods.apply(mod, h, LegacyVersion.V1_6_4));
        MethodNode bridge = find(mod, "getItemDropped", newDesc);
        assertNotNull(bridge);
        assertEquals(List.of(INVOKEVIRTUAL + ":mod/Ore.idDropped" + oldDesc,
                INVOKESTATIC + ":" + P6 + "item/Item.mcc$fromId(I)L" + ITEM + ";"), ops(bridge));
        assertEquals(ARETURN, bridge.instructions.getLast().getOpcode());
    }

    /** A mod's turnip says its seed and its crop as ids (Biomes O' Plenty): the shim's crop asks for the items when it drops and is picked. */
    @Test
    void aCropsSeedAndCropIdsAnswerTheItemsTheShimAsksFor() {
        String crops = P7 + "block/BlockCrops", item = "()L" + ITEM + ";";
        for (LegacyVersion version : List.of(LegacyVersion.V1_6_4, LegacyVersion.V1_5_2, LegacyVersion.V1_4_7)) {
            ClassInfo shim = cls(crops, BLOCK);
            shim.methods.put("getSeed" + item, ACC_PROTECTED);
            shim.methods.put("getCrop" + item, ACC_PROTECTED);
            Hierarchy h = hierarchy(shim, cls(P7 + "block/BlockCarrot", crops));
            for (String parent : List.of(crops, P7 + "block/BlockCarrot")) {
                ClassNode mod = mod(h, "mod/Turnip", parent, n -> {
                    method(n, "getSeedItem", "()I");
                    method(n, "getCropItem", "()I");
                });
                assertEquals(2, BridgeMethods.apply(mod, h, version), version + " " + parent);
                for (String part : List.of("Seed", "Crop")) {
                    MethodNode bridge = find(mod, "get" + part, item);
                    assertNotNull(bridge, version + " " + part);
                    assertEquals(List.of(INVOKEVIRTUAL + ":mod/Turnip.get" + part + "Item()I", INVOKESTATIC + ":" + P6 + "item/Item.mcc$fromId(I)L" + ITEM + ";"), ops(bridge));
                }
            }
        }
    }

    @Test
    void aModsOwnBlockAccessAnswersGetBlockFromItsIdAndCallsKeepTheirOwnRedirect() {
        Hierarchy h = hierarchy();
        ClassNode view = mod(h, "mod/CopyAccess", "java/lang/Object", n -> {
            n.interfaces.add(ACCESS);
            method(n, "getBlockId", "(III)I");
            MethodNode caller = method(n, "read", "()V");
            caller.instructions.insert(new MethodInsnNode(INVOKEVIRTUAL, WORLD, "getBlockId", "(III)I", false));
        });
        assertEquals(1, BridgeMethods.apply(view, h, LegacyVersion.V1_6_4));
        MethodNode bridge = find(view, "getBlock", "(III)L" + BLOCK + ";");
        assertNotNull(bridge);
        // air's number has no block in blocksList, and 1.7.10's getBlock never answered null
        assertEquals(List.of(INVOKEVIRTUAL + ":mod/CopyAccess.getBlockId(III)I", INVOKESTATIC + ":" + P6 + "block/Block.mcc$fromId(I)L" + BLOCK + ";",
                INVOKESTATIC + ":org/kylebeep/legacyconnector/v1_6_4/bridge/Redirects147.blockOrAir(Ljava/lang/Object;)Ljava/lang/Object;"), ops(bridge));
        assertEquals(List.of(INVOKEVIRTUAL + ":" + WORLD + ".getBlockId(III)I"), ops(find(view, "read", "()V")));
    }

    @Test
    void aBlockViewHandedToAWorldParameterBecomesAWorldOverIt() {
        Hierarchy h = hierarchy();
        ClassNode mod = mod(h, "mod/Seed", ITEM, n -> {
            n.interfaces.add(PLANTABLE);
            method(n, "getPlantMetadata", "(L" + WORLD + ";III)I");
        });
        assertEquals(1, BridgeMethods.apply(mod, h, LegacyVersion.V1_6_4));
        MethodNode bridge = find(mod, "getPlantMetadata", "(L" + ACCESS + ";III)I");
        assertNotNull(bridge);
        // not a bare cast: the light engine and chunk meshing pass a view that is no World
        assertEquals(List.of(INVOKESTATIC + ":org/kylebeep/legacyconnector/v1_7_10/bridge/AccessWorld.of(Ljava/lang/Object;)Ljava/lang/Object;",
                INVOKEVIRTUAL + ":mod/Seed.getPlantMetadata(L" + WORLD + ";III)I"), ops(bridge));
        boolean cast = false;
        for (AbstractInsnNode i = bridge.instructions.getFirst(); i != null; i = i.getNext()) cast |= i.getOpcode() == CHECKCAST;
        assertTrue(cast);
    }

    @Test
    void superCallsAndCallsOnShimTypesUseTheNewMethodWithConvertedArguments() {
        Hierarchy h = hierarchy();
        ClassNode mod = mod(h, "mod/Caller", BLOCK, n -> {
            MethodNode m = new MethodNode(ACC_PUBLIC, "onNeighborBlockChange", NEIGHBOR_OLD, null, null);
            m.maxLocals = 6;
            m.maxStack = 6;
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new VarInsnNode(ALOAD, 1));
            m.instructions.add(new VarInsnNode(ILOAD, 2));
            m.instructions.add(new VarInsnNode(ILOAD, 3));
            m.instructions.add(new VarInsnNode(ILOAD, 4));
            m.instructions.add(new VarInsnNode(ILOAD, 5));
            m.instructions.add(new MethodInsnNode(INVOKESPECIAL, BLOCK, "onNeighborBlockChange", NEIGHBOR_OLD, false));
            m.instructions.add(new InsnNode(RETURN));
            n.methods.add(m);
        });
        assertEquals(2, BridgeMethods.apply(mod, h, LegacyVersion.V1_6_4)); // the super call and the bridge
        MethodNode own = find(mod, "onNeighborBlockChange", NEIGHBOR_OLD);
        assertEquals(List.of(INVOKESTATIC + ":" + P6 + "block/Block.mcc$fromId(I)L" + BLOCK + ";",
                INVOKESPECIAL + ":" + BLOCK + ".onNeighborBlockChange" + NEIGHBOR_NEW), ops(own));
        assertTrue(own.maxLocals >= 7);
    }

    @Test
    void aCallOfTheModsOwnOldMethodIsKept() {
        Hierarchy h = hierarchy();
        ClassNode mod = mod(h, "mod/Own", BLOCK, n -> method(n, "onNeighborBlockChange", NEIGHBOR_OLD));
        ClassNode user = mod(h, "mod/User", "java/lang/Object", n -> {
            MethodNode m = new MethodNode(ACC_PUBLIC, "run", "()V", null, null);
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "mod/Own", "onNeighborBlockChange", NEIGHBOR_OLD, false));
            m.instructions.add(new InsnNode(RETURN));
            n.methods.add(m);
        });
        assertEquals(0, BridgeMethods.apply(user, h, LegacyVersion.V1_6_4));
        assertEquals("mod/Own", ((MethodInsnNode) find(user, "run", "()V").instructions.getFirst()).owner);
    }

    @Test
    void aCallThroughTheShimTypeIsRewrittenAndTheResultConverted() {
        Hierarchy h = hierarchy();
        // dropItemId-style: int result of an old method on a shim type comes back from the Item
        ClassNode user = mod(h, "mod/User2", "java/lang/Object", n -> {
            MethodNode m = new MethodNode(ACC_PUBLIC, "run", "()I", null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, BLOCK, "idDropped", "(ILjava/util/Random;I)I", false));
            m.instructions.add(new InsnNode(IRETURN));
            n.methods.add(m);
        });
        // callApplies needs the shim receiver to be below the rule's owner (Block): it is, so the result is Item -> int
        assertEquals(1, BridgeMethods.apply(user, h, LegacyVersion.V1_6_4));
        MethodNode run = find(user, "run", "()I");
        assertEquals(List.of(INVOKEVIRTUAL + ":" + BLOCK + ".getItemDropped(ILjava/util/Random;I)L" + ITEM + ";",
                INVOKESTATIC + ":" + P6 + "item/Item.mcc$get$itemID(L" + ITEM + ";)I"), ops(run));
    }

    // ------------------------------------------------------------------ 1.5.2: int health and damage

    private static final String ENTITY = P7 + "entity/Entity";
    private static final String DAMAGE = P7 + "util/DamageSource";

    private static Hierarchy hierarchy152() {
        Map<String, ClassInfo> shim = new HashMap<>();
        ClassInfo entity = cls(ENTITY, "java/lang/Object");
        entity.methods.put("attackEntityFrom(L" + DAMAGE + ";F)Z", ACC_PUBLIC);
        for (ClassInfo c : List.of(cls("java/lang/Object", null), entity, cls(DAMAGE, "java/lang/Object"))) shim.put(c.name, c);
        return new Hierarchy(new ShimIndex(shim), null, Map.of(), LegacyVersion.V1_5_2);
    }

    @Test
    void anIntDamageOverrideGetsAFloatBridgeThatNarrowsTheArgument() {
        Hierarchy h = hierarchy152();
        ClassNode mod = mod(h, "mod/MyMob", ENTITY, n -> {
            MethodNode m = new MethodNode(ACC_PUBLIC, "attackEntityFrom", "(L" + DAMAGE + ";I)Z", null, null);
            m.instructions.add(new InsnNode(ICONST_1));
            m.instructions.add(new InsnNode(IRETURN));
            n.methods.add(m);
        });
        assertTrue(BridgeMethods.apply(mod, h, LegacyVersion.V1_5_2) >= 1);
        MethodNode bridge = find(mod, "attackEntityFrom", "(L" + DAMAGE + ";F)Z");
        assertNotNull(bridge);
        boolean narrows = false;
        for (AbstractInsnNode i = bridge.instructions.getFirst(); i != null; i = i.getNext()) narrows |= i.getOpcode() == F2I;
        assertTrue(narrows, "the float amount is converted to the mod's int");
    }

    @Test
    void anIntDamageCallIsWidenedToTheShimsFloat() {
        Hierarchy h = hierarchy152();
        ClassNode caller = mod(h, "mod/Caller", "java/lang/Object", n -> {
            MethodNode m = new MethodNode(ACC_PUBLIC, "hit", "(L" + ENTITY + ";L" + DAMAGE + ";)V", null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 1));
            m.instructions.add(new VarInsnNode(ALOAD, 2));
            m.instructions.add(new org.objectweb.asm.tree.IntInsnNode(BIPUSH, 5));
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, ENTITY, "attackEntityFrom", "(L" + DAMAGE + ";I)Z", false));
            m.instructions.add(new InsnNode(POP));
            m.instructions.add(new InsnNode(RETURN));
            n.methods.add(m);
        });
        assertEquals(1, BridgeMethods.apply(caller, h, LegacyVersion.V1_5_2));
        MethodNode hit = find(caller, "hit", "(L" + ENTITY + ";L" + DAMAGE + ";)V");
        boolean widens = false;
        String called = null;
        for (AbstractInsnNode i = hit.instructions.getFirst(); i != null; i = i.getNext()) {
            widens |= i.getOpcode() == I2F;
            if (i instanceof MethodInsnNode c) called = c.name + c.desc;
        }
        assertTrue(widens);
        assertEquals("attackEntityFrom(L" + DAMAGE + ";F)Z", called);
    }

    private static final String TILE = P7 + "tileentity/TileEntity";
    private static final String LIVING = P7 + "entity/EntityLivingBase";
    private static final String PLAYER = P7 + "entity/player/EntityPlayer";
    private static final String STACK = P7 + "item/ItemStack";

    private static Hierarchy hierarchy147() {
        Map<String, ClassInfo> shim = new HashMap<>();
        for (ClassInfo c : List.of(cls("java/lang/Object", null), cls(TILE, "java/lang/Object"), cls(ITEM, "java/lang/Object"),
                cls(LIVING, "java/lang/Object"), cls(PLAYER, LIVING), cls(STACK, "java/lang/Object"))) shim.put(c.name, c);
        return new Hierarchy(new ShimIndex(shim), null, Map.of(), LegacyVersion.V1_4_7);
    }

    @Test
    void aVoidHookTheEngineNowAsksAResultOfAnswersHandled() {
        Hierarchy h = hierarchy147();
        ClassNode mod = mod(h, "mod/Chest", TILE, n -> method(n, "receiveClientEvent", "(II)V"));
        assertEquals(1, BridgeMethods.apply(mod, h, LegacyVersion.V1_4_7));
        MethodNode bridge = find(mod, "receiveClientEvent", "(II)Z");
        assertNotNull(bridge);
        assertEquals(List.of(INVOKEVIRTUAL + ":mod/Chest.receiveClientEvent(II)V"), ops(bridge));
        assertEquals(IRETURN, bridge.instructions.getLast().getOpcode());
        assertEquals(ICONST_1, bridge.instructions.getLast().getPrevious().getOpcode(), "handled");
    }

    @Test
    void aSuperCallOfTheVoidHookDropsTheResultTheOldCallerNeverExpected() {
        Hierarchy h = hierarchy147();
        ClassNode mod = mod(h, "mod/Chest2", TILE, n -> {
            MethodNode m = new MethodNode(ACC_PUBLIC, "receiveClientEvent", "(II)V", null, null);
            m.maxLocals = 3;
            m.maxStack = 3;
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new VarInsnNode(ILOAD, 1));
            m.instructions.add(new VarInsnNode(ILOAD, 2));
            m.instructions.add(new MethodInsnNode(INVOKESPECIAL, TILE, "receiveClientEvent", "(II)V", false));
            m.instructions.add(new InsnNode(RETURN));
            n.methods.add(m);
        });
        BridgeMethods.apply(mod, h, LegacyVersion.V1_4_7);
        MethodNode own = find(mod, "receiveClientEvent", "(II)V");
        boolean popped = false;
        for (AbstractInsnNode i = own.instructions.getFirst(); i != null; i = i.getNext()) popped |= i.getOpcode() == POP;
        assertTrue(popped, "the boolean the new method returns is dropped, or the stack would not balance");
    }

    @Test
    void aMappedParameterListTakesTheTargetNotThePlayer() {
        Hierarchy h = hierarchy147();
        String old = "(L" + STACK + ";L" + LIVING + ";)Z";
        ClassNode mod = mod(h, "mod/Saddle", ITEM, n -> method(n, "itemInteractionForEntity", old));
        assertEquals(1, BridgeMethods.apply(mod, h, LegacyVersion.V1_5_2));
        MethodNode bridge = find(mod, "itemInteractionForEntity", "(L" + STACK + ";L" + PLAYER + ";L" + LIVING + ";)Z");
        assertNotNull(bridge);
        // this, stack (slot 1), target (slot 3): the player in slot 2 is not passed on
        int[] loads = bridge.instructions.toArray().length == 0 ? new int[0] : java.util.Arrays.stream(bridge.instructions.toArray())
                .filter(i -> i instanceof VarInsnNode).mapToInt(i -> ((VarInsnNode) i).var).toArray();
        assertEquals(List.of(0, 1, 3), java.util.Arrays.stream(loads).boxed().toList());
    }

    @Test
    void aCofhEnergyHandlerWithCanInterfaceGetsCanConnectEnergy() {
        LegacyVersion.setBridgedRoots(List.of("cofh/api/energy/"));
        try {
            Hierarchy h = hierarchy();
            ClassNode mod = mod(h, "mod/Tile", "java/lang/Object", n -> {
                n.interfaces.add(RF_CONN);
                method(n, "canInterface", "(L" + FD + ";)Z");
            });
            assertEquals(1, BridgeMethods.apply(mod, h, LegacyVersion.V1_6_4));
            MethodNode bridge = find(mod, "canConnectEnergy", "(L" + FD + ";)Z");
            assertNotNull(bridge);
            assertEquals(List.of(INVOKEVIRTUAL + ":mod/Tile.canInterface(L" + FD + ";)Z"), ops(bridge));
            assertEquals(IRETURN, bridge.instructions.getLast().getOpcode());
        } finally {
            LegacyVersion.setBridgedRoots(List.of());
        }
    }

    // ------------------------------------------------------------------ 1.11.2: calls of old signatures on the 1.12.2 shim

    private static final String P12 = "legacyconnector/v1_12_2/net/minecraft/";
    private static final String STACK12 = P12 + "item/ItemStack";
    private static final String PLAYER12 = P12 + "entity/player/EntityPlayer";
    private static final String ENTITY12 = P12 + "entity/Entity";
    private static final String FLAG12 = P12 + "client/util/ITooltipFlag";

    private static Hierarchy hierarchy1112() {
        Map<String, ClassInfo> shim = new HashMap<>();
        ClassInfo stack = cls(STACK12, "java/lang/Object");
        stack.methods.put("getTooltip(L" + PLAYER12 + ";L" + FLAG12 + ";)Ljava/util/List;", ACC_PUBLIC);
        ClassInfo entity = cls(ENTITY12, "java/lang/Object");
        entity.methods.put("getBrightness()F", ACC_PUBLIC);
        ClassInfo flag = new ClassInfo(FLAG12, "java/lang/Object", List.of(), ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        for (ClassInfo c : List.of(cls("java/lang/Object", null), stack, entity, cls(PLAYER12, ENTITY12), flag)) shim.put(c.name, c);
        return new Hierarchy(new ShimIndex(shim), null, Map.of(), LegacyVersion.V1_12_2);
    }

    @Test
    void a1112TooltipCallPassesItsBooleanAsATooltipFlag() {
        Hierarchy h = hierarchy1112();
        ClassNode user = mod(h, "mod/Tooltip", "java/lang/Object", n -> {
            MethodNode m = new MethodNode(ACC_PUBLIC, "run", "(L" + STACK12 + ";L" + PLAYER12 + ";)Ljava/util/List;", null, null);
            m.maxLocals = 3;
            m.maxStack = 3;
            m.instructions.add(new VarInsnNode(ALOAD, 1));
            m.instructions.add(new VarInsnNode(ALOAD, 2));
            m.instructions.add(new InsnNode(ICONST_1));
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, STACK12, "getTooltip", "(L" + PLAYER12 + ";Z)Ljava/util/List;", false));
            m.instructions.add(new InsnNode(ARETURN));
            n.methods.add(m);
        });
        assertEquals(1, BridgeMethods.apply(user, h, LegacyVersion.V1_11_2));
        MethodNode run = user.methods.get(0);
        assertEquals(List.of(INVOKESTATIC + ":org/kylebeep/legacyconnector/v1_11_2/bridge/Redirects1112.tooltipFlag(Z)Ljava/lang/Object;",
                INVOKEVIRTUAL + ":" + STACK12 + ".getTooltip(L" + PLAYER12 + ";L" + FLAG12 + ";)Ljava/util/List;"), ops(run));
        assertTrue(run.maxLocals >= 5, "the arguments are spilled to fresh locals");
    }

    @Test
    void a1112CallOfAParameterTheNewMethodDroppedLeavesItOut() {
        Hierarchy h = hierarchy1112();
        ClassNode user = mod(h, "mod/Bright", "java/lang/Object", n -> {
            MethodNode m = new MethodNode(ACC_PUBLIC, "run", "(L" + ENTITY12 + ";)F", null, null);
            m.maxLocals = 2;
            m.maxStack = 2;
            m.instructions.add(new VarInsnNode(ALOAD, 1));
            m.instructions.add(new InsnNode(FCONST_1));
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, ENTITY12, "getBrightness", "(F)F", false));
            m.instructions.add(new InsnNode(FRETURN));
            n.methods.add(m);
        });
        assertEquals(1, BridgeMethods.apply(user, h, LegacyVersion.V1_11_2));
        MethodNode run = user.methods.get(0);
        assertEquals(List.of(INVOKEVIRTUAL + ":" + ENTITY12 + ".getBrightness()F"), ops(run));
        boolean stored = false, reloaded = false;
        for (AbstractInsnNode i = run.instructions.getFirst(); i != null; i = i.getNext()) {
            stored |= i.getOpcode() == FSTORE;
            reloaded |= i.getOpcode() == FLOAD;
        }
        assertTrue(stored && !reloaded, "the partial ticks are popped into a spare local and not passed on");
    }

    @Test
    void a1112OverrideOfADroppedParameterGetsABridgePassingTheDefault() {
        Hierarchy h = hierarchy1112();
        ClassNode mod = mod(h, "mod/Glow", ENTITY12, n -> {
            MethodNode m = new MethodNode(ACC_PUBLIC, "getBrightness", "(F)F", null, null);
            m.instructions.add(new InsnNode(FCONST_1));
            m.instructions.add(new InsnNode(FRETURN));
            n.methods.add(m);
        });
        assertEquals(1, BridgeMethods.apply(mod, h, LegacyVersion.V1_11_2));
        MethodNode bridge = find(mod, "getBrightness", "()F");
        assertNotNull(bridge);
        assertEquals(List.of(INVOKEVIRTUAL + ":mod/Glow.getBrightness(F)F"), ops(bridge));
        assertEquals(FCONST_0, ((MethodInsnNode) ops2(bridge)).getPrevious().getOpcode());
    }

    private static AbstractInsnNode ops2(MethodNode m) {
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) if (i instanceof MethodInsnNode) return i;
        return null;
    }
}
