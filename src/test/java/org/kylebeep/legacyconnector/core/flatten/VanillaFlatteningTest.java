package org.kylebeep.legacyconnector.core.flatten;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class VanillaFlatteningTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Metadata 4 of a leaf is "never decays"; it is read back wherever the leaf stands, near wood (a distance) or in water. */
    @Test
    void leavesThatNeverDecayKeepThatMark() {
        var persistent = BlockStateProperties.PERSISTENT;
        for (int id : new int[] {18, 161}) {
            for (int meta = 0; meta < (id == 18 ? 4 : 2); meta++) {
                for (int mark = 0; mark < 16; mark += 4) {
                    var state = VanillaFlattening.state(id, meta | mark);
                    assertEquals((mark & 4) != 0, state.getValue(persistent), id + ":" + (meta | mark));
                    for (int distance = 1; distance <= 7; distance++) {
                        var stands = state.setValue(BlockStateProperties.DISTANCE, distance).setValue(BlockStateProperties.WATERLOGGED, distance == 3);
                        assertEquals(id << 4 | meta | mark & 4, VanillaFlattening.legacyKey(stands));
                        assertEquals(id << 4 | meta | mark & 4, VanillaFlattening.nearestLegacyKey(stands));
                    }
                }
            }
        }
        assertEquals(1, OldLeaves.written(VanillaFlattening.state(18, 0)).getValue(BlockStateProperties.DISTANCE));
        assertEquals(VanillaFlattening.state(18, 4), OldLeaves.written(VanillaFlattening.state(18, 4)));
    }

    /** 1.7.10 and 1.12.2 kept only the walls of a vine (BlockVine.getMetaFromState); one that touches the block above too reads the same. */
    @Test
    void aVineReadsAsItsWallsUnderAnyBlock() {
        for (int walls = 0; walls < 16; walls++) {
            for (boolean above : new boolean[] {false, true}) {
                var vine = VanillaFlattening.state(106, walls).setValue(BlockStateProperties.UP, above);
                assertEquals(106 << 4 | walls, VanillaFlattening.legacyKey(vine), vine.toString());
                assertEquals(106 << 4 | walls, VanillaFlattening.nearestLegacyKey(vine), vine.toString());
            }
        }
    }

    /**
     * 1.7.10 and 1.12.2 (BlockDoublePlant.getMetaFromState): the lower half says the plant (0-5), every upper half only that it is one (8). The
     * upgrade table turns 8 into a peony, so only a peony's upper half has an entry of its own.
     */
    @Test
    void theUpperHalfOfEveryTallPlantReadsAsAnUpperHalf() {
        var plants = List.of(Blocks.SUNFLOWER, Blocks.LILAC, Blocks.TALL_GRASS, Blocks.LARGE_FERN, Blocks.ROSE_BUSH, Blocks.PEONY);
        var half = BlockStateProperties.DOUBLE_BLOCK_HALF;
        for (int kind = 0; kind < plants.size(); kind++) {
            var lower = plants.get(kind).defaultBlockState().setValue(half, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER);
            var upper = lower.setValue(half, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
            for (var read : List.<java.util.function.ToIntFunction<net.minecraft.world.level.block.state.BlockState>>of(
                    VanillaFlattening::legacyKey, VanillaFlattening::nearestLegacyKey)) {
                assertEquals(175 << 4 | kind, read.applyAsInt(lower), lower.toString());
                assertEquals(175 << 4 | 8, read.applyAsInt(upper), upper.toString());
            }
        }
        // plants of later versions had no old block
        var pitcher = Blocks.PITCHER_PLANT.defaultBlockState().setValue(half, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
        assertEquals(-1, VanillaFlattening.legacyKey(pitcher));
        assertEquals(-1, VanillaFlattening.nearestLegacyKey(pitcher));
    }

    /** Read from getIcon, damageDropped and getStateFromMeta of the blocks in 1.7.10 and 1.12.2: how a block lies, grows or hangs does not change what it is made of. */
    @Test
    void blockItemsKeepTheirKindWithTheRestOfTheMetadata() {
        kinds("log", 4, Blocks.OAK_LOG, Blocks.SPRUCE_LOG, Blocks.BIRCH_LOG, Blocks.JUNGLE_LOG);
        kinds("log2", 4, Blocks.ACACIA_LOG, Blocks.DARK_OAK_LOG);
        kinds("sapling", 8, Blocks.OAK_SAPLING, Blocks.SPRUCE_SAPLING, Blocks.BIRCH_SAPLING, Blocks.JUNGLE_SAPLING, Blocks.ACACIA_SAPLING, Blocks.DARK_OAK_SAPLING);
        kinds("stone_slab", 8, Blocks.SMOOTH_STONE_SLAB, Blocks.SANDSTONE_SLAB, Blocks.PETRIFIED_OAK_SLAB, Blocks.COBBLESTONE_SLAB, Blocks.BRICK_SLAB, Blocks.STONE_BRICK_SLAB,
                Blocks.NETHER_BRICK_SLAB, Blocks.QUARTZ_SLAB);
        kinds("wooden_slab", 8, Blocks.OAK_SLAB, Blocks.SPRUCE_SLAB, Blocks.BIRCH_SLAB, Blocks.JUNGLE_SLAB, Blocks.ACACIA_SLAB, Blocks.DARK_OAK_SLAB);
        kinds("quartz_block", 16, Blocks.QUARTZ_BLOCK, Blocks.CHISELED_QUARTZ_BLOCK, Blocks.QUARTZ_PILLAR);
        for (int lying : new int[] {3, 4}) assertEquals(Blocks.QUARTZ_PILLAR.asItem(), VanillaFlattening.item("quartz_block", lying));
        for (int none : new int[] {5, 32767}) assertEquals(Blocks.QUARTZ_BLOCK.asItem(), VanillaFlattening.item("quartz_block", none));
    }

    /** Every kind with every step of the metadata above it; the item reads back as the kind alone, and the wildcard is no metadata. */
    private static void kinds(String name, int step, net.minecraft.world.level.block.Block... blocks) {
        for (int kind = 0; kind < blocks.length; kind++) {
            for (int rest = 0; rest < 16; rest += step) assertEquals(blocks[kind].asItem(), VanillaFlattening.item(name, kind | rest), name + ":" + (kind | rest));
            assertEquals(List.of(name, kind), List.of(VanillaFlattening.reverseItems(List.of(name)).get(blocks[kind].asItem())));
        }
        assertEquals(blocks[0].asItem(), VanillaFlattening.item(name, 32767));
    }

    /** A stack made with a leaf's metadata is the wood of that leaf, whatever its marks; the wildcard is no metadata. */
    @Test
    void leafItemsKeepTheirWoodWithTheMarks() {
        var kinds = java.util.Map.of("minecraft:leaves", List.of(Blocks.OAK_LEAVES, Blocks.SPRUCE_LEAVES, Blocks.BIRCH_LEAVES, Blocks.JUNGLE_LEAVES),
                "minecraft:leaves2", List.of(Blocks.ACACIA_LEAVES, Blocks.DARK_OAK_LEAVES));
        kinds.forEach((name, blocks) -> {
            for (int meta = 0; meta < blocks.size(); meta++) {
                for (int mark = 0; mark < 16; mark += 4) assertEquals(blocks.get(meta).asItem(), VanillaFlattening.item(name, meta | mark), name + ":" + (meta | mark));
                assertEquals(List.of(name, meta), List.of(VanillaFlattening.reverseItems(List.of(name)).get(blocks.get(meta).asItem())));
            }
            assertEquals(blocks.get(0).asItem(), VanillaFlattening.item(name, 32767));
        });
    }

    /** Metadata as 1.7.10 and 1.12.2 wrote it: 1 east, 2 west, 3 south, 4 north for what hangs on a wall. */
    @Test
    void wallTorchesLeversAndButtonsFaceAwayFromTheWallOfTheirMetadata() {
        var facing = BlockStateProperties.HORIZONTAL_FACING;
        var face = BlockStateProperties.ATTACH_FACE;
        net.minecraft.core.Direction[] sides = {net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.NORTH};
        for (int meta = 1; meta <= 4; meta++) {
            for (int id : new int[] {50, 75, 76, 69, 77, 143}) {
                var state = VanillaFlattening.state(id, meta);
                assertEquals(sides[meta - 1], state.getValue(facing), id + ":" + meta);
                if (state.hasProperty(face)) assertEquals(net.minecraft.world.level.block.state.properties.AttachFace.WALL, state.getValue(face));
                assertEquals(id << 4 | meta, VanillaFlattening.legacyKey(state));
            }
        }
        for (int meta : new int[] {5, 6}) assertEquals(net.minecraft.world.level.block.state.properties.AttachFace.FLOOR, VanillaFlattening.state(69, meta).getValue(face));
        for (int meta : new int[] {0, 7}) assertEquals(net.minecraft.world.level.block.state.properties.AttachFace.CEILING, VanillaFlattening.state(69, meta).getValue(face));
        for (int id : new int[] {54, 61, 65, 68}) assertEquals(id << 4 | 2, VanillaFlattening.legacyKey(VanillaFlattening.state(id, 2)));
    }

    /** What today's loot tables drop, under the name and damage a legacy drop handler compares with: items split or renamed since (#721). */
    @Test
    void todaysDropsHaveTheirOldNameAndDamage() {
        var old = VanillaFlattening.reverseItems(List.of("minecraft:dye", "minecraft:fish", "minecraft:cooked_fished", "minecraft:sapling", "minecraft:melon", "minecraft:flint",
                "minecraft:gravel", "minecraft:redstone", "minecraft:glowstone_dust", "minecraft:nether_wart", "minecraft:wheat_seeds", "minecraft:stick", "minecraft:apple",
                "minecraft:quartz", "minecraft:clay_ball", "minecraft:reeds", "minecraft:web", "minecraft:cobblestone", "minecraft:coal"));
        var items = new Object[][] {{"lapis_lazuli", "dye", 4}, {"cocoa_beans", "dye", 3}, {"bone_meal", "dye", 15}, {"ink_sac", "dye", 0}, {"red_dye", "dye", 1},
                {"cod", "fish", 0}, {"salmon", "fish", 1}, {"cooked_cod", "cooked_fished", 0}, {"cooked_salmon", "cooked_fished", 1}, {"oak_sapling", "sapling", 0},
                {"dark_oak_sapling", "sapling", 5}, {"melon_slice", "melon", 0}, {"flint", "flint", 0}, {"gravel", "gravel", 0}, {"redstone", "redstone", 0},
                {"glowstone_dust", "glowstone_dust", 0}, {"nether_wart", "nether_wart", 0}, {"wheat_seeds", "wheat_seeds", 0}, {"stick", "stick", 0}, {"apple", "apple", 0},
                {"quartz", "quartz", 0}, {"clay_ball", "clay_ball", 0}, {"sugar_cane", "reeds", 0}, {"cobweb", "web", 0}, {"cobblestone", "cobblestone", 0}, {"coal", "coal", 0}};
        for (Object[] row : items) {
            Object[] found = old.get(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace((String) row[0])));
            org.junit.jupiter.api.Assertions.assertNotNull(found, (String) row[0]);
            assertEquals("minecraft:" + row[1] + ":" + row[2], found[0] + ":" + found[1], (String) row[0]);
        }
    }

    @Test
    void aTorchWithoutADirectionStands() {
        assertEquals(Blocks.TORCH.defaultBlockState(), VanillaFlattening.state(50, 0));
        assertEquals(Blocks.TORCH.defaultBlockState(), VanillaFlattening.state(50, 5));
        assertEquals(Blocks.REDSTONE_TORCH.defaultBlockState(), VanillaFlattening.state(76, 0));
        assertEquals(false, VanillaFlattening.state(75, 0).getValue(BlockStateProperties.LIT));
        assertEquals(50 << 4 | 5, VanillaFlattening.legacyKey(Blocks.TORCH.defaultBlockState()));
    }

    @Test
    void aTorchWithoutADirectionTakesTheFirstWallOf1710() {
        var pos = net.minecraft.core.BlockPos.ZERO;
        var torch = Blocks.TORCH.defaultBlockState();
        var unlit = VanillaFlattening.state(75, 0);
        assertEquals(VanillaFlattening.state(50, 1), org.kylebeep.legacyconnector.core.LegacyTorchSupport.attach(torch, pos, (at, side) -> true));
        assertEquals(VanillaFlattening.state(50, 2), org.kylebeep.legacyconnector.core.LegacyTorchSupport.attach(torch, pos, (at, side) -> !at.equals(pos.west())));
        assertEquals(VanillaFlattening.state(50, 3), org.kylebeep.legacyconnector.core.LegacyTorchSupport.attach(torch, pos, (at, side) -> at.getZ() != 0));
        assertEquals(VanillaFlattening.state(75, 4), org.kylebeep.legacyconnector.core.LegacyTorchSupport.attach(unlit, pos, (at, side) -> at.equals(pos.south())));
        assertEquals(torch, org.kylebeep.legacyconnector.core.LegacyTorchSupport.attach(torch, pos, (at, side) -> false));
        assertEquals(VanillaFlattening.state(50, 3), org.kylebeep.legacyconnector.core.LegacyTorchSupport.attach(VanillaFlattening.state(50, 3), pos, (at, side) -> true));
    }

    @Test
    void nearestStatePreservesLegacyMetadataForPropertiesAddedAfterFlattening() {
        var dry = Blocks.OAK_STAIRS.defaultBlockState();
        var waterlogged = dry.setValue(BlockStateProperties.WATERLOGGED, true);
        int expected = VanillaFlattening.legacyKey(dry);

        assertTrue(expected >= 0);
        assertEquals(expected, VanillaFlattening.nearestLegacyKey(waterlogged));
    }

    /** 1.12.2's getMetaFromState: the lower half holds the side and whether it is open, the upper one the hinge and the power. All 64 states of each door. */
    @Test
    void aDoorsHalfKeepsWhatThatHalfHeld() {
        var doors = java.util.Map.of(64, Blocks.OAK_DOOR, 71, Blocks.IRON_DOOR, 193, Blocks.SPRUCE_DOOR, 194, Blocks.BIRCH_DOOR, 195, Blocks.JUNGLE_DOOR,
                196, Blocks.ACACIA_DOOR, 197, Blocks.DARK_OAK_DOOR);
        doors.forEach((id, door) -> {
            for (var state : door.getStateDefinition().getPossibleStates()) {
                boolean upper = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
                int side = switch (state.getValue(BlockStateProperties.HORIZONTAL_FACING)) {
                    case EAST -> 0;
                    case SOUTH -> 1;
                    case WEST -> 2;
                    default -> 3;
                };
                boolean right = state.getValue(BlockStateProperties.DOOR_HINGE) == net.minecraft.world.level.block.state.properties.DoorHingeSide.RIGHT;
                int meta = upper ? 8 | (right ? 1 : 0) | (state.getValue(BlockStateProperties.POWERED) ? 2 : 0) : side | (state.getValue(BlockStateProperties.OPEN) ? 4 : 0);
                assertEquals(id << 4 | meta, VanillaFlattening.nearestLegacyKey(state), state.toString());
                assertEquals(id << 4 | meta, VanillaFlattening.legacyKey(state), state.toString());
            }
        });
    }

    @Test
    void nearestStateReturnsNoMatchForBlocksAddedAfterFlattening() {
        assertEquals(-1, VanillaFlattening.nearestLegacyKey(Blocks.COPPER_BLOCK.defaultBlockState()));
    }

    @Test
    void damageOfAnItemWithoutFlatteningEntriesIsIrrelevant() {
        var first = VanillaFlattening.item("minecraft:iron_pickaxe", 0);
        for (int d = 0; d < 40000; d++) assertEquals(first, VanillaFlattening.item("minecraft:iron_pickaxe", d));
        assertEquals(net.minecraft.world.item.Items.IRON_PICKAXE, VanillaFlattening.item("minecraft:iron_pickaxe", 1561));
        assertEquals(net.minecraft.world.item.Items.IRON_PICKAXE, VanillaFlattening.item("minecraft:iron_pickaxe", 32766));
    }

    @Test
    void flattenedItemsKeepTheirListedDamages() {
        assertEquals(net.minecraft.world.item.Items.RED_WOOL, VanillaFlattening.item("minecraft:wool", 14));
        assertEquals(net.minecraft.world.item.Items.WHITE_WOOL, VanillaFlattening.item("minecraft:wool", 0));
        assertEquals(net.minecraft.world.item.Items.WHITE_WOOL, VanillaFlattening.item("minecraft:wool", 3000));
        assertEquals(net.minecraft.world.item.Items.OAK_LOG, VanillaFlattening.item("minecraft:log", 4)); // unlisted damage: like damage 0
        assertEquals(net.minecraft.world.item.Items.SPRUCE_LOG, VanillaFlattening.item("minecraft:log", 1));
        assertEquals(net.minecraft.world.item.Items.POTION, VanillaFlattening.item("minecraft:potion", 16384 | 5)); // a bare stack has no tag: ItemPotionFix leaves the id
        assertEquals(net.minecraft.world.item.Items.POTION, VanillaFlattening.item("minecraft:potion", 8193));
    }

    /** The double slab lost its item in 1.13: a recipe that made one gave nothing. */
    @Test
    void aDoubleSlabIsTheFullBlock() {
        assertEquals(net.minecraft.world.item.Items.SMOOTH_STONE, VanillaFlattening.item("minecraft:double_stone_slab", 8));
        assertEquals(net.minecraft.world.item.Items.SMOOTH_SANDSTONE, VanillaFlattening.item("double_stone_slab", 9));
        assertEquals(net.minecraft.world.item.Items.SMOOTH_QUARTZ, VanillaFlattening.item("minecraft:double_stone_slab", 15));
        assertEquals(net.minecraft.world.item.Items.SMOOTH_STONE, VanillaFlattening.item("minecraft:double_stone_slab", 0));
        assertEquals(net.minecraft.world.item.Items.SMOOTH_STONE, VanillaFlattening.item("minecraft:double_stone_slab", 32767));
        assertEquals(net.minecraft.world.item.Items.BIRCH_PLANKS, VanillaFlattening.item("minecraft:double_wooden_slab", 2));
        assertEquals(net.minecraft.world.item.Items.SMOOTH_STONE_SLAB, VanillaFlattening.item("minecraft:stone_slab", 0));
    }

    /** Bricks are no double slab to legacy code, whichever name is asked first; smooth stone had no other name. */
    @Test
    void onlyTheSmoothDoubleSlabsAreReadBackAsOnes() {
        var old = VanillaFlattening.reverseItems(List.of("minecraft:double_stone_slab", "minecraft:double_wooden_slab", "minecraft:brick_block", "minecraft:planks"));
        assertEquals("minecraft:brick_block", old.get(net.minecraft.world.item.Items.BRICKS)[0]);
        assertEquals("minecraft:planks", old.get(net.minecraft.world.item.Items.OAK_PLANKS)[0]);
        assertEquals("minecraft:double_stone_slab", old.get(net.minecraft.world.item.Items.SMOOTH_STONE)[0]);
        assertEquals(8, old.get(net.minecraft.world.item.Items.SMOOTH_STONE)[1]);
        assertEquals(9, old.get(net.minecraft.world.item.Items.SMOOTH_SANDSTONE)[1]);
    }

    /** The canonical damage must not change the answer of the game's own table for any id or damage: the bound is real. */
    @Test
    void canonicalDamageAgreesWithTheFlatteningTable() throws Exception {
        var map = net.minecraft.util.datafix.fixes.ItemStackTheFlatteningFix.class.getDeclaredField("MAP");
        map.setAccessible(true);
        @SuppressWarnings("unchecked")
        var table = (java.util.Map<String, String>) map.get(null);
        int largest = 0;
        for (String key : table.keySet()) largest = Math.max(largest, Integer.parseInt(key.substring(key.indexOf('.') + 1)));
        assertTrue(largest < VanillaFlattening.FLATTENING_DAMAGES, "largest listed damage " + largest);
        for (String key : table.keySet()) {
            String id = key.substring(0, key.indexOf('.'));
            for (int d = 0; d < 40000; d += d < 200 ? 1 : 97) {
                assertEquals(net.minecraft.util.datafix.fixes.ItemStackTheFlatteningFix.updateItem(id, d),
                        net.minecraft.util.datafix.fixes.ItemStackTheFlatteningFix.updateItem(id, VanillaFlattening.canonicalDamage(id, d)), id + ":" + d);
            }
        }
    }

    /** The table that stands in for the data fixers gives their answer for every item and block name of the flattening and every later rename. */
    @Test
    void namesOfStacksAreWhatTheDataFixersMakeOfThem() throws Exception {
        var names = new java.util.TreeSet<>(VanillaFlattening.LATER_NAMES.keySet());
        var ids = net.minecraft.util.datafix.fixes.ItemIdFix.class.getDeclaredField("ITEM_NAMES");
        ids.setAccessible(true);
        for (Object name : ((java.util.Map<?, ?>) ids.get(null)).values()) names.add((String) name);
        var fixers = net.minecraft.util.datafix.DataFixers.getDataFixer();
        int now = SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        for (String name : names) {
            for (int damage : new int[] {0, 1, 3, 8}) {
                var stack = new net.minecraft.nbt.CompoundTag();
                stack.putString("id", name);
                stack.putByte("Count", (byte) 1);
                stack.putShort("Damage", (short) damage);
                String fixed = fixers.update(net.minecraft.util.datafix.fixes.References.ITEM_STACK,
                        new com.mojang.serialization.Dynamic<>(net.minecraft.nbt.NbtOps.INSTANCE, stack), 1343, now).get("id").asString("");
                assertEquals(fixed, VanillaFlattening.upgradedItem(name, damage), name + ":" + damage);
            }
        }
    }

    /** Without the fixers a block has at least its own block; only a cauldron with water is an empty one. */
    @Test
    void blocksWithoutTheDataFixersAreTheSameBlocks() {
        for (int key = 0; key < 4096; key++) {
            var tag = net.minecraft.util.datafix.fixes.BlockStateData.getTag(key);
            var fixed = VanillaFlattening.upgrade(tag);
            if (fixed == null || fixed.is(Blocks.WATER_CAULDRON)) continue;
            assertEquals(fixed.getBlock(), VanillaFlattening.withoutFixers(tag).getBlock(), (key >> 4) + ":" + (key & 15));
        }
    }

    /** One block each up to 1.12 (ids 26, 140, 144, 32), whatever the tile entity made of it. */
    @Test
    void everyBedPotAndHeadReadsAsTheOldBlock() {
        for (var color : net.minecraft.world.item.DyeColor.values()) {
            var bed = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(color.getName() + "_bed"));
            for (int meta : new int[] {0, 1, 2, 3, 8, 9, 10, 11}) {
                var state = bed.withPropertiesOf(VanillaFlattening.state(26, meta));
                assertEquals(26 << 4 | meta, VanillaFlattening.legacyKey(state), state.toString());
                assertEquals(26 << 4 | meta, VanillaFlattening.nearestLegacyKey(state), state.toString());
            }
        }
        for (var pot : List.of(Blocks.FLOWER_POT, Blocks.POTTED_FERN, Blocks.POTTED_CACTUS, Blocks.POTTED_BLUE_ORCHID)) {
            assertEquals(140, VanillaFlattening.legacyKey(pot.defaultBlockState()) >> 4, pot.toString());
            assertEquals(140, VanillaFlattening.nearestLegacyKey(pot.defaultBlockState()) >> 4, pot.toString());
        }
        assertEquals(144 << 4 | 1, VanillaFlattening.nearestLegacyKey(Blocks.CREEPER_HEAD.defaultBlockState()));
        assertEquals(32 << 4, VanillaFlattening.legacyKey(Blocks.DEAD_BUSH.defaultBlockState()));
        assertEquals(32 << 4, VanillaFlattening.nearestLegacyKey(Blocks.DEAD_BUSH.defaultBlockState()));
        assertEquals(Blocks.DEAD_BUSH.defaultBlockState(), VanillaFlattening.state(32, 0));
    }
}
