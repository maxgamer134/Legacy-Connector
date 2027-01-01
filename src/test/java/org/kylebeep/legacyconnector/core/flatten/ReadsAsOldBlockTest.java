package org.kylebeep.legacyconnector.core.flatten;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Dynamic;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.datafix.fixes.BlockStateData;
import net.minecraft.util.datafix.fixes.ChunkPalettedStorageFix;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/**
 * What a mod reads where a block of today's game stands. Which old block it came from is the game's own word: its table of old ids ({@link BlockStateData}),
 * the blocks it makes besides when it opens an old world, from the tile entity or the neighbours ({@link ChunkPalettedStorageFix}), and the stem it leans
 * towards its fruit (UpgradeData).
 */
class ReadsAsOldBlockTest {
    private static final BlockPos AT = new BlockPos(5, 64, 5);
    private static final legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos AT1122 = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 64, 5);
    private static final legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos UP1122 = AT1122.up();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** The old ids each state of today came from. */
    private static Map<BlockState, TreeSet<Integer>> origins() throws ReflectiveOperationException {
        var from = new HashMap<BlockState, TreeSet<Integer>>();
        for (int key = 0; key < 4096; key++) came(from, BlockStateData.getTag(key), key >> 4);
        for (var field : ChunkPalettedStorageFix.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) continue;
            field.setAccessible(true);
            Object value = field.get(null);
            int id = switch (field.getName()) {
                case "PUMPKIN" -> 86;
                case "SNOWY_PODZOL" -> 3;
                case "SNOWY_GRASS" -> 2;
                case "SNOWY_MYCELIUM" -> 110;
                case "FLOWER_POT_MAP" -> 140;
                case "SKULL_MAP" -> 144;
                case "NOTE_BLOCK_MAP" -> 25;
                case "BED_BLOCK_MAP" -> 26;
                case "BANNER_BLOCK_MAP", "DOOR_MAP" -> 0; // more than one id: by the block below
                default -> field.getName().startsWith("UPPER_") ? 175 : -1;
            };
            if (id < 0) continue;
            for (Object one : value instanceof Map<?, ?> map ? map.values() : List.of(value)) {
                var state = VanillaFlattening.upgrade((Dynamic<?>) one);
                if (state == null) throw new AssertionError(field.getName() + " " + one);
                came(from, (Dynamic<?>) one, id != 0 ? id : state.getBlock() instanceof net.minecraft.world.level.block.WallBannerBlock ? 177
                        : state.getBlock() instanceof net.minecraft.world.level.block.BannerBlock ? 176 : door(state.getBlock()));
            }
        }
        for (var facing : Direction.Plane.HORIZONTAL) {
            from.computeIfAbsent(Blocks.ATTACHED_PUMPKIN_STEM.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing), k -> new TreeSet<>()).add(104);
            from.computeIfAbsent(Blocks.ATTACHED_MELON_STEM.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing), k -> new TreeSet<>()).add(105);
        }
        return from;
    }

    private static int door(Block door) {
        return door == Blocks.OAK_DOOR ? 64 : door == Blocks.IRON_DOOR ? 71 : door == Blocks.SPRUCE_DOOR ? 193 : door == Blocks.BIRCH_DOOR ? 194
                : door == Blocks.JUNGLE_DOOR ? 195 : door == Blocks.ACACIA_DOOR ? 196 : door == Blocks.DARK_OAK_DOOR ? 197 : -1;
    }

    private static void came(Map<BlockState, TreeSet<Integer>> from, Dynamic<?> old, int id) {
        var state = VanillaFlattening.upgrade(old);
        if (state != null && (id == 0 || !state.isAir())) from.computeIfAbsent(state, k -> new TreeSet<>()).add(id);
    }

    /** The constants of a version's Blocks class, by the block. */
    private static Map<Object, String> constants(Class<?> blocks, Class<?> type) throws ReflectiveOperationException {
        var out = new IdentityHashMap<Object, String>();
        for (var field : blocks.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && type.isAssignableFrom(field.getType()) && field.get(null) != null) out.merge(field.get(null), field.getName(), (a, b) -> a);
        }
        return out;
    }

    private record Read(int id, int meta, String constant, boolean same) {
        @Override
        public String toString() {
            return id + ":" + meta + (constant == null ? "" : " " + constant) + (same ? "" : " (not the block of its id)");
        }
    }

    private static Read in1710(BlockState state, Map<Object, String> constants) {
        var block = BlockBridge.legacyBlock(state);
        int id = legacyconnector.v1_7_10.net.minecraft.block.Block.getIdFromBlock(block);
        return new Read(id, BlockBridge.legacyMeta(state), constants.get(block), legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockById(id) == block);
    }

    private static Read in1122(BlockState state, Map<Object, String> constants) {
        var old = StatesBridge1122.toLegacy(state);
        if (old == null) return new Read(0, 0, state.isAir() ? "AIR" : null, state.isAir()); // the world answers air for it
        var block = old.getBlock();
        int id = legacyconnector.v1_12_2.net.minecraft.block.Block.getIdFromBlock(block);
        return new Read(id, block.getMetaFromState(old), constants.get(block), legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockById(id) == block);
    }

    @Test
    void everyBlockReadsAsTheOldOneItCameFrom() throws Exception {
        var from = origins();
        var constants1710 = constants(legacyconnector.v1_7_10.net.minecraft.init.Blocks.class, legacyconnector.v1_7_10.net.minecraft.block.Block.class);
        var constants1122 = constants(legacyconnector.v1_12_2.net.minecraft.init.Blocks.class, legacyconnector.v1_12_2.net.minecraft.block.Block.class);
        assertTrue(constants1710.size() > 150 && constants1122.size() > 200, constants1710.size() + " " + constants1122.size());
        var wrong = new TreeMap<String, String>();
        var listed = new ArrayList<String>();
        int[] came = new int[2], states = new int[2], newer = new int[2], own = new int[2];
        for (var block : BuiltInRegistries.BLOCK) {
            String name = BuiltInRegistries.BLOCK.getKey(block).toString();
            if (!name.startsWith("minecraft:")) continue;
            var ids = new TreeSet<Integer>();
            for (var state : block.getStateDefinition().getPossibleStates()) ids.addAll(from.getOrDefault(state, new TreeSet<>()));
            for (int version = 0; version < 2; version++) {
                int last = version == 0 ? 175 : 255;
                String label = (version == 0 ? "1.7.10 " : "1.12.2 ") + name;
                // 1.7.10's Block.registerBlocks goes from 164 (dark oak stairs) to 170 (hay): the five between came with 1.8
                if (ids.isEmpty() || ids.first() > last || version == 0 && ids.first() >= 165 && ids.last() <= 169) {
                    newer[version]++;
                    var read = version == 0 ? in1710(block.defaultBlockState(), constants1710) : in1122(block.defaultBlockState(), constants1122);
                    if (read.constant == null) own[version]++;
                    else listed.add(label + "\tnewer\t" + read);
                    continue;
                }
                came[version]++;
                if (ids.headSet(last, true).size() > 1) listed.add(label + "\tcame from " + ids.headSet(last, true));
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var read = version == 0 ? in1710(state, constants1710) : in1122(state, constants1122);
                    states[version]++;
                    var mine = from.getOrDefault(state, ids);
                    if (!read.same || read.constant == null || !(mine.contains(read.id) || mine.first() > last && ids.contains(read.id))) wrong.merge(label, read + " of " + mine, (a, b) -> a);
                }
            }
        }
        for (int version = 0; version < 2; version++) {
            String label = version == 0 ? "1.7.10" : "1.12.2";
            listed.add(label + "\t" + came[version] + " blocks (" + states[version] + " states) came from an old one, " + wrong.keySet().stream().filter(k -> k.startsWith(label)).count()
                    + " read as another; " + newer[version] + " are newer, " + own[version] + " of them read as a block of their own");
        }
        wrong.forEach((k, v) -> listed.add(k + "\tWRONG\t" + v));
        Files.createDirectories(Path.of("build/devtools"));
        Files.write(Path.of("build/devtools/reads-as.tsv"), listed);
        assertTrue(wrong.isEmpty(), () -> wrong.size() + " read as another block\n" + String.join("\n", listed));
    }

    @Test
    void aPumpkinWithoutAFaceIsThePumpkin() {
        var plain = Blocks.PUMPKIN.defaultBlockState();
        assertSame(legacyconnector.v1_7_10.net.minecraft.init.Blocks.pumpkin, BlockBridge.legacyBlock(plain));
        assertEquals(0, BlockBridge.legacyMeta(plain), "the metadata a stem of 1.7.10 gave its fruit");
        assertSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.PUMPKIN.getDefaultState(), StatesBridge1122.toLegacy(plain), "the state a stem of 1.12.2 gave its fruit");
        // written from old code it is the one with a face, as before
        assertSame(Blocks.CARVED_PUMPKIN, BlockBridge.toModern(legacyconnector.v1_7_10.net.minecraft.init.Blocks.pumpkin, 0).getBlock());
        assertSame(Blocks.CARVED_PUMPKIN, StatesBridge1122.toModern(legacyconnector.v1_12_2.net.minecraft.init.Blocks.PUMPKIN.getDefaultState()).getBlock());
    }

    @Test
    void aStemBesideItsFruitIsFullyGrown() {
        for (var facing : Direction.Plane.HORIZONTAL) {
            var stem = Blocks.ATTACHED_PUMPKIN_STEM.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
            assertSame(legacyconnector.v1_7_10.net.minecraft.init.Blocks.pumpkin_stem, BlockBridge.legacyBlock(stem));
            assertEquals(7, BlockBridge.legacyMeta(stem));
            var old = StatesBridge1122.toLegacy(Blocks.ATTACHED_MELON_STEM.withPropertiesOf(stem));
            assertSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.MELON_STEM, old.getBlock());
            assertEquals(7, old.getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockStem.AGE));
        }
    }

    @Test
    void aBannerOfAnyColourIsTheBannerTurnedThatWay() {
        for (int turn = 0; turn < 16; turn++) {
            var old = StatesBridge1122.toLegacy(Blocks.LIME_BANNER.defaultBlockState().setValue(BlockStateProperties.ROTATION_16, turn));
            assertSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.STANDING_BANNER, old.getBlock());
            assertEquals(turn, old.getBlock().getMetaFromState(old));
        }
        for (var facing : Direction.Plane.HORIZONTAL) {
            var old = StatesBridge1122.toLegacy(Blocks.BLACK_WALL_BANNER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
            assertSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.WALL_BANNER, old.getBlock());
            assertEquals(facing.get3DDataValue(), old.getBlock().getMetaFromState(old));
        }
    }

    /** BlockFlowerPot.onBlockActivated: 1.7.10 wrote the plant's damage beside its tile entity, 1.12.2 left the metadata alone. */
    @Test
    void aPotsMetadataIsItsPlantsDamage() {
        Object[][] pots = {{Blocks.POTTED_POPPY, 0}, {Blocks.POTTED_OAK_SAPLING, 0}, {Blocks.POTTED_SPRUCE_SAPLING, 1}, {Blocks.POTTED_ACACIA_SAPLING, 4}, {Blocks.POTTED_FERN, 2},
                {Blocks.POTTED_CACTUS, 0}, {Blocks.POTTED_OXEYE_DAISY, 8}, {Blocks.POTTED_BAMBOO, 0}, {Blocks.FLOWER_POT, 0}};
        for (Object[] pot : pots) {
            var state = ((Block) pot[0]).defaultBlockState();
            assertSame(legacyconnector.v1_7_10.net.minecraft.init.Blocks.flower_pot, BlockBridge.legacyBlock(state));
            assertEquals(pot[1], BlockBridge.legacyMeta(state), state.toString());
            assertSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.FLOWER_POT.getDefaultState(), StatesBridge1122.toLegacy(state), state.toString());
        }
    }

    /** The old game did nothing when the block and state that stand there were written again; a block that only reads as the written one stays. */
    @Test
    void whatIsReadAndWrittenBackStays() throws Exception {
        for (var there : List.of(Blocks.PUMPKIN.defaultBlockState(), Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), Blocks.POTTED_FERN.defaultBlockState(),
                Blocks.ATTACHED_MELON_STEM.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST))) {
            var level = BlocksLevel.withTiles(Map.of(AT, there), false);
            var old = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
            old.setBlock(5, 64, 5, old.getBlock(5, 64, 5), old.getBlockMetadata(5, 64, 5), 2);
            assertEquals(there, level.getBlockState(AT), "1.7.10 setBlock");
            old.setBlockMetadataWithNotify(5, 64, 5, old.getBlockMetadata(5, 64, 5), 2);
            assertEquals(there, level.getBlockState(AT), "1.7.10 setBlockMetadataWithNotify");
            var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
            world.setBlockState(AT1122, world.getBlockState(AT1122), 2);
            assertEquals(there, level.getBlockState(AT), "1.12.2 setBlockState");
        }
        var level = BlocksLevel.withTiles(Map.of(AT, Blocks.ATTACHED_MELON_STEM.defaultBlockState()), false);
        var old = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        old.setBlockMetadataWithNotify(5, 64, 5, 3, 2);
        assertEquals(Blocks.MELON_STEM.defaultBlockState().setValue(net.minecraft.world.level.block.StemBlock.AGE, 3), level.getBlockState(AT), "a harvested stem starts again");
        level.put(AT, Blocks.PUMPKIN.defaultBlockState());
        old.setBlockMetadataWithNotify(5, 64, 5, 3, 2);
        assertEquals(Blocks.PUMPKIN.defaultBlockState(), level.getBlockState(AT), "without a face there is none to turn");
        level.put(AT, Blocks.STONE.defaultBlockState());
        old.setBlock(5, 64, 5, legacyconnector.v1_7_10.net.minecraft.init.Blocks.pumpkin, 3, 2);
        assertEquals(Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), level.getBlockState(AT));
    }

    @Test
    void aPumpkinWithoutAFaceDropsItself() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, Blocks.PUMPKIN.defaultBlockState(), AT.above(), Blocks.CARVED_PUMPKIN.defaultBlockState()), false);
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var block = legacyconnector.v1_12_2.net.minecraft.init.Blocks.PUMPKIN;
        assertEquals("[pumpkin]", items(block.getDrops(world, AT1122, world.getBlockState(AT1122), 0)));
        assertEquals("[carved_pumpkin]", items(block.getDrops(world, UP1122, world.getBlockState(UP1122), 0)));
        assertEquals("[pumpkin]", items(List.of(block.getItem(world, AT1122, world.getBlockState(AT1122)))));
        assertEquals("[carved_pumpkin]", items(List.of(block.getItem(world, UP1122, world.getBlockState(UP1122)))));
    }

    /** A machine reads the block, takes it away and asks for its drops then. */
    @Test
    void whatWasTakenAwayDropsWhatItWas() throws Exception {
        var block = legacyconnector.v1_12_2.net.minecraft.init.Blocks.PUMPKIN;
        for (var was : List.of(Blocks.PUMPKIN, Blocks.CARVED_PUMPKIN)) {
            var level = BlocksLevel.withTiles(Map.of(AT, was.defaultBlockState()), false);
            var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
            var read = world.getBlockState(AT1122);
            world.setBlockToAir(AT1122);
            assertTrue(level.getBlockState(AT).isAir());
            assertEquals("[" + BuiltInRegistries.BLOCK.getKey(was).getPath() + "]", items(block.getDrops(world, AT1122, read, 0)));
            // nothing of it stays for the next one there
            world.setBlockState(AT1122, block.getDefaultState());
            assertEquals("[carved_pumpkin]", items(block.getDrops(world, AT1122, read, 0)));
        }
    }

    /** As in 1.7.10: a vein miner, a magnet or an ore scanner looks for the ore. */
    @Test
    void anOreInDeepslateIsTheOre() throws Exception {
        var ores = Map.of(Blocks.DEEPSLATE_COAL_ORE, legacyconnector.v1_12_2.net.minecraft.init.Blocks.COAL_ORE, Blocks.DEEPSLATE_IRON_ORE,
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.IRON_ORE, Blocks.DEEPSLATE_GOLD_ORE, legacyconnector.v1_12_2.net.minecraft.init.Blocks.GOLD_ORE,
                Blocks.DEEPSLATE_REDSTONE_ORE, legacyconnector.v1_12_2.net.minecraft.init.Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_LAPIS_ORE,
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.LAPIS_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, legacyconnector.v1_12_2.net.minecraft.init.Blocks.DIAMOND_ORE,
                Blocks.DEEPSLATE_EMERALD_ORE, legacyconnector.v1_12_2.net.minecraft.init.Blocks.EMERALD_ORE);
        for (var pair : ores.entrySet()) assertSame(pair.getValue(), StatesBridge1122.toLegacy(pair.getKey().defaultBlockState()).getBlock(), pair.getKey().toString());
        assertSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.LIT_REDSTONE_ORE,
                StatesBridge1122.toLegacy(Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState().setValue(BlockStateProperties.LIT, true)).getBlock());
        var iron = legacyconnector.v1_12_2.net.minecraft.init.Blocks.IRON_ORE;
        var level = BlocksLevel.withTiles(Map.of(AT, Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), AT.above(), Blocks.IRON_ORE.defaultBlockState()), false);
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var read = world.getBlockState(AT1122);
        assertEquals("[deepslate_iron_ore]", items(List.of(iron.getItem(world, AT1122, read))));
        assertEquals("[iron_ore]", items(List.of(iron.getItem(world, UP1122, read))));
        var redstone = legacyconnector.v1_12_2.net.minecraft.init.Blocks.REDSTONE_ORE;
        var deep = new legacyconnector.v1_12_2.net.minecraft.world.World(BlocksLevel.withTiles(Map.of(AT, Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState()), false)) {};
        assertEquals("[deepslate_redstone_ore]", items(List.of(redstone.getItem(deep, AT1122, deep.getBlockState(AT1122)))));
        assertEquals("[deepslate_iron_ore]", items(iron.getDrops(world, AT1122, read, 0)));
        world.setBlockToAir(AT1122);
        assertEquals("[deepslate_iron_ore]", items(iron.getDrops(world, AT1122, read, 0)), "taken away before");
    }

    private static String items(List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> stacks) {
        var out = new ArrayList<String>();
        for (var stack : stacks) out.add(BuiltInRegistries.ITEM.getKey(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack).getItem()).getPath());
        return out.toString();
    }
}
