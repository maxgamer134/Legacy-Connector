package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.worldgen.OriginalTrees;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/** The trees of 1.7.10, its podzol, cactus and End pillar, block for block and random number for random number as the original grew them. */
class OldTrees1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static BlockState modern(String name, int meta) {
        return BlockBridge.toModern(switch (name) {
            case "farmland" -> Blocks.farmland;
            case "dirt" -> Blocks.dirt;
            case "grass" -> Blocks.grass;
            case "sapling" -> Blocks.sapling;
            case "stone" -> Blocks.stone;
            case "water" -> Blocks.water;
            case "log" -> Blocks.log;
            case "leaves" -> Blocks.leaves;
            case "vine" -> Blocks.vine;
            case "cocoa" -> Blocks.cocoa;
            case "air" -> Blocks.air;
            case "log2" -> Blocks.log2;
            case "leaves2" -> Blocks.leaves2;
            case "sand" -> Blocks.sand;
            case "cactus" -> Blocks.cactus;
            case "obsidian" -> Blocks.obsidian;
            case "bedrock" -> Blocks.bedrock;
            case "end_stone" -> Blocks.end_stone;
            default -> throw new AssertionError(name);
        }, meta);
    }

    private static World world(Map<BlockPos, BlockState> blocks) {
        return new World(OriginalTrees.level(blocks)) {
            @Override
            public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
                blocks.put(new BlockPos(x, y, z), BlockBridge.toModern(block, meta));
                return true;
            }

            @Override
            public boolean spawnEntityInWorld(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
                return true;
            }
        };
    }

    @Test
    void asTheOriginalGrewThem() {
        var trees = OriginalTrees.of("1.7.10");
        assertEquals(96, trees.size());
        for (var tree : trees) {
            WorldGenerator generator = switch (tree.kind()) {
                case "oak" -> new WorldGenTrees(false);
                case "jungle" -> new WorldGenTrees(false, tree.minHeight(), 3, 3, true);
                case "birch" -> new WorldGenForest(false, false);
                case "pine" -> new WorldGenTaiga1();
                case "spruce" -> new WorldGenTaiga2(false);
                case "swamp" -> new WorldGenSwamp();
                case "savanna" -> new WorldGenSavannaTree(false);
                case "canopy" -> new WorldGenCanopyTree(false);
                case "megapine", "podzol" -> new WorldGenMegaPineTree(false, false);
                case "megaspruce" -> new WorldGenMegaPineTree(false, true);
                case "megajungle" -> new WorldGenMegaJungle(false, tree.minHeight(), 3, 3, 3);
                case "bigtree" -> new WorldGenBigTree(false);
                case "cactus" -> new WorldGenCactus();
                case "spikes" -> new WorldGenSpikes(Blocks.end_stone);
                default -> new WorldGenForest(false, true);
            };
            var blocks = tree.world(OldTrees1710Test::modern);
            Random random = new Random(tree.seed());
            var at = tree.at();
            boolean grew = true;
            if (tree.kind().equals("podzol")) ((WorldGenMegaPineTree) generator).func_150524_b(world(blocks), random, at.getX(), at.getY(), at.getZ());
            else grew = generator.generate(world(blocks), random, at.getX(), at.getY(), at.getZ());
            assertEquals(tree.grew(), grew, tree.toString());
            assertEquals(tree.grown(OldTrees1710Test::modern), OriginalTrees.comparable(blocks), tree.toString());
            assertEquals(tree.next(), random.nextLong(), tree.toString());
        }
    }

    /** The giant jungle tree of 1.4.7 to 1.6.4, whose mods make a {@code WorldGenHugeTrees} itself: not the tree 1.7.10 made of it. */
    @Test
    void theGiantTreeOfOlderVersions() {
        var trees = OriginalTrees.of("1.6.4");
        assertEquals(15, trees.size());
        for (var tree : trees) {
            var blocks = tree.world(OldTrees1710Test::modern);
            Random random = new Random(tree.seed());
            var at = tree.at();
            boolean grew = new WorldGenHugeTrees(false, tree.minHeight(), 3, 3).generate(world(blocks), random, at.getX(), at.getY(), at.getZ());
            assertEquals(tree.grew(), grew, tree.toString());
            assertEquals(tree.grown(OldTrees1710Test::modern), OriginalTrees.comparable(blocks), tree.toString());
            assertEquals(tree.next(), random.nextLong(), tree.toString());
        }
    }

    /** 1.7.10's rule, for the game's own cactus: the four sides are free of solid blocks and the block below holds it. A block on top does not count. */
    @Test
    void aCactusColumnStays() {
        var blocks = new java.util.HashMap<BlockPos, BlockState>();
        blocks.put(new BlockPos(0, 63, 0), modern("sand", 0));
        for (int y = 64; y < 67; y++) blocks.put(new BlockPos(0, y, 0), modern("cactus", 0));
        var world = world(blocks);
        for (int y = 64; y < 67; y++) assertTrue(Blocks.cactus.canBlockStay(world, 0, y, 0), "height " + y);
        for (var side : java.util.List.of(new BlockPos(-1, 65, 0), new BlockPos(1, 65, 0), new BlockPos(0, 65, -1), new BlockPos(0, 65, 1))) {
            blocks.put(side, modern("stone", 0));
            assertFalse(Blocks.cactus.canBlockStay(world, 0, 65, 0), "solid at " + side);
            blocks.remove(side);
        }
        blocks.put(new BlockPos(0, 63, 0), modern("stone", 0));
        assertFalse(Blocks.cactus.canBlockStay(world, 0, 64, 0), "on stone");
    }

    /** Forge's default in 1.7.10: what was no full block when it was made. Leaves were one at that moment, so no tree overwrites another tree's leaves. */
    @Test
    void whatLeavesReplace() {
        var world = world(Map.of());
        for (var block : java.util.List.of(Blocks.air, Blocks.torch, Blocks.vine, Blocks.tallgrass, Blocks.snow_layer, Blocks.stone_slab, Blocks.water)) {
            assertTrue(block.canBeReplacedByLeaves(world, 0, 64, 0), block.toString());
        }
        for (var block : java.util.List.of(Blocks.leaves, Blocks.leaves2, Blocks.stone, Blocks.log)) assertFalse(block.canBeReplacedByLeaves(world, 0, 64, 0), block.toString());
    }

    /** The same for a mod's block: a leaf made from BlockLeaves is a full block, one that was never opaque is not. */
    @Test
    void whatLeavesReplaceOfAMod() {
        var world = world(Map.of());
        var bush = new Block(legacyconnector.v1_7_10.net.minecraft.block.material.Material.leaves) {
            @Override
            public boolean isOpaqueCube() {
                return false;
            }
        };
        assertTrue(bush.canBeReplacedByLeaves(world, 0, 64, 0));
        assertFalse(new Block(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock) { }.canBeReplacedByLeaves(world, 0, 64, 0));
        assertFalse(new Leaves().canBeReplacedByLeaves(world, 0, 64, 0), "leaves of a mod");
        assertFalse(new Leaves().isOpaqueCube(), "and one still sees through them");
        assertTrue(new Leaves() {
            @Override
            public boolean isOpaqueCube() {
                return false;
            }
        }.canBeReplacedByLeaves(world, 0, 64, 0), "leaves that say they were never opaque");
        Blocks.leaves.setGraphicsLevel(true);
        assertFalse(new Leaves() {
            @Override
            public boolean isOpaqueCube() {
                return Blocks.leaves.isOpaqueCube();
            }
        }.canBeReplacedByLeaves(world, 0, 64, 0), "leaves that answer what the game's leaves do");
        assertFalse(Blocks.leaves.isOpaqueCube(), "and the game's are seen through afterwards");
    }

    /** The answer while leaves are made ends with that question: when it throws, when the mod's constructor throws, and for leaves made inside it. */
    @Test
    void theAnswerForLeavesInTheMakingEnds() throws InterruptedException {
        Blocks.leaves.setGraphicsLevel(true);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> new Leaves() {
            @Override
            public boolean isOpaqueCube() {
                throw new IllegalStateException();
            }
        });
        assertFalse(Blocks.leaves.isOpaqueCube(), "after a question that throws");
        class Broken extends Leaves {
            Broken() {
                assertFalse(Blocks.leaves.isOpaqueCube(), "in the mod's own constructor");
                throw new IllegalStateException();
            }
        }
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, Broken::new);
        assertFalse(Blocks.leaves.isOpaqueCube(), "after a constructor that throws");
        var elsewhere = new boolean[] {true};
        var outer = new Leaves() {
            @Override
            public boolean isOpaqueCube() {
                assertFalse(new Leaves().canBeReplacedByLeaves(world(Map.of()), 0, 64, 0), "leaves made inside");
                var other = new Thread(() -> elsewhere[0] = Blocks.leaves.isOpaqueCube());
                other.start();
                try {
                    other.join();
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                return Blocks.leaves.isOpaqueCube();
            }
        };
        assertFalse(elsewhere[0], "another thread meanwhile");
        assertFalse(outer.canBeReplacedByLeaves(world(Map.of()), 0, 64, 0), "leaves with others made inside");
        assertFalse(Blocks.leaves.isOpaqueCube(), "after leaves made inside others");
    }

    /** Numbers in a fixed order. */
    private static Random numbers(int... next) {
        return new Random(0) {
            private int at;

            @Override
            public int nextInt(int bound) {
                int number = at < next.length ? next[at] : 0;
                at++;
                assertTrue(number < bound, "number " + at);
                return number;
            }
        };
    }

    /** 1.7.10's loop: ten places, six numbers for each, and where there is air two more for the height. Each block stands on the one before. */
    @Test
    void aCactusGrowsThreeHigh() {
        var blocks = new java.util.HashMap<BlockPos, BlockState>();
        blocks.put(new BlockPos(0, 63, 0), modern("sand", 0));
        new WorldGenCactus().generate(world(blocks), numbers(0, 0, 0, 0, 0, 0, 2, 2), 0, 64, 0);
        for (int y = 64; y < 67; y++) assertEquals(modern("cactus", 0), blocks.get(new BlockPos(0, y, 0)), "height " + y);
        assertEquals(4, blocks.size());
    }

    /** The crystal stands in the middle of the pillar, on the height of the bedrock in it, turned by the next number. */
    @Test
    void theCrystalOnAnEndPillar() {
        for (var tree : OriginalTrees.of("1.7.10")) {
            if (!tree.kind().equals("spikes")) continue;
            var blocks = tree.world(OldTrees1710Test::modern);
            var crystals = new java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.entity.Entity>();
            var world = new World(OriginalTrees.level(blocks)) {
                @Override
                public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
                    blocks.put(new BlockPos(x, y, z), BlockBridge.toModern(block, meta));
                    return true;
                }

                @Override
                public boolean spawnEntityInWorld(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
                    return crystals.add(entity);
                }
            };
            var at = tree.at();
            new WorldGenSpikes(Blocks.end_stone).generate(world, new Random(tree.seed()), at.getX(), at.getY(), at.getZ());
            Random original = new Random(tree.seed());
            int height = original.nextInt(32) + 6;
            original.nextInt(4);
            assertEquals(1, crystals.size(), tree.toString());
            var crystal = crystals.get(0);
            assertTrue(crystal instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal);
            assertEquals(at.getX() + 0.5, crystal.mcc$x());
            assertEquals(at.getY() + height + 1.0, crystal.mcc$y(), "1.7.10 adds half the crystal's height");
            assertEquals(at.getZ() + 0.5, crystal.mcc$z());
            assertEquals(original.nextFloat() * 360.0F, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationYaw(crystal));
            assertEquals(modern("bedrock", 0), blocks.get(new BlockPos(at.getX(), at.getY() + height, at.getZ())));
        }
    }

    private static class Leaves extends legacyconnector.v1_7_10.net.minecraft.block.BlockLeaves {
        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
            return null;
        }

        @Override
        public String[] func_150125_e() {
            return new String[] {"leaves"};
        }
    }

    /** What a tree grows from: 1.7.10's grass, dirt and farmland, and the dirts the game got since. Its mycelium held none, nor does a mod's block that says no. */
    @Test
    void whatHoldsATree() throws ReflectiveOperationException {
        var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bind.setAccessible(true);
        var dirts = java.util.List.of(net.minecraft.world.level.block.Blocks.MUD, net.minecraft.world.level.block.Blocks.MOSS_BLOCK,
                net.minecraft.world.level.block.Blocks.ROOTED_DIRT, net.minecraft.world.level.block.Blocks.MYCELIUM);
        for (var block : dirts) bind.invoke(block.builtInRegistryHolder(), java.util.List.of(net.minecraft.tags.BlockTags.DIRT));
        try {
            var at = new BlockPos(0, 63, 0);
            for (var block : java.util.List.of(net.minecraft.world.level.block.Blocks.GRASS_BLOCK, net.minecraft.world.level.block.Blocks.DIRT,
                    net.minecraft.world.level.block.Blocks.FARMLAND, net.minecraft.world.level.block.Blocks.MUD, net.minecraft.world.level.block.Blocks.MOSS_BLOCK,
                    net.minecraft.world.level.block.Blocks.ROOTED_DIRT)) {
                var blocks = new java.util.HashMap<BlockPos, BlockState>(Map.of(at, block.defaultBlockState()));
                assertTrue(LegacyFeatures.sustainsTree(world(blocks), 0, 63, 0), block.toString());
                assertTrue(new WorldGenTrees(false).generate(world(blocks), new Random(1), 0, 64, 0), "an oak on " + block);
                blocks = new java.util.HashMap<>(Map.of(at, block.defaultBlockState()));
                assertTrue(new WorldGenBigTree(false).generate(world(blocks), new Random(1), 0, 64, 0), "a big oak on " + block);
            }
            for (var block : java.util.List.of(net.minecraft.world.level.block.Blocks.MYCELIUM, net.minecraft.world.level.block.Blocks.STONE,
                    net.minecraft.world.level.block.Blocks.SAND, net.minecraft.world.level.block.Blocks.AIR)) {
                var blocks = new java.util.HashMap<BlockPos, BlockState>(Map.of(at, block.defaultBlockState()));
                assertFalse(LegacyFeatures.sustainsTree(world(blocks), 0, 63, 0), block.toString());
                assertFalse(new WorldGenBigTree(false).generate(world(blocks), new Random(1), 0, 64, 0), "a big oak on " + block);
            }
        } finally {
            for (var block : dirts) bind.invoke(block.builtInRegistryHolder(), java.util.List.of());
        }
    }
}
