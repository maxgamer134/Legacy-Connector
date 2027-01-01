package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.loader.transform.OneCall1201;
import org.kylebeep.legacyconnector.testsupport.SmallLevel;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyMaterial1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Materials1192;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import testentries.StrippableBlock1165;

/** Blocks and tools of 1.16.5 and older: what a copied block drops for, what a tool type and the hoe's table reach, who writes on a sign. */
class OldBlocksAndTools1165Test {
    private static final String PICKAXE = "minecraft:mineable/pickaxe", AXE = "minecraft:mineable/axe", IRON = "minecraft:needs_iron_tool";
    private static final String PROPERTIES = "net/minecraft/world/level/block/state/BlockBehaviour$Properties";

    @BeforeAll
    static void boot() {
        GameForTests.living();
        ((MappedRegistry<?>) BuiltInRegistries.BLOCK).unfreeze();
    }

    @AfterEach
    void theGamesTable() {
        Harvest1165.setTillables(null);
    }

    private static BlockBehaviour.Properties of(LegacyMaterial1192 material) {
        return Materials1192.of(material);
    }

    @Test
    void aCopyKeepsToolAndLevel() {
        Block ore = new Block(Harvest1165.harvestLevel(Harvest1165.harvestTool(of(LegacyMaterial1192.STONE).requiresCorrectToolForDrops(), ToolType1165.PICKAXE), 2));
        for (String version : new String[] {"1.14.4", "1.15.2", "1.16.5"}) {
            var copy = (BlockBehaviour.Properties) OneCall1201.ofStatic(version, PROPERTIES, "ofFullCopy",
                    "(Lnet/minecraft/world/level/block/state/BlockBehaviour;)L" + PROPERTIES + ";", ore);
            assertSame(ToolType1165.PICKAXE, Harvest1165.getHarvestTool(copy), version);
            assertEquals(2, Harvest1165.getHarvestLevel(copy), version);
            assertEquals(Set.of(PICKAXE, IRON), Harvest1165.tagsOf(new SlabBlock(copy), false), version);
        }
        assertEquals(2, Harvest1165.getHarvestLevel(ore.properties()));
    }

    @Test
    void aBlockThatNamesNoToolIsDugByItsMaterial() {
        assertEquals(Set.of(PICKAXE), Harvest1165.tagsOf(new Block(of(LegacyMaterial1192.STONE).requiresCorrectToolForDrops()), true));
        assertEquals(Set.of(PICKAXE), Harvest1165.tagsOf(new Block(of(LegacyMaterial1192.METAL)), true));
        assertEquals(Set.of(PICKAXE), Harvest1165.tagsOf(new Block(Materials1192.copyInPlace(Blocks.IRON_BLOCK)), true));
        assertEquals(Set.of(AXE), Harvest1165.tagsOf(new Block(of(LegacyMaterial1192.WOOD)), true));
        assertEquals(Set.of(), Harvest1165.tagsOf(new Block(of(LegacyMaterial1192.WOOD).requiresCorrectToolForDrops()), true), "an axe was not the correct tool");
        assertEquals(Set.of(), Harvest1165.tagsOf(new Block(of(LegacyMaterial1192.DIRT).requiresCorrectToolForDrops()), true));
        assertEquals(Set.of(), Harvest1165.tagsOf(new Block(of(LegacyMaterial1192.STONE).requiresCorrectToolForDrops()), false), "1.17 has the tags itself");
        assertEquals(Set.of(PICKAXE), Harvest1165.tagsOf(new Block(Harvest1165.harvestLevel(of(LegacyMaterial1192.STONE), 2)), true), "a level without a tool");
    }

    private static UseOnContext click(SmallLevel level, BlockPos pos, Direction face) {
        return new UseOnContext(level, null, InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_HOE), new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false));
    }

    @Test
    void aModsOwnToolTypeReachesTheBlock() {
        ToolType1165 cutter = ToolType1165.get("cutter");
        assertSame(cutter, Harvest1165.toolTypeOf(Harvest1165.abilityOf(cutter)));
        assertSame(ToolType1165.PICKAXE, Harvest1165.toolTypeOf(Harvest1165.abilityOf(ToolType1165.PICKAXE)));
        assertSame(ItemAbilities.AXE_STRIP, Harvest1165.abilityOf(ToolType1165.AXE));
        assertNull(Harvest1165.toolTypeOf(ItemAbility.get("cutter")), "a modern mod's ability is none of 1.16's");
        StrippableBlock1165 block = new StrippableBlock1165();
        SmallLevel level = SmallLevel.make().with(BlockPos.ZERO, block.defaultBlockState());
        assertSame(Blocks.DIAMOND_BLOCK.defaultBlockState(),
                Harvest1165.toolModifiedState(block.defaultBlockState(), level, BlockPos.ZERO, null, ItemStack.EMPTY, cutter));
        assertSame(cutter, block.asked);
        block.asked = null;
        Harvest1165.blockToolModifiedState(block, block.defaultBlockState(), level, BlockPos.ZERO, null, ItemStack.EMPTY, cutter);
        assertSame(cutter, block.asked);
        assertNull(Harvest1165.toolModifiedState(Blocks.STONE.defaultBlockState(), level, BlockPos.ZERO, null, ItemStack.EMPTY, cutter));
    }

    private static BlockEvent.BlockToolModificationEvent till(BlockState state, BlockState above, Direction face) {
        SmallLevel level = SmallLevel.make().with(BlockPos.ZERO, state).with(BlockPos.ZERO.above(), above);
        var event = new BlockEvent.BlockToolModificationEvent(state, click(level, BlockPos.ZERO, face), ItemAbilities.HOE_TILL, false);
        Harvest1165.onTill(event);
        return event;
    }

    @Test
    void theHoesTable() throws Exception {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "testmod/Soils";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "table", "()Ljava/util/Map;", null, null);
        m.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, "net/minecraft/world/item/HoeItem", "TILLABLES", "Ljava/util/Map;"));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        node.methods.add(m);
        @SuppressWarnings("unchecked")
        var table = (Map<Block, BlockState>) OneCall1201.define("1.16.5", node).getMethod("table").invoke(null);
        assertSame(Harvest1165.tillables(), table);
        assertEquals(4, table.size());
        assertSame(Blocks.FARMLAND.defaultBlockState(), table.get(Blocks.DIRT_PATH));

        BlockState air = Blocks.AIR.defaultBlockState(), clay = Blocks.CLAY.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState();
        BlockState mud = Blocks.MUD.defaultBlockState();
        assertSame(clay, till(clay, air, Direction.UP).getFinalState());
        table.put(Blocks.CLAY, mud);
        assertSame(mud, till(clay, air, Direction.UP).getFinalState());
        assertSame(clay, till(clay, dirt, Direction.UP).getFinalState(), "a block above");
        assertSame(clay, till(clay, air, Direction.DOWN).getFinalState(), "from below");
        var grass = till(Blocks.GRASS_BLOCK.defaultBlockState(), air, Direction.UP);
        assertSame(grass.getState(), grass.getFinalState(), "the game answers for its own entries");
        assertFalse(grass.isCanceled());
        assertSame(mud, Harvest1165.baseToolModifiedState(Blocks.CLAY, clay, null, null, null, ItemStack.EMPTY, ToolType1165.HOE));
        table.remove(Blocks.DIRT);
        assertTrue(till(dirt, air, Direction.UP).isCanceled(), "an entry a mod took out");
        table.put(Blocks.DIRT, mud);
        assertSame(mud, till(dirt, air, Direction.UP).getFinalState(), "an entry a mod changed");
    }

    @Test
    void whoMayWriteOnASign() throws Exception {
        SmallLevel level = SmallLevel.make();
        Player player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setUUID(new java.util.UUID(1, 2));
        SignBlockEntity sign = new SignBlockEntity(BlockPos.ZERO, Blocks.OAK_SIGN.defaultBlockState());
        assertNull(editor(sign));
        EntityAi1165.rememberEditor(sign, player);   // the game opens it (SignBlockEditorMixin)
        assertNull(editor(sign), "the sign itself says whether anyone may");
        sign.setAllowedPlayerEditor(player.getUUID());
        assertSame(player, editor(sign));
        sign.setAllowedPlayerEditor(new java.util.UUID(3, 4));
        assertNull(editor(sign), "someone else, who is nowhere");
        EntityAi1165.setAllowedPlayerEditor(sign, player);
        assertSame(player, editor(sign));
        EntityAi1165.setAllowedPlayerEditor(sign, null);
        assertNull(editor(sign));
    }

    private static Object editor(SignBlockEntity sign) {
        return OneCall1201.virtual("1.16.5", "net/minecraft/world/level/block/entity/SignBlockEntity", "getPlayerWhoMayEdit",
                "()Lnet/minecraft/world/entity/player/Player;", sign);
    }

    private static final String LIQUID = "(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/world/level/material/Fluid;)Z";

    @Test
    void aWaterloggedBlockHasNoRoomForWater() {
        String slab = "net/minecraft/world/level/block/SlabBlock";
        BlockState dry = Blocks.STONE_SLAB.defaultBlockState(), wet = dry.setValue(BlockStateProperties.WATERLOGGED, true);
        for (String version : new String[] {"1.16.5", "1.18.2", "1.19.2"}) {
            assertEquals(true, OneCall1201.virtual(version, slab, "canPlaceLiquid", LIQUID, Blocks.STONE_SLAB, null, BlockPos.ZERO, dry, Fluids.WATER), version);
            assertEquals(false, OneCall1201.virtual(version, slab, "canPlaceLiquid", LIQUID, Blocks.STONE_SLAB, null, BlockPos.ZERO, wet, Fluids.WATER), version);
        }
        assertEquals(true, OneCall1201.virtual("1.20.1", slab, "canPlaceLiquid", LIQUID, Blocks.STONE_SLAB, null, BlockPos.ZERO, wet, Fluids.WATER), "1.20.1 said yes");
    }

    /** A super call cannot go to a helper (it would come back to the override): it reaches the game's own default, where the layer's mixin answers for an old mod's block. */
    @Test
    void aSuperCallStaysOne() throws Exception {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "testmod/OwnSlab";
        node.superName = "net/minecraft/world/level/block/SlabBlock";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "canPlaceLiquid", LIQUID, null, null);
        for (int i = 0; i < 5; i++) m.instructions.add(new VarInsnNode(Opcodes.ALOAD, i));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.superName, "canPlaceLiquid", LIQUID, false));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        m.maxStack = m.maxLocals = 6;
        node.methods.add(m);
        OneCall1201.define("1.16.5", node);
        boolean kept = false;
        for (MethodNode x : node.methods) for (var in : x.instructions) if (in instanceof MethodInsnNode c && c.name.equals("canPlaceLiquid")) {
            assertFalse(c.owner.contains("Blocks1192"));
            kept |= c.getOpcode() == Opcodes.INVOKESPECIAL && c.desc.startsWith("(Lnet/minecraft/world/entity/player/Player;");
        }
        assertTrue(kept);
    }

    @Test
    void theNameOfACapability() {
        String owner = "legacyconnector/v1_20_1/net/minecraftforge/common/capabilities/Capability";
        var charge = new legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability<Object>("a/mod/Caps$ICharge");
        var items = legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER;
        assertEquals("a.mod.Caps$ICharge", OneCall1201.virtual("1.16.5", owner, "getName", "()Ljava/lang/String;", charge));
        assertEquals("net.minecraftforge.items.IItemHandler", OneCall1201.virtual("1.14.4", owner, "getName", "()Ljava/lang/String;", items));
        assertEquals("a/mod/Caps$ICharge", OneCall1201.virtual("1.18.2", owner, "getName", "()Ljava/lang/String;", charge));
        assertEquals("net/minecraftforge/items/IItemHandler", OneCall1201.virtual("1.20.1", owner, "getName", "()Ljava/lang/String;", items));
    }
}
