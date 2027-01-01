package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyMaterial1192;

/** 1.15's questions a block answered about a state it was given: the block's override first, and Block's own fields for that override's super call. */
class Blocks1152Test {
    private static final BlockGetter LEVEL = EmptyBlockGetter.INSTANCE;
    private static Ore ore;

    /** A block as the loader leaves a 1.15 mod's: overrides of methods 1.16 took away, their super calls sent to the helpers for those. */
    public static class Ore extends Block {
        public Ore(BlockBehaviour.Properties properties) {
            super(properties);
        }

        public float getDestroySpeed(BlockState state, BlockGetter level, BlockPos pos) {
            return 2 * Blocks1152.superDestroySpeed(this, state, level, pos);
        }

        public int getLightEmission(BlockState state) {
            return 1 + Blocks1152.superLightEmission(this, state);
        }

        public LegacyMaterial1192 getMaterial(BlockState state) {
            return LegacyMaterial1192.WOOD;
        }

        public boolean isSuffocating(BlockState state, BlockGetter level, BlockPos pos) {
            return !Blocks1152.superSuffocating(this, state, level, pos);
        }

        public boolean isRedstoneConductor(BlockState state, BlockGetter level, BlockPos pos) {
            return false;
        }

        public boolean isValidSpawn(BlockState state, BlockGetter level, BlockPos pos, EntityType<?> type) {
            return false;
        }
    }

    /** A 1.15 block that says for itself that a beacon pyramid may stand on it. */
    public static class Base extends Block {
        public Base(BlockBehaviour.Properties properties) {
            super(properties);
        }

        public boolean isBeaconBase(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos, BlockPos beacon) {
            return pos.getY() < beacon.getY() || BlockMembers1152.plainBeaconBase(this, state, level, pos, beacon);
        }
    }

    @Test
    void aBlocksOwnBeaconBaseIsAsked() {
        BlockState state = Blocks.STONE.defaultBlockState();
        assertEquals(null, BlockMembers1152.ownBeaconBase(state, null, BlockPos.ZERO, BlockPos.ZERO.above()), "a game block keeps the tag");
        BlockState own = new Base(BlockBehaviour.Properties.of()).defaultBlockState();
        assertTrue(BlockMembers1152.isBeaconBase(own, null, BlockPos.ZERO, BlockPos.ZERO.above()));
        assertFalse(BlockMembers1152.isBeaconBase(own, null, BlockPos.ZERO, BlockPos.ZERO), "its super call answers without asking it again");
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        ((MappedRegistry<Block>) BuiltInRegistries.BLOCK).unfreeze();
        ore = new Ore(BlockBehaviour.Properties.of().strength(3.0F).lightLevel(s -> 4).mapColor(MapColor.GOLD));
    }

    @Test
    void aSuperCallWithAnotherBlocksStateGetsTheBlocksOwnNumbers() {
        BlockState stone = Blocks.STONE.defaultBlockState();
        assertEquals(6.0F, ore.getDestroySpeed(stone, LEVEL, BlockPos.ZERO));
        assertEquals(6.0F, ore.getDestroySpeed(ore.defaultBlockState(), LEVEL, BlockPos.ZERO));
        assertEquals(5, ore.getLightEmission(stone));
        assertEquals(6.0F, Blocks1152.getDestroySpeed(ore, stone, LEVEL, BlockPos.ZERO), "asked from outside: the override");
        assertEquals(5, Blocks1152.getLightEmission(ore, stone));
        assertSame(MapColor.GOLD, Members1152.superMapColor(ore, stone, LEVEL, BlockPos.ZERO));
    }

    @Test
    void theBlocksOwnOverrideAnswers() {
        BlockState stone = Blocks.STONE.defaultBlockState();
        assertSame(LegacyMaterial1192.WOOD, Blocks1152.getMaterial(ore, stone));
        assertTrue(Blocks1152.isSuffocating(Blocks.STONE, stone, LEVEL, BlockPos.ZERO));
        assertFalse(Blocks1152.isSuffocating(ore, ore.defaultBlockState(), LEVEL, BlockPos.ZERO), "the override, which turns Block's answer round");
        assertFalse(Blocks1152.isRedstoneConductor(ore, stone, LEVEL, BlockPos.ZERO));
        assertTrue(Blocks1152.isRedstoneConductor(Blocks.STONE, stone, LEVEL, BlockPos.ZERO));
        assertFalse(Blocks1152.isValidSpawn(ore, stone, LEVEL, BlockPos.ZERO, EntityType.PIG));
        assertTrue(Blocks1152.isValidSpawn(Blocks.STONE, stone, LEVEL, BlockPos.ZERO, EntityType.PIG));
    }

    /** The furnace pattern of 1.15: the number copied from a furnace, which is dark by default in 1.21.1, given for the lit state only. */
    public static class Oven extends net.minecraft.world.level.block.RedstoneTorchBlock {
        public Oven(BlockBehaviour.Properties properties) {
            super(properties);
        }

        public int getLightEmission(BlockState state) {
            return state.getValue(LIT) ? Blocks1152.superLightEmission(this, state) : 0;
        }
    }

    @Test
    void theLightNumberIsTheBlocksNotAStates() {
        Oven oven = new Oven(BlockBehaviour.Properties.ofLegacyCopy(Blocks.FURNACE));
        Blocks1152.overrides(oven);
        assertEquals(13, oven.defaultBlockState().setValue(Oven.LIT, true).lightEmission);
        assertEquals(0, oven.defaultBlockState().setValue(Oven.LIT, false).lightEmission);
        assertEquals(13, Blocks1152.blockLight(oven), "the field, whatever the override made of the states");
        assertEquals(13, Blocks1152.getLightEmission(Blocks.FURNACE, Blocks.STONE.defaultBlockState()));
    }

    @Test
    void theStatesTakeTheMaterialTheOverrideAnswers() {
        var set = new java.util.HashMap<BlockState, LegacyMaterial1192>();
        Blocks1152.materials(ore, set::put);
        assertEquals(java.util.Map.of(ore.defaultBlockState(), LegacyMaterial1192.WOOD), set);
        set.clear();
        Blocks1152.materials(Blocks.STONE, set::put);
        assertTrue(set.isEmpty());
    }

    /** A mod's own stove: a lit state, off by default, and the light number of a furnace. */
    public static class Stove extends Block {
        static final net.minecraft.world.level.block.state.properties.BooleanProperty LIT = net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

        public Stove(BlockBehaviour.Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(LIT, false));
        }

        @Override
        protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LIT);
        }

        public int getLightEmission(BlockState state) {
            return state.getValue(LIT) ? Blocks1152.superLightEmission(this, state) : 0;
        }
    }

    @Test
    void aCopiedFurnaceGivesItsNumber() {
        assertEquals(13, new Block(Blocks1152.copy(Blocks.FURNACE)).defaultBlockState().lightEmission, "a block without a lit state");
        assertEquals(9, new Block(Blocks1152.copy(Blocks.REDSTONE_ORE)).defaultBlockState().lightEmission);
        assertEquals(3, Blocks1152.blockLight(Blocks.SEA_PICKLE));
        Stove stove = new Stove(Blocks1152.copy(Blocks.FURNACE));
        Blocks1152.overrides(stove);
        assertEquals(0, stove.defaultBlockState().lightEmission);
        assertEquals(13, stove.defaultBlockState().setValue(Stove.LIT, true).lightEmission);
        assertEquals(13, Blocks1152.propertiesLight(stove.properties()));
    }

    /** The map colour of a copy is the one the source was made with: a log's bark, a bed's wool. The colour by state failed on a block without an axis. */
    @Test
    void aCopyHasTheOneColourOfItsSource() {
        Block wall = new net.minecraft.world.level.block.WallBlock(Blocks1152.copy(Blocks.OAK_LOG));
        for (BlockState state : wall.getStateDefinition().getPossibleStates()) assertEquals(MapColor.PODZOL, state.getMapColor(LEVEL, BlockPos.ZERO));
        Block log = new net.minecraft.world.level.block.RotatedPillarBlock(Blocks1152.copy(Blocks.SPRUCE_LOG));
        for (BlockState state : log.getStateDefinition().getPossibleStates()) assertEquals(MapColor.COLOR_BROWN, state.getMapColor(LEVEL, BlockPos.ZERO));
        assertEquals(MapColor.WOOL, new Block(Blocks1152.copy(Blocks.RED_BED)).defaultMapColor());
        assertEquals(MapColor.STONE, new Block(Blocks1152.copy(Blocks.STONE)).defaultMapColor());
    }

    /** What 1.15's own classes answered, inherited by a mod's block of that class and answered to its super calls. */
    @Test
    void aBlockAnswersAsItsClassDid() {
        var lamp = new net.minecraft.world.level.block.RedstoneLampBlock(Blocks1152.lightLevel(Blocks1152.of(LegacyMaterial1192.STONE), 15));
        BlockState off = lamp.defaultBlockState(), on = off.setValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT, true);
        assertEquals(0, off.lightEmission);
        assertEquals(15, on.lightEmission);
        assertEquals(0, Blocks1152.superLightEmission(lamp, off));
        assertEquals(15, Blocks1152.superLightEmission(lamp, on));
        assertTrue(on.isValidSpawn(LEVEL, BlockPos.ZERO, EntityType.PIG), "a lamp said yes, lit or not");
        BlockState glass = new net.minecraft.world.level.block.TransparentBlock(Blocks1152.of(LegacyMaterial1192.GLASS)).defaultBlockState();
        BlockState stone = new Block(Blocks1152.of(LegacyMaterial1192.STONE)).defaultBlockState();
        for (BlockState s : new BlockState[] {glass, stone}) {
            s.initCache();
            assertEquals(s == stone, s.isSuffocating(LEVEL, BlockPos.ZERO));
            assertEquals(s == stone, s.isViewBlocking(LEVEL, BlockPos.ZERO));
            assertEquals(s == stone, s.isRedstoneConductor(LEVEL, BlockPos.ZERO));
            assertEquals(s == stone, s.isValidSpawn(LEVEL, BlockPos.ZERO, EntityType.PIG));
            assertEquals(s == stone, Blocks1152.superSuffocating(s.getBlock(), s, LEVEL, BlockPos.ZERO));
        }
    }

    /** 1.15.2 copied the material: a copied lamp conducts redstone (its glass is a solid one), a copied glass does not, whatever the sound. */
    @Test
    void aCopyKeepsTheMaterial() {
        BlockState lamp = new Block(Blocks1152.copy(Blocks.REDSTONE_LAMP)).defaultBlockState();
        lamp.initCache();
        assertTrue(lamp.isRedstoneConductor(LEVEL, BlockPos.ZERO));
        assertSame(LegacyMaterial1192.GLASS, Blocks1152.getMaterial(new Block(Blocks1152.copy(Blocks.BEACON)), lamp));
        assertSame(LegacyMaterial1192.STONE, Blocks1152.getMaterial(new Block(Blocks1152.copy(Blocks.END_PORTAL_FRAME)), lamp));
        assertSame(LegacyMaterial1192.PLANT, Blocks1152.getMaterial(new Block(Blocks1152.copy(Blocks.CHORUS_FLOWER)), lamp));
        assertSame(LegacyMaterial1192.PLANT, Blocks1152.getMaterial(new Block(Blocks1152.copy(Blocks.CHORUS_PLANT)), lamp));
        Block machine = new Block(Blocks1152.of(LegacyMaterial1192.METAL).sound(net.minecraft.world.level.block.SoundType.GLASS));
        Block copied = new Block(Blocks1152.copy(machine));
        BlockState state = copied.defaultBlockState();
        state.initCache();
        assertSame(LegacyMaterial1192.METAL, Blocks1152.getMaterial(copied, state));
        assertTrue(state.isRedstoneConductor(LEVEL, BlockPos.ZERO));
        Block pane = new Block(Blocks1152.copy(new Block(Blocks1152.of(LegacyMaterial1192.GLASS).sound(net.minecraft.world.level.block.SoundType.STONE))));
        pane.defaultBlockState().initCache();
        assertFalse(pane.defaultBlockState().isRedstoneConductor(LEVEL, BlockPos.ZERO));
    }

    /** The search for an override runs once per class: chunks ask for every block they draw. */
    @Test
    void anOverrideIsLookedUpOncePerClass() throws Throwable {
        var first = Blocks1152.override(Glowing.class, "emissiveRendering", boolean.class, BlockState.class);
        assertTrue(first != null && first == Blocks1152.override(Glowing.class, "emissiveRendering", boolean.class, BlockState.class));
        assertSame(null, Blocks1152.override(Block.class, "emissiveRendering", boolean.class, BlockState.class));
        Block one = new Glowing(Blocks1152.of(LegacyMaterial1192.STONE), Blocks.STONE), two = new Glowing(Blocks1152.of(LegacyMaterial1192.STONE), Blocks.MAGMA_BLOCK);
        assertTrue((boolean) first.invokeExact(two, two.defaultBlockState()) == Blocks1152.emissiveRendering(two, two.defaultBlockState()));
        assertTrue((boolean) first.invokeExact(one, one.defaultBlockState()) == Blocks1152.emissiveRendering(one, one.defaultBlockState()));
    }

    /** A block with its own answers, and a slab that asks its full block with its own state. */
    public static class Glowing extends Block {
        private final Block parent;

        public Glowing(BlockBehaviour.Properties properties, Block parent) {
            super(properties);
            this.parent = parent;
        }

        public boolean emissiveRendering(BlockState state) {
            return parent == null || BlockMembers1152.emissiveRendering(parent, state);
        }

        public boolean hasPostProcess(BlockState state, BlockGetter level, BlockPos pos) {
            return !Blocks1152.superHasPostProcess(this, state, level, pos);
        }
    }

    @Test
    void glowAndPostProcessAreAskedOfTheBlock() {
        Glowing full = new Glowing(Blocks1152.of(LegacyMaterial1192.STONE), null), slab = new Glowing(Blocks1152.of(LegacyMaterial1192.STONE), full),
                dark = new Glowing(Blocks1152.of(LegacyMaterial1192.STONE), Blocks.STONE);
        for (Glowing g : new Glowing[] {full, slab, dark}) Blocks1152.overrides(g);
        assertTrue(full.defaultBlockState().emissiveRendering(LEVEL, BlockPos.ZERO));
        assertTrue(slab.defaultBlockState().emissiveRendering(LEVEL, BlockPos.ZERO));
        assertFalse(dark.defaultBlockState().emissiveRendering(LEVEL, BlockPos.ZERO));
        assertTrue(full.defaultBlockState().hasPostProcess(LEVEL, BlockPos.ZERO));
        // inherited from the game's class, and not copied from its block
        BlockState magma = new net.minecraft.world.level.block.MagmaBlock(Blocks1152.of(LegacyMaterial1192.STONE)).defaultBlockState();
        assertTrue(magma.emissiveRendering(LEVEL, BlockPos.ZERO));
        assertTrue(magma.hasPostProcess(LEVEL, BlockPos.ZERO));
        assertFalse(new Block(Blocks1152.copy(Blocks.MAGMA_BLOCK)).defaultBlockState().emissiveRendering(LEVEL, BlockPos.ZERO));
    }
}
