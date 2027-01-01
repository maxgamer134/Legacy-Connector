package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What 1.12.2's generators test themselves and the modern features leave to their placement: soil under a tree, snow under an ice path. */
class PlacementTests1122Test {
    private static final BlockPos AT = new BlockPos(3, 11, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** One block up to y 10, another above it. */
    private static class Ground extends World {
        final IBlockState ground, above;
        final Map<BlockPos, IBlockState> set = new HashMap<>();

        Ground(IBlockState ground, IBlockState above) {
            super((LevelAccessor) null);
            this.ground = ground;
            this.above = above;
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            IBlockState s = set.get(pos);
            return s != null ? s : pos.getY() <= 10 ? ground : above;
        }

        @Override
        public boolean isAirBlock(BlockPos pos) {
            return getBlockState(pos) == Blocks.AIR.getDefaultState();
        }

        @Override
        public boolean setBlockState(BlockPos pos, IBlockState state, int flags) {
            set.put(pos, state);
            return true;
        }
    }

    @Test
    void everyTreeAsksTheBlockUnderIt() {
        List<BlockPos> asked = new ArrayList<>();
        List<WorldGenAbstractTree> trees = List.of(
                new WorldGenBigTree(false) { @Override public boolean mcc$canSustain(World w, BlockPos p) { asked.add(p); return false; } },
                new WorldGenBirchTree(false, false) { @Override public boolean mcc$canSustain(World w, BlockPos p) { asked.add(p); return false; } },
                new WorldGenBirchTree(false, true) { @Override public boolean mcc$canSustain(World w, BlockPos p) { asked.add(p); return false; } },
                new WorldGenCanopyTree(false) { @Override public boolean mcc$canSustain(World w, BlockPos p) { asked.add(p); return false; } },
                new WorldGenMegaJungle(false, 10, 20, null, null) { @Override public boolean mcc$canSustain(World w, BlockPos p) { asked.add(p); return false; } },
                new WorldGenMegaPineTree(false, true) { @Override public boolean mcc$canSustain(World w, BlockPos p) { asked.add(p); return false; } },
                new WorldGenSavannaTree(false) { @Override public boolean mcc$canSustain(World w, BlockPos p) { asked.add(p); return false; } },
                new WorldGenSwamp() { @Override public boolean mcc$canSustain(World w, BlockPos p) { asked.add(p); return false; } },
                new WorldGenTaiga1() { @Override public boolean mcc$canSustain(World w, BlockPos p) { asked.add(p); return false; } },
                new WorldGenTaiga2(false) { @Override public boolean mcc$canSustain(World w, BlockPos p) { asked.add(p); return false; } });
        World w = new Ground(Blocks.LEAVES.getDefaultState(), Blocks.AIR.getDefaultState());
        for (WorldGenAbstractTree tree : trees) {
            asked.clear();
            assertFalse(tree.generate(w, new Random(1L), AT));
            assertEquals(List.of(AT.down()), asked, tree.getClass().getSuperclass().getSimpleName());
        }
    }

    /** The original's space test accepts water at the foot of the trunk only. */
    @Test
    void theSwampOakStandsInWaterOneBlockDeepAndNoDeeper() {
        for (int deep = 0; deep <= 3; deep++) {
            int top = 10 + deep;
            List<BlockPos> asked = new ArrayList<>();
            var tree = new WorldGenSwamp() { @Override public boolean mcc$canSustain(World w, BlockPos p) { asked.add(p); return false; } };
            World lake = new Ground(Blocks.DIRT.getDefaultState(), Blocks.AIR.getDefaultState()) {
                @Override
                public IBlockState getBlockState(BlockPos pos) {
                    return pos.getY() > 10 && pos.getY() <= top ? Blocks.WATER.getDefaultState() : super.getBlockState(pos);
                }

                /** The room for the trunk is read from the modern block. */
                @Override
                public net.minecraft.world.level.block.state.BlockState mcc$stateAtLegacy(BlockPos pos) {
                    return org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(getBlockState(pos));
                }
            };
            Random rand = new Random(9L), original = new Random(9L);
            assertFalse(tree.generate(lake, rand, new BlockPos(3, top + 1, 5)));
            assertEquals(deep <= 1 ? List.of(AT.down()) : List.of(), asked, "water " + deep + " deep");
            original.nextInt(4);
            assertEquals(original.nextInt(), rand.nextInt());
        }
    }

    /** Read from the bytecode: every tree takes its size from the mod's random before it looks at the place. */
    @Test
    void aRefusedTreeHasTakenTheNumbersOfItsSize() {
        World leaves = new Ground(Blocks.LEAVES.getDefaultState(), Blocks.AIR.getDefaultState());
        refused(leaves, new WorldGenBirchTree(false, false), r -> r.nextInt(3));
        refused(leaves, new WorldGenBirchTree(false, true), r -> { r.nextInt(3); r.nextInt(7); });
        refused(leaves, new WorldGenCanopyTree(false), r -> { r.nextInt(3); r.nextInt(2); });
        refused(leaves, new WorldGenSavannaTree(false), r -> { r.nextInt(3); r.nextInt(3); });
        refused(leaves, new WorldGenSwamp(), r -> r.nextInt(4));
        refused(leaves, new WorldGenTaiga1(), r -> { int h = r.nextInt(5) + 7, bare = h - r.nextInt(2) - 3; r.nextInt(h - bare + 1); });
        refused(leaves, new WorldGenTaiga2(false), r -> { r.nextInt(4); r.nextInt(2); r.nextInt(2); });
        refused(leaves, new WorldGenMegaPineTree(false, true), r -> { r.nextInt(3); r.nextInt(15); });
        refused(leaves, new WorldGenMegaJungle(false, 10, 20, null, null), r -> { r.nextInt(3); r.nextInt(20); });
        refused(leaves, new WorldGenBigTree(false), Random::nextLong);
    }

    private static void refused(World world, WorldGenAbstractTree tree, java.util.function.Consumer<Random> original) {
        for (long seed = 0; seed < 6; seed++) {
            Random rand = new Random(seed), expected = new Random(seed);
            assertFalse(tree.generate(world, rand, AT));
            original.accept(expected);
            assertEquals(expected.nextLong(), rand.nextLong(), tree.getClass().getSimpleName());
        }
    }

    /** A mod's block is asked with the sapling, as 1.12.2 did; one that overrides nothing holds no tree, whatever its material. */
    @Test
    void theSaplingCanBeAskedFor() {
        var sapling = org.junit.jupiter.api.Assertions.assertInstanceOf(legacyconnector.v1_12_2.net.minecraftforge.common.IPlantable.class, Blocks.SAPLING);
        World w = new Ground(Blocks.DIRT.getDefaultState(), Blocks.AIR.getDefaultState());
        var up = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP;
        var plain = new legacyconnector.v1_12_2.net.minecraft.block.Block(legacyconnector.v1_12_2.net.minecraft.block.material.Material.GROUND) {};
        assertFalse(plain.canSustainPlant(plain.getDefaultState(), w, AT.down(), up, sapling));
        assertTrue(Blocks.DIRT.canSustainPlant(Blocks.DIRT.getDefaultState(), w, AT.down(), up, sapling));
    }

    @Test
    void anIcePathLiesOnSnowOnly() {
        Ground dirt = new Ground(Blocks.DIRT.getDefaultState(), Blocks.AIR.getDefaultState());
        Random rand = new Random(3L);
        assertFalse(new WorldGenIcePath(4).generate(dirt, rand, AT.up(4)));
        assertTrue(dirt.set.isEmpty());
        assertEquals(new Random(3L).nextInt(), rand.nextInt());

        for (long seed = 0; seed < 8; seed++) {
            Ground snow = new Ground(Blocks.SNOW.getDefaultState(), Blocks.AIR.getDefaultState());
            assertTrue(new WorldGenIcePath(4).generate(snow, new Random(seed), AT.up(4)));
            int r = new Random(seed).nextInt(4 - 2) + 2;
            assertEquals((r == 2 ? 13 : 29) * 2, snow.set.size(), "radius " + r); // y 9 and 10 of the three layers are ground
            for (var s : snow.set.values()) assertEquals(Blocks.PACKED_ICE, s.getBlock());
        }
    }

    /** 1.12.2 asked a mod's block isAir, isLeaves and isWood before the list of vanilla blocks: under a roof of a mod's logs and leaves an oak has room. */
    @Test
    void anOakHasRoomBesideAModsLogsAndLeaves() {
        var oak = new WorldGenTrees(false);
        World w = new Ground(Blocks.DIRT.getDefaultState(), Blocks.AIR.getDefaultState());
        assertTrue(oak.mcc$roomIn(new legacyconnector.v1_12_2.net.minecraft.block.BlockLog() {}.getDefaultState(), w, AT), "log");
        assertTrue(oak.mcc$roomIn(ofMaterial(legacyconnector.v1_12_2.net.minecraft.block.material.Material.LEAVES), w, AT), "leaves");
        assertFalse(oak.mcc$roomIn(ofMaterial(legacyconnector.v1_12_2.net.minecraft.block.material.Material.WOOD), w, AT), "planks");
        assertFalse(oak.mcc$roomIn(ofMaterial(legacyconnector.v1_12_2.net.minecraft.block.material.Material.PLANTS), w, AT), "plant");
        assertFalse(oak.mcc$roomIn(ofMaterial(legacyconnector.v1_12_2.net.minecraft.block.material.Material.VINE), w, AT), "tall grass");
    }

    private static IBlockState ofMaterial(legacyconnector.v1_12_2.net.minecraft.block.material.Material material) {
        return new legacyconnector.v1_12_2.net.minecraft.block.Block(material) {}.getDefaultState();
    }

    @Test
    void theVanillaBlocksATreeHasRoomIn() {
        for (var b : List.of(net.minecraft.world.level.block.Blocks.AIR, net.minecraft.world.level.block.Blocks.OAK_LEAVES, net.minecraft.world.level.block.Blocks.OAK_SAPLING,
                net.minecraft.world.level.block.Blocks.VINE, net.minecraft.world.level.block.Blocks.GRASS_BLOCK, net.minecraft.world.level.block.Blocks.DIRT,
                net.minecraft.world.level.block.Blocks.PODZOL)) {
            assertTrue(WorldGenAbstractTree.growsInto(b.defaultBlockState()), b.toString());
        }
        for (var b : List.of(net.minecraft.world.level.block.Blocks.WATER, net.minecraft.world.level.block.Blocks.SHORT_GRASS, net.minecraft.world.level.block.Blocks.SNOW,
                net.minecraft.world.level.block.Blocks.POPPY, net.minecraft.world.level.block.Blocks.STONE)) {
            assertFalse(WorldGenAbstractTree.growsInto(b.defaultBlockState()), b.toString());
        }
    }

    /** A tree of a mod, which decides itself what it grows into; the block in the world is given. */
    private static WorldGenTrees choosy(net.minecraft.world.level.block.Block there, Boolean answer) {
        return new WorldGenTrees(false) {
            @Override
            public net.minecraft.world.level.block.state.BlockState mcc$modernAt(World world, BlockPos pos) {
                return there.defaultBlockState();
            }

            @Override
            public boolean canGrowInto(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
                return answer != null ? answer : super.canGrowInto(block);
            }
        };
    }

    /** 1.12.2 asked canGrowInto for every block that is not air, leaves or wood, vanilla's too. */
    @Test
    void aModsTreeDecidesWhatItGrowsInto() {
        World water = new Ground(Blocks.WATER.getDefaultState(), Blocks.WATER.getDefaultState());
        World dirt = new Ground(Blocks.DIRT.getDefaultState(), Blocks.DIRT.getDefaultState());
        World leaves = new Ground(Blocks.LEAVES.getDefaultState(), Blocks.LEAVES.getDefaultState());
        assertFalse(choosy(net.minecraft.world.level.block.Blocks.WATER, null).isReplaceable(water, AT));
        assertTrue(choosy(net.minecraft.world.level.block.Blocks.WATER, true).isReplaceable(water, AT));
        assertTrue(choosy(net.minecraft.world.level.block.Blocks.DIRT, null).isReplaceable(dirt, AT));
        assertFalse(choosy(net.minecraft.world.level.block.Blocks.DIRT, false).isReplaceable(dirt, AT));
        assertTrue(choosy(net.minecraft.world.level.block.Blocks.OAK_LEAVES, false).isReplaceable(leaves, AT)); // leaves are not asked about
    }

    /** Generators of mods ask Blocks.VINE itself where it hangs (the Twilight Forest's swamps were full of vines in the air). */
    @Test
    void aVineHangsOnASolidWallOnly() {
        World open = new Ground(Blocks.STONE.getDefaultState(), Blocks.AIR.getDefaultState());
        World wall = new Ground(Blocks.STONE.getDefaultState(), Blocks.AIR.getDefaultState()) {
            @Override
            public IBlockState getBlockState(BlockPos pos) {
                return pos.getX() > 3 ? Blocks.STONE.getDefaultState() : super.getBlockState(pos);
            }
        };
        for (var side : legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.values()) {
            assertFalse(Blocks.VINE.canPlaceBlockOnSide(open, AT.up(9), side), "in the air, " + side);
            // the side is the face of the wall it hangs on: the wall stands to the east
            assertEquals(side == legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.WEST, Blocks.VINE.canPlaceBlockOnSide(wall, AT.up(9), side), "at a wall, " + side);
        }
    }

    /** A mod's soil is asked with the sapling. */
    @Test
    void aModsBlockDecidesWhetherItHoldsATree() {
        var oak = new WorldGenTrees(false);
        World w = new Ground(Blocks.DIRT.getDefaultState(), Blocks.AIR.getDefaultState());
        assertFalse(oak.mcc$soil(ofMaterial(legacyconnector.v1_12_2.net.minecraft.block.material.Material.GROUND), w, AT.down()));
        var soil = new legacyconnector.v1_12_2.net.minecraft.block.Block(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK) {
            @Override
            public boolean canSustainPlant(IBlockState state, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, BlockPos pos,
                    legacyconnector.v1_12_2.net.minecraft.util.EnumFacing direction, legacyconnector.v1_12_2.net.minecraftforge.common.IPlantable plantable) {
                return plantable == Blocks.SAPLING && direction == legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP;
            }
        };
        assertTrue(oak.mcc$soil(soil.getDefaultState(), w, AT.down()));
    }

    @Test
    void aTreeOnMyceliumIsRefused() throws Exception {
        withDirtTag(() -> {
            var asks = new WorldGenBirchTree(false, false) {
                @Override
                public net.minecraft.world.level.block.state.BlockState mcc$modernAt(World world, BlockPos pos) {
                    return (pos.getX() == 0 ? net.minecraft.world.level.block.Blocks.PODZOL : net.minecraft.world.level.block.Blocks.MYCELIUM).defaultBlockState();
                }
            };
            assertTrue(asks.mcc$canSustain(null, new BlockPos(0, 10, 0)));
            assertFalse(asks.mcc$canSustain(null, new BlockPos(1, 10, 0)));
        });
    }

    /** The modern game counts mycelium as dirt; the tags are bound for this test only, or every soil tag would be empty and the test would prove nothing. */
    private static void withDirtTag(Runnable test) throws Exception {
        var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bind.setAccessible(true);
        var blocks = List.of(net.minecraft.world.level.block.Blocks.PODZOL, net.minecraft.world.level.block.Blocks.MYCELIUM);
        var before = blocks.stream().map(b -> b.builtInRegistryHolder().tags().toList()).toList();
        try {
            for (var b : blocks) bind.invoke(b.builtInRegistryHolder(), List.of(net.minecraft.tags.BlockTags.DIRT));
            test.run();
        } finally {
            for (int i = 0; i < blocks.size(); i++) bind.invoke(blocks.get(i).builtInRegistryHolder(), before.get(i));
        }
    }
}
