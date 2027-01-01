package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Forge's block and item methods that a mod declares in an interface or a mixin instead of a block or item class, and the answers a mod's bucket and container give. */
class ExtensionBridges1201Test implements Opcodes {
    private static final String EXT = "net/neoforged/neoforge/common/extensions/";
    private static final String STATE = "Lnet/minecraft/world/level/block/state/BlockState;", POS = "Lnet/minecraft/core/BlockPos;";
    private static final String READER = "Lnet/minecraft/world/level/LevelReader;", STACK = "Lnet/minecraft/world/item/ItemStack;";
    private static final String SLOT = "Lnet/minecraft/world/entity/EquipmentSlot;", LEVEL = "Lnet/minecraft/world/level/Level;";
    private static final String BEACON = "(" + STATE + READER + POS + POS + ")";
    private static final String HANDLER = "()Lnet/neoforged/neoforge/items/IItemHandler;";

    private static ClassNode type(int access, String name, String above, String... interfaces) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = access;
        n.name = name;
        n.superName = above;
        n.interfaces = new java.util.ArrayList<>(List.of(interfaces));
        return n;
    }

    private static MethodNode add(ClassNode n, int access, String name, String desc, int push, int ret) {
        MethodNode m = new MethodNode(access, name, desc, null, null);
        m.instructions.add(new InsnNode(push));
        m.instructions.add(new InsnNode(ret));
        m.maxStack = 1;
        m.maxLocals = 8;
        n.methods.add(m);
        return m;
    }

    private static void apply(ClassNode n) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
    }

    private static MethodNode find(ClassNode n, String name, String desc) {
        for (MethodNode m : n.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    private static MethodInsnNode call(MethodNode m, String owner, String name) {
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c && c.owner.equals(owner) && c.name.equals(name)) return c;
        return null;
    }

    @Test
    void aMixinsForgeMethodsAnswerThePresentGame() {
        ClassNode blocks = type(ACC_PUBLIC, "test/BlockMixin", "java/lang/Object", EXT + "IBlockExtension");
        add(blocks, ACC_PUBLIC, "getBeaconColorMultiplier", BEACON + "[F", ACONST_NULL, ARETURN);
        apply(blocks);
        MethodNode beacon = find(blocks, "getBeaconColorMultiplier", BEACON + "Ljava/lang/Integer;");
        assertNotNull(beacon);
        assertNotNull(call(beacon, "test/BlockMixin", "getBeaconColorMultiplier"));

        ClassNode items = type(ACC_PUBLIC, "test/ItemMixin", "java/lang/Object", EXT + "IItemExtension");
        add(items, ACC_PUBLIC, "canEquip", "(" + STACK + SLOT + "Lnet/minecraft/world/entity/Entity;)Z", ICONST_1, IRETURN);
        apply(items);
        assertNotNull(find(items, "canEquip", "(" + STACK + SLOT + "Lnet/minecraft/world/entity/LivingEntity;)Z"));
    }

    @Test
    void anInterfacesDefaultIsBridgedInTheInterface() {
        String old = "(" + STATE + "Lnet/minecraft/world/phys/HitResult;Lnet/minecraft/world/level/BlockGetter;" + POS + "Lnet/minecraft/world/entity/player/Player;)" + STACK;
        ClassNode picked = type(ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT, "test/Picked", "java/lang/Object", EXT + "IBlockExtension");
        add(picked, ACC_PUBLIC, "getCloneItemStack", old, ACONST_NULL, ARETURN);
        apply(picked);
        MethodNode bridge = find(picked, "getCloneItemStack", old.replace("BlockGetter", "LevelReader"));
        assertNotNull(bridge);
        MethodInsnNode call = call(bridge, "test/Picked", "getCloneItemStack");
        assertNotNull(call);
        assertEquals(INVOKEINTERFACE, call.getOpcode());
    }

    @Test
    void anInterfaceOfNoBlockGetsNone() {
        ClassNode other = type(ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT, "test/Other", "java/lang/Object");
        add(other, ACC_PUBLIC, "getBeaconColorMultiplier", BEACON + "[F", ACONST_NULL, ARETURN);
        apply(other);
        assertNull(find(other, "getBeaconColorMultiplier", BEACON + "Ljava/lang/Integer;"));
    }

    @Test
    void aBlockClassStillGetsOneBridge() {
        ClassNode block = type(ACC_PUBLIC, "test/Tinted", "net/minecraft/world/level/block/Block", EXT + "IBlockExtension");
        add(block, ACC_PUBLIC, "getBeaconColorMultiplier", BEACON + "[F", ACONST_NULL, ARETURN);
        apply(block);
        assertEquals(1, block.methods.stream().filter(m -> m.desc.equals(BEACON + "Ljava/lang/Integer;")).count());
    }

    @Test
    void aBucketsOwnRuleIsAsked() {
        ClassNode bucket = type(ACC_PUBLIC, "test/Bucket", "net/minecraft/world/item/BucketItem");
        add(bucket, ACC_PROTECTED, "canBlockContainFluid", "(" + LEVEL + POS + STATE + ")Z", ICONST_1, IRETURN);
        apply(bucket);
        MethodNode bridge = find(bucket, "canBlockContainFluid", "(Lnet/minecraft/world/entity/player/Player;" + LEVEL + POS + STATE + ")Z");
        assertNotNull(bridge);
        int[] loaded = java.util.Arrays.stream(bridge.instructions.toArray()).filter(i -> i instanceof VarInsnNode).mapToInt(i -> ((VarInsnNode) i).var).toArray();
        assertEquals(List.of(0, 2, 3, 4), java.util.Arrays.stream(loaded).boxed().toList(), "this, level, position, state: not the player");
    }

    @Test
    void aContainersSuperCallReachesTheGamesHandler() {
        String base = "net/minecraft/world/level/block/entity/BaseContainerBlockEntity";
        ClassNode crate = type(ACC_PUBLIC, "test/Crate", base);
        MethodNode own = new MethodNode(ACC_PROTECTED, "createUnSidedHandler", HANDLER, null, null);
        own.instructions.add(new VarInsnNode(ALOAD, 0));
        own.instructions.add(new MethodInsnNode(INVOKESPECIAL, base, "createUnSidedHandler", HANDLER, false));
        own.instructions.add(new InsnNode(ARETURN));
        own.maxStack = 1;
        own.maxLocals = 1;
        crate.methods.add(own);
        apply(crate);
        assertNotNull(call(own, "legacyconnector/v1_20_1/Caps1201", "defaultUnSidedHandler"));
        assertFalse(java.util.Arrays.stream(own.instructions.toArray()).anyMatch(i -> i.getOpcode() == INVOKESPECIAL));
    }

    /** {@code IForgeItem.super.getEnchantmentLevel(..)} in a mod's interface: Forge's default, not the receiver's own method, which is the one that asks. */
    @Test
    void aSuperCallOfAnInterfaceReachesForgesDefault() {
        String enchantment = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyEnchantment;", helper = "org/kylebeep/legacyconnector/v1_20_1/migrate/Round17Compat";
        for (int opcode : new int[] {INVOKESPECIAL, INVOKEINTERFACE}) {
            ClassNode sharp = type(ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT, "test/Sharp", "java/lang/Object", EXT + "IItemExtension");
            MethodNode m = new MethodNode(ACC_PUBLIC, "getEnchantmentLevel", "(" + STACK + enchantment + ")I", null, null);
            for (int i = 0; i < 3; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
            m.instructions.add(new MethodInsnNode(opcode, EXT + "IItemExtension", "getEnchantmentLevel", "(" + STACK + enchantment + ")I", true));
            m.instructions.add(new InsnNode(IRETURN));
            m.maxStack = 3;
            m.maxLocals = 3;
            sharp.methods.add(m);
            apply(sharp);
            MethodNode after = find(sharp, "getEnchantmentLevel", "(" + STACK + enchantment + ")I");
            assertNotNull(call(after, helper, opcode == INVOKESPECIAL ? "defaultEnchantmentLevel" : "extensionEnchantmentLevel"));
        }
    }
}
