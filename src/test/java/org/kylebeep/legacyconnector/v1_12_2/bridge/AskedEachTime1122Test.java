package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks;
import legacyconnector.v1_12_2.net.minecraftforge.registries.ForgeRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.RegistryBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.BreakExperience;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BlockExperience1201;
import testmod1122.Asked1122;
import testmod1122.OwnRegistry1122.Quiet;
import testmod1122.OwnRegistry1122.Spell;

/** What Forge 1.12.2 asked a mod each time, where one answer at registration is not enough; and what a mod's registry was told to answer. */
class AskedEachTime1122Test {
    private static final BlockPos AT = new BlockPos(3, 70, -5);

    private static RegistryAsItWas blocks;

    @AfterAll
    static void close() throws Exception {
        if (blocks != null) blocks.restore();
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
    }

    private static BlockState host(Block legacy) {
        var block = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        legacy.mcc$modern = block;
        return block.defaultBlockState();
    }

    /** PlayerInteractionManager.tryHarvestBlock: harvestBlock, then dropXpOnBlockBreak with the break event's experience. */
    @Test
    void aBlockThatHarvestsItselfGivesItsExperience() throws Exception {
        var payer = new Asked1122.Payer();
        var state = host(payer);
        var level = BlocksLevel.of(Map.of(AT, state)).withServer().withWorldData();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        state.getBlock().playerDestroy(level, player, AT, state, null, ItemStack.EMPTY);
        assertEquals(1, payer.harvested);
        assertEquals(List.of(9), payer.paid);
        BreakExperience.set(level, AT, 20, null);
        state.getBlock().playerDestroy(level, player, AT, state, null, ItemStack.EMPTY);
        assertEquals(List.of(9, 20), payer.paid, "what a handler of the break event set comes first");
        assertNull(BreakExperience.take(level, AT), "and is given once");
        BreakExperience.set(level, AT, 0, null);
        state.getBlock().playerDestroy(level, player, AT, state, null, ItemStack.EMPTY);
        assertEquals(List.of(9, 20), payer.paid);
    }

    /** BlockEvent.BreakEvent asked getExpDrop before the block went, once; its handlers and the ground got that answer. */
    @Test
    void theExperienceIsFromBeforeTheBreak() throws Exception {
        var standing = new Asked1122.Standing();
        var state = host(standing);
        var level = BlocksLevel.of(Map.of(AT, state)).withServer().withWorldData();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        assertTrue(state.canHarvestBlock(level, AT, player));
        var world = WorldBridge1122.wrap(level);
        var at = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(AT);
        var miner = (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) EntityBridge1122.wrap(player);
        var blocks = BlocksLevel.class.getDeclaredField("blocks");
        blocks.setAccessible(true);
        var told = new java.util.ArrayList<Integer>();
        assertTrue(BlockExperience1201.breaking(level, AT, player, () -> {
            told.add(new legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.BreakEvent(world, at, standing.getDefaultState(), miner).getExpToDrop());
            try {
                ((Map<?, ?>) blocks.get(level)).remove(AT);
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
            state.getBlock().playerDestroy(level, player, AT, state, null, ItemStack.EMPTY);
            told.add(BlockExperience1201.ofDrops(state, level, AT, null, player, ItemStack.EMPTY, () -> state.getExpDrop(level, AT, null, player, ItemStack.EMPTY)));
            return true;
        }));
        assertEquals(List.of(9), standing.paid, "with a harvestBlock of its own");
        assertEquals(List.of(9, 9), told, "the break event, and the game's own drops");
        assertEquals(1, standing.asked);
    }

    /** ForgeHooks.canHarvestBlock asked getHarvestTool and getHarvestLevel at every break. */
    @Test
    void theToolIsAskedForEachTime() throws Exception {
        var tooled = new Asked1122.Tooled();
        var state = host(tooled);
        var level = BlocksLevel.of(Map.of(AT, state)).withServer();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        var view = (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) EntityBridge1122.wrap(player);
        var world = WorldBridge1122.wrap(level);
        var pos = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(AT);
        tooled.level = 2;
        assertTrue(state.canHarvestBlock(level, AT, player));
        assertTrue(ForgeHooks.canHarvestBlock(tooled, view, world, pos));
        tooled.level = 3;
        assertFalse(state.canHarvestBlock(level, AT, player));
        assertFalse(ForgeHooks.canHarvestBlock(tooled, view, world, pos));
    }

    /** Block.getOffset asked getOffsetType at every position: a setting may switch it. */
    @Test
    void theOffsetIsAskedForEachTime() throws Exception {
        var shifty = new Asked1122.Shifty();
        shifty.setRegistryName(new ResourceLocation("testmod:asked_shifty"));
        BlockBridge1122.register(shifty);
        var state = ((net.minecraft.world.level.block.Block) shifty.mcc$modern).defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state));
        assertEquals(Vec3.ZERO, state.getOffset(level, AT));
        shifty.type = Block.EnumOffsetType.XZ;
        var moved = state.getOffset(level, AT);
        assertNotEquals(Vec3.ZERO, moved);
        assertEquals(0.0, moved.y);
        shifty.type = Block.EnumOffsetType.NONE;
        assertEquals(Vec3.ZERO, state.getOffset(level, AT));
        state.initCache();
        assertFalse(state.blocksMotion(), "a plant is no obstacle to water");
    }

    /**
     * A block with a collision box that answers NONE while it is registered (a crop, a pebble pile): the end of loading, where the game refuses an offset
     * with a collision box unless the shape is dynamic, passes; the box is there before any world is; a later answer still counts.
     */
    @Test
    void aSolidBlockWithoutAnOffsetLoadsAndMayGetOneLater() throws Exception {
        var solid = new Asked1122.Shifty(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK);
        solid.setRegistryName(new ResourceLocation("testmod:asked_solid_shifty"));
        BlockBridge1122.register(solid);
        var state = ((net.minecraft.world.level.block.Block) solid.mcc$modern).defaultBlockState();
        for (var each : state.getBlock().getStateDefinition().getPossibleStates()) each.initCache();
        var bounds = state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        assertFalse(bounds.isEmpty());
        assertEquals(new net.minecraft.world.phys.AABB(0, 0, 0, 1, 1, 1), bounds.bounds());
        assertEquals(Vec3.ZERO, state.getOffset(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
        var level = BlocksLevel.of(Map.of(AT, state));
        assertEquals(Vec3.ZERO, state.getOffset(level, AT));
        solid.type = Block.EnumOffsetType.XZ;
        state.initCache();
        assertNotEquals(Vec3.ZERO, state.getOffset(level, AT));
        assertFalse(state.getCollisionShape(level, AT).isEmpty());
        for (var each : state.getBlock().getStateDefinition().getPossibleStates()) assertTrue(each.blocksMotion(), "water does not wash a solid block away");
    }

    /**
     * What 1.12.2's flowing water asked (BlockDynamicLiquid.isBlocked): the material's blocksMovement, whatever the block's shape or offset. The game keeps
     * no shape of these blocks and would call every one of them not solid.
     */
    @Test
    void waterStopsAtASolidBlockWhateverItsOffset() throws Exception {
        for (var type : Block.EnumOffsetType.values()) {
            assertWashedAway(false, legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK, type, "rock");
            assertWashedAway(false, legacyconnector.v1_12_2.net.minecraft.block.material.Material.GLASS, type, "glass");
            assertWashedAway(true, legacyconnector.v1_12_2.net.minecraft.block.material.Material.PLANTS, type, "plant");
            assertWashedAway(true, legacyconnector.v1_12_2.net.minecraft.block.material.Material.CIRCUITS, type, "ladder");
            assertWashedAway(true, legacyconnector.v1_12_2.net.minecraft.block.material.Material.WEB, type, "web");
        }
    }

    /** A thin block whose shape the game keeps: its box alone would call it not solid. */
    @Test
    void waterStopsAtAThinRail() throws Exception {
        var rail = new Asked1122.Thin(legacyconnector.v1_12_2.net.minecraft.block.material.Material.IRON);
        rail.setRegistryName(new ResourceLocation("testmod:thin_rail"));
        BlockBridge1122.register(rail);
        for (var state : ((net.minecraft.world.level.block.Block) rail.mcc$modern).getStateDefinition().getPossibleStates()) {
            state.initCache();
            assertFalse(state.getBlock().hasDynamicShape());
            assertEquals(0.125D, state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).max(net.minecraft.core.Direction.Axis.Y));
            assertTrue(state.blocksMotion());
            assertFalse(state.canBeReplaced(net.minecraft.world.level.material.Fluids.WATER));
        }
    }

    /** BlockDynamicLiquid.isBlocked named the portals' and the structure void's materials, which do not block movement. */
    @Test
    void waterStopsAtAPortalOfAMod() throws Exception {
        var materials = List.of(legacyconnector.v1_12_2.net.minecraft.block.material.Material.PORTAL, legacyconnector.v1_12_2.net.minecraft.block.material.Material.STRUCTURE_VOID, legacyconnector.v1_12_2.net.minecraft.block.material.Material.PLANTS, legacyconnector.v1_12_2.net.minecraft.block.material.Material.WEB);
        for (int i = 0; i < materials.size(); i++) {
            var block = new Asked1122.Thin(materials.get(i));
            block.setRegistryName(new ResourceLocation("testmod:portal_" + i));
            BlockBridge1122.register(block);
            var state = ((net.minecraft.world.level.block.Block) block.mcc$modern).defaultBlockState();
            state.initCache();
            assertFalse(state.blocksMotion());
            assertEquals(i < 2, org.kylebeep.legacyconnector.core.FluidProof.refuses(state, net.minecraft.world.level.material.Fluids.WATER), "material " + i);
        }
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.refuses(net.minecraft.world.level.block.Blocks.SHORT_GRASS.defaultBlockState(), net.minecraft.world.level.material.Fluids.WATER));
    }

    /** BlockDynamicLiquid.canFlowInto asked the material each time a liquid came to it: not only what it said when the block was made. */
    @Test
    void aFlowingLiquidAsksTheMaterial() {
        var water = net.minecraft.world.level.material.Fluids.WATER;
        var lava = net.minecraft.world.level.material.Fluids.LAVA;
        var material = new Asked1122.Gate();
        var gate = host(new Asked1122.Thin(material));
        material.asked = 0;
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.refuses(gate, water));
        assertTrue(material.asked > 0, "the material was not asked");
        material.shut = true;
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.refuses(gate, water));
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.refuses(gate, lava));
        var wet = host(new Asked1122.Thin(legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER));
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.refuses(wet, water), "its own material");
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.refuses(wet, net.minecraft.world.level.material.Fluids.FLOWING_WATER));
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.refuses(wet, lava));
        var hot = host(new Asked1122.Thin(legacyconnector.v1_12_2.net.minecraft.block.material.Material.LAVA));
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.refuses(hot, water));
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.refuses(hot, lava));
    }

    /** The material decides, also where the block was made solid because it said so then. */
    @Test
    void aMaterialThatOpensLaterLetsTheLiquidIn() {
        var water = net.minecraft.world.level.material.Fluids.WATER;
        var material = new Asked1122.Gate();
        material.shut = true;
        var block = new Asked1122.Of(material);
        block.setRegistryName(new ResourceLocation("testmod:gate"));
        BlockBridge1122.register(block);
        var state = ((net.minecraft.world.level.block.Block) block.mcc$modern).defaultBlockState();
        state.initCache();
        assertTrue(state.blocksMotion());
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.holds(!state.blocksMotion(), state, water, s -> true));
        material.shut = false;
        assertTrue(state.blocksMotion(), "what it was given");
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.holds(!state.blocksMotion(), state, water, s -> true));
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.holds(false, stone, water, s -> true));
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.holds(true, net.minecraft.world.level.block.Blocks.SHORT_GRASS.defaultBlockState(), water, s -> true));
    }

    /** BlockDynamicLiquid knew no collision boxes: a cube of a material that does not block movement was washed away. */
    @Test
    void aCollisionBoxClosesNoSide() throws Exception {
        var east = net.minecraft.core.Direction.EAST;
        var to = AT.relative(east);
        var from = net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
        var water = net.minecraft.world.level.material.Fluids.WATER;
        var level = BlocksLevel.of(Map.of(AT, from));
        for (boolean open : new boolean[] {true, false}) {
            var block = new Asked1122.Of(open ? legacyconnector.v1_12_2.net.minecraft.block.material.Material.CIRCUITS : legacyconnector.v1_12_2.net.minecraft.block.material.Material.IRON);
            block.setRegistryName(new ResourceLocation("testmod:cube_" + open));
            BlockBridge1122.register(block);
            var state = ((net.minecraft.world.level.block.Block) block.mcc$modern).defaultBlockState();
            state.initCache();
            level.put(to, state);
            boolean game = !net.minecraft.world.phys.shapes.Shapes.mergedFaceOccludes(from.getCollisionShape(level, AT), state.getCollisionShape(level, to), east);
            assertFalse(game, "a whole cube");
            assertEquals(open, org.kylebeep.legacyconnector.core.FluidProof.passes(game, east, level, AT, from, to, state, water, s -> true));
            // getNewLiquid asks from the block towards the water
            assertEquals(open, org.kylebeep.legacyconnector.core.FluidProof.passes(game, east.getOpposite(), level, to, state, AT, from, water, s -> true));
            var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
            assertFalse(org.kylebeep.legacyconnector.core.FluidProof.passes(false, east, level, AT, stone, to, state, water, s -> true), "the stone's own side");
        }
    }

    /** What the mixin takes hold of. */
    @Test
    void theGameStillAsksThere() throws Exception {
        var flowing = net.minecraft.world.level.material.FlowingFluid.class;
        assertSame(boolean.class, flowing.getDeclaredMethod("canHoldFluid", net.minecraft.world.level.BlockGetter.class, BlockPos.class, BlockState.class,
                net.minecraft.world.level.material.Fluid.class).getReturnType());
        assertSame(boolean.class, flowing.getDeclaredMethod("canPassThroughWall", net.minecraft.core.Direction.class, net.minecraft.world.level.BlockGetter.class,
                BlockPos.class, BlockState.class, BlockPos.class, BlockState.class).getReturnType());
    }

    /** A mod's fluid of a material of its own gives way to the game's water and lava, as in canFlowInto. */
    @Test
    void theGamesLiquidsTakeThePlaceOfAFluidOfAnotherMaterial() {
        var own = new legacyconnector.v1_12_2.net.minecraft.block.material.MaterialLiquid(legacyconnector.v1_12_2.net.minecraft.block.material.MapColor.PINK);
        for (var liquid : List.of(net.minecraft.world.level.material.Fluids.WATER, net.minecraft.world.level.material.Fluids.FLOWING_WATER,
                net.minecraft.world.level.material.Fluids.LAVA, net.minecraft.world.level.material.Fluids.FLOWING_LAVA)) {
            assertTrue(FluidBridge1122.givesWay(own, liquid));
            assertEquals(net.minecraft.world.level.material.Fluids.LAVA.isSame(liquid),
                    FluidBridge1122.givesWay(legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER, liquid));
            assertFalse(FluidBridge1122.givesWay(legacyconnector.v1_12_2.net.minecraft.block.material.Material.LAVA, liquid));
        }
        assertFalse(FluidBridge1122.givesWay(own, net.minecraft.world.level.material.Fluids.EMPTY));
    }

    /** checkForMixing and updateTick asked the material of the block beside and below. */
    @Test
    void lavaOnTheWaterMaterial() throws Exception {
        org.kylebeep.legacyconnector.core.LavaOnOldWaterCheck.of(host(new Asked1122.Thin(legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER)),
                host(new Asked1122.Thin(legacyconnector.v1_12_2.net.minecraft.block.material.Material.PLANTS)));
    }

    /** A mod whose material fails: the liquid's tick goes on, into a plain block and not into a fluid. */
    @Test
    void aMaterialThatFailsDoesNotStopTheLiquid() {
        var broken = new legacyconnector.v1_12_2.net.minecraft.block.material.Material(legacyconnector.v1_12_2.net.minecraft.block.material.MapColor.PINK) {
            private boolean fails;

            @Override
            public boolean blocksMovement() {
                if (fails) throw new IllegalStateException("no material now");
                return false;
            }
        };
        // a state of the mod's own class: the game's asks the block and has an answer when that fails
        var state = (legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class}, (self, method, args) -> {
                    if (broken.fails || !method.getName().equals("getMaterial")) throw new IllegalStateException("no material now");
                    return broken;
                });
        var fluid = new Block(broken) {
            {
                setDefaultState(state);
            }
        };
        assertTrue(FluidBridge1122.givesWay(fluid, net.minecraft.world.level.material.Fluids.WATER));
        var plain = host(new Asked1122.Thin(broken));
        broken.fails = true;
        assertFalse(FluidBridge1122.givesWay(fluid, net.minecraft.world.level.material.Fluids.WATER));
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.refuses(plain, net.minecraft.world.level.material.Fluids.WATER));
    }

    private static void assertWashedAway(boolean washed, legacyconnector.v1_12_2.net.minecraft.block.material.Material material, Block.EnumOffsetType type,
            String name) throws Exception {
        var block = new Asked1122.Shifty(material);
        block.type = type;
        String id = "testmod:washed_" + name + "_" + type.name().toLowerCase(java.util.Locale.ROOT);
        block.setRegistryName(new ResourceLocation(id));
        BlockBridge1122.register(block);
        for (var state : ((net.minecraft.world.level.block.Block) block.mcc$modern).getStateDefinition().getPossibleStates()) {
            state.initCache();
            assertTrue(state.getBlock().hasDynamicShape(), id);
            assertEquals(!washed, state.blocksMotion(), id);
            assertEquals(washed, state.canBeReplaced(net.minecraft.world.level.material.Fluids.WATER), id);
        }
    }

    private static Spell spell(String name) {
        return new Spell().setRegistryName(new ResourceLocation(name));
    }

    /** ForgeRegistry.getValue, getKey and getID answered the default entry for what is unknown. */
    @Test
    void anUnknownEntryIsTheDefaultOne() {
        var key = new ResourceLocation("testmod:none");
        var reg = (ForgeRegistry<Spell>) new RegistryBuilder<Spell>().setName(new ResourceLocation("testmod:asked_spells")).setType(Spell.class).setDefaultKey(key).create();
        assertNull(reg.getValue(new ResourceLocation("testmod:fire")), "not registered yet");
        Spell none = spell("testmod:none"), fire = spell("testmod:fire");
        reg.registerAll(none, fire);
        assertSame(fire, reg.getValue(new ResourceLocation("testmod:fire")));
        assertSame(none, reg.getValue(new ResourceLocation("testmod:ice")));
        assertSame(none, reg.getValue(12345));
        assertEquals(key, reg.getKey(new Spell()));
        assertEquals(reg.getID(none), reg.getID(new Spell()));
        assertNotEquals(reg.getID(none), reg.getID(fire));
        assertFalse(reg.containsKey(new ResourceLocation("testmod:ice")));
        var plain = (ForgeRegistry<Quiet>) new RegistryBuilder<Quiet>().setName(new ResourceLocation("testmod:asked_quiet")).setType(Quiet.class).create();
        assertNull(plain.getValue(new ResourceLocation("testmod:ice")));
        assertEquals(-1, plain.getID(new Quiet()));
    }
}
