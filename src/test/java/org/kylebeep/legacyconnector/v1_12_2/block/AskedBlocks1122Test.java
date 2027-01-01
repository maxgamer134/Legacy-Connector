package org.kylebeep.legacyconnector.v1_12_2.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.base.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves;
import legacyconnector.v1_12_2.net.minecraft.block.BlockPortal;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.block.state.pattern.BlockPattern;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenShrub;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** The questions 1.12.2 asked a mod's block, read from the bytecode of World, WorldServer, BlockLog, BlockLeaves, WorldGenShrub, WorldGenMinable and Block. */
class AskedBlocks1122Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    static class Odd extends Block {
        final List<String> asked = new ArrayList<>();
        boolean air, leaves, ore, now = true;

        Odd() {
            super(Material.ROCK);
        }

        @Override
        public boolean isAir(IBlockState state, IBlockAccess world, BlockPos pos) {
            return air;
        }

        @Override
        public boolean canBeReplacedByLeaves(IBlockState state, IBlockAccess world, BlockPos pos) {
            return leaves;
        }

        @Override
        public boolean isReplaceableOreGen(IBlockState state, IBlockAccess world, BlockPos pos, Predicate<IBlockState> target) {
            asked.add("ore " + target.apply(Blocks.STONE.getDefaultState()) + " " + target.apply(state));
            return ore;
        }

        @Override
        public boolean requiresUpdates() {
            return now;
        }

        @Override
        public void updateTick(World world, BlockPos pos, IBlockState state, Random rand) {
            asked.add("tick " + pos.getY());
            if (pos.getY() < AT.getY() + 2) world.scheduleUpdate(pos.up(), this, 5);
        }
    }

    static class Leaf extends BlockLeaves {
        final List<BlockPos> told = new ArrayList<>();

        @Override
        public void beginLeavesDecay(IBlockState state, World world, BlockPos pos) {
            told.add(pos);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.BlockPlanks.EnumType getWoodType(int meta) {
            return null;
        }

        @Override
        public List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> onSheared(legacyconnector.v1_12_2.net.minecraft.item.ItemStack item, IBlockAccess world, BlockPos pos, int fortune) {
            return List.of();
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer createBlockState() {
            return new legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer(this, CHECK_DECAY, DECAYABLE);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return 0;
        }
    }

    private static Odd odd;
    private static Leaf leaf;
    private BlocksLevel level;
    private World world;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        odd = new Odd();
        odd.mcc$modern = new Legacy1122PlainBlock(odd, BlockBehaviour.Properties.of());
        leaf = new Leaf();
        leaf.mcc$modern = new Legacy1122PlainBlock(leaf, BlockBehaviour.Properties.of());
        tags(net.minecraft.world.level.block.Blocks.OAK_LOG, List.of(net.minecraft.tags.BlockTags.LOGS));
        tags(net.minecraft.world.level.block.Blocks.OAK_LEAVES, List.of(net.minecraft.tags.BlockTags.LEAVES));
        tags(net.minecraft.world.level.block.Blocks.GRASS_BLOCK, List.of(net.minecraft.tags.BlockTags.DIRT));
    }

    @AfterAll
    static void untag() throws ReflectiveOperationException {
        tags(net.minecraft.world.level.block.Blocks.OAK_LOG, List.of());
        tags(net.minecraft.world.level.block.Blocks.OAK_LEAVES, List.of());
        tags(net.minecraft.world.level.block.Blocks.GRASS_BLOCK, List.of());
    }

    private static void tags(net.minecraft.world.level.block.Block block, List<?> tags) throws ReflectiveOperationException {
        var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bind.setAccessible(true);
        bind.invoke(block.builtInRegistryHolder(), tags);
    }

    @BeforeEach
    void enter() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        level.writes = true;
        world = WorldBridge1122.wrap((net.minecraft.world.level.Level) level);
        odd.asked.clear();
        odd.air = odd.leaves = odd.ore = false;
        odd.now = true;
        leaf.told.clear();
    }

    private static net.minecraft.core.BlockPos at(BlockPos pos) {
        return new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ());
    }

    @Test
    void aBlockSaysItselfWhetherItIsAir() {
        level.put(at(AT), modern(odd));
        assertFalse(world.isAirBlock(AT));
        assertFalse(WorldBridge1122.access(level).isAirBlock(AT));
        odd.air = true;
        assertTrue(world.isAirBlock(AT));
        assertTrue(WorldBridge1122.access(level).isAirBlock(AT));
    }

    private static net.minecraft.world.level.block.state.BlockState modern(Block block) {
        return ((net.minecraft.world.level.block.Block) block.mcc$modern).defaultBlockState();
    }

    /** Four blocks around a log, one around a leaf; a corner further off hears nothing. */
    @Test
    void leavesHearOfTheGamesLogs() {
        BlockPos near = AT.add(4, -4, 4), far = AT.add(5, 0, 0), beside = AT.add(1, 1, 1);
        for (BlockPos p : List.of(near, far, beside)) level.put(at(p), modern(leaf));
        level.put(at(AT), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState());
        world.setBlockToAir(AT);
        assertEquals(java.util.Set.of(near, beside), java.util.Set.copyOf(leaf.told));
        assertEquals(2, leaf.told.size());
        leaf.told.clear();
        level.put(at(AT), net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState());
        world.setBlockToAir(AT);
        assertEquals(List.of(beside), leaf.told);
        leaf.told.clear();
        level.put(at(AT), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        world.setBlockToAir(AT);
        assertEquals(List.of(), leaf.told);
    }

    /** The bush asks {@code canBeReplacedByLeaves}, which a block may answer without being air or leaves. */
    @Test
    void theBushAsksWhatItsLeavesReplace() {
        for (boolean takes : new boolean[] {true, false}) {
            odd.leaves = takes;
            level.put(at(AT.down()), net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
            level.put(at(AT), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            BlockPos beside = AT.east();
            level.put(at(beside), modern(odd));
            new WorldGenShrub(Blocks.LOG.getDefaultState(), Blocks.LEAVES.getDefaultState()).generate(world, new Random(4L), AT);
            assertEquals(!takes, level.getBlockState(at(beside)).getBlock() == odd.mcc$modern, "" + takes);
        }
    }

    @Test
    void theVeinAsksEachBlock() {
        for (boolean takes : new boolean[] {false, true}) {
            odd.ore = takes;
            odd.asked.clear();
            for (int x = 0; x < 16; x++) for (int y = 60; y < 80; y++) for (int z = 0; z < 16; z++) level.put(new net.minecraft.core.BlockPos(x, y, z), modern(odd));
            new WorldGenMinable(Blocks.GOLD_ORE.getDefaultState(), 8).generate(world, new Random(3L), new BlockPos(0, 70, 0));
            assertFalse(odd.asked.isEmpty());
            assertEquals("ore true false", odd.asked.get(0), "it is handed what the vein looks for");
            boolean gold = false;
            for (int x = 0; x < 16; x++) for (int y = 60; y < 80; y++) for (int z = 0; z < 16; z++)
                gold |= level.getBlockState(new net.minecraft.core.BlockPos(x, y, z)).is(net.minecraft.world.level.block.Blocks.GOLD_ORE);
            assertEquals(takes, gold);
        }
    }

    private void column() {
        for (int i = 0; i < 4; i++) level.put(at(AT.up(i)), modern(odd));
    }

    /** {@code immediateBlockTick} runs the update and, at once too, those it asks for; then the world is as before. */
    @Test
    void anUpdateAtOnceTakesItsOwnAlong() {
        column();
        world.immediateBlockTick(AT, odd.getDefaultState(), new Random(1L));
        assertEquals(List.of("tick 70", "tick 71", "tick 72"), odd.asked);
        assertFalse(World.mcc$get$scheduledUpdatesAreImmediate(world));
    }

    @Test
    void aBlockThatDoesNotWantThatIsUpdatedATickLater() {
        column();
        odd.now = false;
        List<Integer> delays = new ArrayList<>();
        var noting = new World(level) {
            @Override
            public void scheduleBlockUpdate(BlockPos pos, Block block, int delay, int priority) {
                delays.add(delay);
            }
        };
        noting.immediateBlockTick(AT, odd.getDefaultState(), new Random(1L));
        assertEquals(List.of("tick 70"), odd.asked);
        assertEquals(List.of(1), delays);
        noting.scheduleUpdate(AT, odd, 5);
        assertEquals(List.of(1, 5), delays);
    }

    /** Forge's method, which a mod's portal overrides. */
    @Test
    void aPortalHasItsOwnPattern() {
        var own = new BlockPattern.PatternHelper(AT, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.NORTH, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP, null, 1, 1, 1);
        BlockPortal portal = new BlockPortal() {
            @Override
            public BlockPattern.PatternHelper createPatternHelper(World world, BlockPos pos) {
                return own;
            }
        };
        assertSame(own, portal.createPatternHelper(world, AT));
    }

    /** {@code Block.isReplaceable} reads the state's material: a mod that answers another one there is replaced. */
    @Test
    void anotherMaterialMakesItReplaceable() {
        Block soft = new Block(Material.ROCK) {
            @Override
            public Material getMaterial(IBlockState state) {
                return Material.VINE;
            }
        };
        soft.mcc$modern = new Legacy1122PlainBlock(soft, BlockBehaviour.Properties.of());
        var state = modern(soft);
        level.put(at(AT), state);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.ZERO, net.minecraft.core.Direction.UP, at(AT), false);
        var context = new net.minecraft.world.item.context.BlockPlaceContext(level, null, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE), hit);
        assertTrue(state.canBeReplaced(context));
    }

    /** The crop is asked {@code canSustainBush} first, as every bush. */
    @Test
    void farmlandAsksTheCrop() {
        List<IBlockState> asked = new ArrayList<>();
        var crop = new legacyconnector.v1_12_2.net.minecraft.block.BlockCrops() {
            @Override
            public boolean canSustainBush(IBlockState state) {
                asked.add(state);
                return false;
            }
        };
        IBlockState soil = Blocks.FARMLAND.getDefaultState();
        assertTrue(soil.getBlock().canSustainPlant(soil, world, AT, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP, crop));
        assertEquals(1, asked.size());
    }
}
