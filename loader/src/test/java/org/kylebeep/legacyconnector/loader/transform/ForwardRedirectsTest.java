package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class ForwardRedirectsTest {
    private static final String CHAT = "(Llegacyconnector/v1_6_4/net/minecraft/util/ChatMessageComponent;)V";

    private static ClassNode withCall(int opcode, String owner, String name, String desc) {
        ClassNode node = new ClassNode();
        node.name = "mod/Foo";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
        m.instructions.add(new MethodInsnNode(opcode, owner, name, desc, opcode == Opcodes.INVOKEINTERFACE));
        node.methods.add(m);
        return node;
    }

    private static MethodInsnNode call(ClassNode node) {
        return (MethodInsnNode) node.methods.get(0).instructions.getFirst();
    }

    @Test
    void virtualCallsOnShimTypesBecomeStaticAdapterCalls() {
        ClassNode node = withCall(Opcodes.INVOKEVIRTUAL, "legacyconnector/v1_7_10/net/minecraft/entity/player/EntityPlayer", "sendChatToPlayer", CHAT);
        assertEquals(1, ForwardRedirects.apply(node, LegacyVersion.V1_6_4));
        MethodInsnNode m = call(node);
        assertEquals(Opcodes.INVOKESTATIC, m.getOpcode());
        assertEquals("org/kylebeep/legacyconnector/v1_6_4/bridge/Redirects164", m.owner);
        assertEquals("(Ljava/lang/Object;Llegacyconnector/v1_6_4/net/minecraft/util/ChatMessageComponent;)V", m.desc);
        assertFalse(m.itf);
    }

    @Test
    void interfaceCallsAreRedirectedToo() {
        ClassNode node = withCall(Opcodes.INVOKEINTERFACE, "legacyconnector/v1_7_10/net/minecraft/command/ICommandSender", "sendChatToPlayer", CHAT);
        assertEquals(1, ForwardRedirects.apply(node, LegacyVersion.V1_6_4));
        assertEquals(Opcodes.INVOKESTATIC, call(node).getOpcode());
    }

    @Test
    void aModsOwnMethodOfTheSameNameIsLeftAlone() {
        ClassNode node = withCall(Opcodes.INVOKEVIRTUAL, "mod/MyPlayer", "sendChatToPlayer", CHAT);
        assertEquals(0, ForwardRedirects.apply(node, LegacyVersion.V1_6_4));
        assertEquals(Opcodes.INVOKEVIRTUAL, call(node).getOpcode());
    }

    /** Before 1.7 a world type had its own biomes; a 1.7.10 mod's call stays. */
    @Test
    void aWorldTypesBiomesAreItsOwnBefore17() {
        String type = "legacyconnector/v1_7_10/net/minecraft/world/WorldType", desc = "(Llegacyconnector/v1_7_10/net/minecraft/world/biome/BiomeGenBase;)V";
        for (String name : new String[] {"addNewBiome", "removeBiome"}) {
            for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_2_5, LegacyVersion.V1_3_2, LegacyVersion.V1_4_7, LegacyVersion.V1_5_2, LegacyVersion.V1_6_4}) {
                ClassNode node = withCall(Opcodes.INVOKEVIRTUAL, type, name, desc);
                assertEquals(1, ForwardRedirects.apply(node, v), v.id());
                assertEquals("org/kylebeep/legacyconnector/v1_6_4/bridge/TypeBiomes", call(node).owner);
            }
            assertEquals(0, ForwardRedirects.apply(withCall(Opcodes.INVOKEVIRTUAL, type, name, desc), LegacyVersion.V1_7_10));
        }
    }

    /** A wood type has a getMapColor() of its own: a rule with "=owner" holds for that class only (TechReborn 1.9.4). */
    @Test
    void aRuleWithAnExactOwnerLeavesOtherClassesAlone() {
        String block = "legacyconnector/v1_12_2/net/minecraft/block/", desc = "()L" + block + "material/MapColor;";
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_8_9, LegacyVersion.V1_9_4, LegacyVersion.V1_10_2, LegacyVersion.V1_11_2}) {
            ClassNode state = withCall(Opcodes.INVOKEINTERFACE, block + "state/IBlockState", "getMapColor", desc);
            assertEquals(1, ForwardRedirects.apply(state, v), v.id());
            assertEquals(Opcodes.INVOKESTATIC, call(state).getOpcode());
            ClassNode wood = withCall(Opcodes.INVOKEVIRTUAL, block + "BlockPlanks$EnumType", "getMapColor", desc);
            assertEquals(0, ForwardRedirects.apply(wood, v), v.id());
        }
    }

    @Test
    void staticRulesMatchTheOwnerAndKeepTheDescriptor() {
        String desc = "(Llegacyconnector/v1_6_4/cpw/mods/fml/common/IPlayerTracker;)V";
        ClassNode node = withCall(Opcodes.INVOKESTATIC, "legacyconnector/v1_7_10/cpw/mods/fml/common/registry/GameRegistry", "registerPlayerTracker", desc);
        assertEquals(1, ForwardRedirects.apply(node, LegacyVersion.V1_6_4));
        MethodInsnNode m = call(node);
        assertEquals("org/kylebeep/legacyconnector/v1_6_4/bridge/Players164", m.owner);
        assertEquals("registerPlayerTracker", m.name);
        assertEquals(desc, m.desc);
        ClassNode other = withCall(Opcodes.INVOKESTATIC, "legacyconnector/v1_7_10/cpw/mods/fml/common/registry/EntityRegistry", "registerPlayerTracker", desc);
        assertEquals(0, ForwardRedirects.apply(other, LegacyVersion.V1_6_4));
    }

    @Test
    void theOldFishingGettersReachTheRodInEveryVersionBefore1122() {
        for (LegacyVersion source : new LegacyVersion[] {LegacyVersion.V1_8_9, LegacyVersion.V1_9_4, LegacyVersion.V1_10_2, LegacyVersion.V1_11_2}) {
            for (String getter : new String[] {"getLuckOfSeaModifier", "getLureModifier"}) {
                String desc = "(Llegacyconnector/v1_12_2/net/minecraft/entity/EntityLivingBase;)I";
                ClassNode node = withCall(Opcodes.INVOKESTATIC, "legacyconnector/v1_12_2/net/minecraft/enchantment/EnchantmentHelper", getter, desc);
                assertEquals(1, ForwardRedirects.apply(node, source), source + " " + getter);
                assertEquals("org/kylebeep/legacyconnector/v1_11_2/bridge/Redirects1112", call(node).owner);
                assertEquals(getter + desc, call(node).name + call(node).desc);
            }
        }
    }

    @Test
    void versionsWithoutAForwardAreUntouched() {
        ClassNode node = withCall(Opcodes.INVOKEVIRTUAL, "legacyconnector/v1_7_10/net/minecraft/entity/player/EntityPlayer", "sendChatToPlayer", CHAT);
        assertEquals(0, ForwardRedirects.apply(node, LegacyVersion.V1_7_10));
        assertTrue(ForwardRedirects.rules(LegacyVersion.V1_6_4).size() >= 3);
    }

    @Test
    void vec3AndAabbPoolAccessorsReachTheStatelessPools() {
        ClassNode world = withCall(Opcodes.INVOKEVIRTUAL, "legacyconnector/v1_7_10/net/minecraft/world/World", "getWorldVec3Pool",
                "()Llegacyconnector/v1_6_4/net/minecraft/util/Vec3Pool;");
        assertEquals(1, ForwardRedirects.apply(world, LegacyVersion.V1_6_4));
        assertEquals("(Ljava/lang/Object;)Llegacyconnector/v1_6_4/net/minecraft/util/Vec3Pool;", call(world).desc);
        ClassNode box = withCall(Opcodes.INVOKESTATIC, "legacyconnector/v1_7_10/net/minecraft/util/AxisAlignedBB", "getAABBPool",
                "()Llegacyconnector/v1_6_4/net/minecraft/util/AABBPool;");
        assertEquals(1, ForwardRedirects.apply(box, LegacyVersion.V1_6_4));
        assertEquals("getAABBPool", call(box).name);
        assertEquals("org/kylebeep/legacyconnector/v1_6_4/bridge/Redirects164", call(box).owner);
    }

    @Test
    void theStaticNodeTypeLookupOf19And110GoesToTheShimsHelper() {
        String s = "legacyconnector/v1_12_2/net/minecraft/";
        String desc = "(L" + s + "world/IBlockAccess;III)L" + s + "pathfinding/PathNodeType;";
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_9_4, LegacyVersion.V1_10_2}) {
            ClassNode node = withCall(Opcodes.INVOKESTATIC, s + "pathfinding/WalkNodeProcessor", "getPathNodeType", desc);
            assertEquals(1, ForwardRedirects.apply(node, v), v.id());
            assertEquals(s + "pathfinding/WalkNodeProcessor.mcc$nodeType" + desc, call(node).owner + "." + call(node).name + call(node).desc);
            ClassNode virtual = withCall(Opcodes.INVOKEVIRTUAL, s + "pathfinding/WalkNodeProcessor", "getPathNodeType", desc);
            assertEquals(0, ForwardRedirects.apply(virtual, v), "an instance call stays");
        }
    }

    @Test
    void aRuleOfAStackLeavesTheSameMethodOfAnotherClass() {
        String s = "legacyconnector/v1_12_2/net/minecraft/";
        ClassNode stack = withCall(Opcodes.INVOKEVIRTUAL, s + "item/ItemStack", "getMetadata", "()I");
        assertEquals(1, ForwardRedirects.apply(stack, LegacyVersion.V1_8_9));
        assertEquals("itemMeta", call(stack).name);
        for (String other : new String[] {"item/EnumDyeColor", "block/BlockPlanks$EnumType", "block/BlockStone$EnumType"}) {
            assertEquals(0, ForwardRedirects.apply(withCall(Opcodes.INVOKEVIRTUAL, s + other, "getMetadata", "()I"), LegacyVersion.V1_8_9), other);
        }
    }

    @Test
    void theCraftingManagersShapelessRecipeReturnsNothing() {
        String s = "legacyconnector/v1_12_2/net/minecraft/item/";
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_8_9, LegacyVersion.V1_9_4, LegacyVersion.V1_10_2, LegacyVersion.V1_11_2}) {
            ClassNode node = withCall(Opcodes.INVOKEVIRTUAL, s + "crafting/CraftingManager", "addShapelessRecipe", "(L" + s + "ItemStack;[Ljava/lang/Object;)V");
            assertEquals(1, ForwardRedirects.apply(node, v), v.id());
            assertEquals("addRecipeShapeless", call(node).name);
        }
    }

    /** Forge up to 1.6.4 answers -1 for a setting that is no whole number, 1.7.10 stops with an error (More Swords 1.4.7, MiscPeripherals 1.5.2). */
    @Test
    void aSettingsWholeNumberIsAskedAsBefore17() {
        String property = "legacyconnector/v1_7_10/net/minecraftforge/common/config/Property";
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_2_5, LegacyVersion.V1_3_2, LegacyVersion.V1_4_7, LegacyVersion.V1_5_2, LegacyVersion.V1_6_4}) {
            ClassNode node = withCall(Opcodes.INVOKEVIRTUAL, property, "getInt", "()I");
            assertEquals(1, ForwardRedirects.apply(node, v), v.id());
            assertEquals("propertyInt", call(node).name);
            assertEquals(0, ForwardRedirects.apply(withCall(Opcodes.INVOKEVIRTUAL, property, "getInt", "(I)I"), v), "a call with its own fallback stays");
        }
        assertEquals(0, ForwardRedirects.apply(withCall(Opcodes.INVOKEVIRTUAL, property, "getInt", "()I"), LegacyVersion.V1_7_10));
    }
}
