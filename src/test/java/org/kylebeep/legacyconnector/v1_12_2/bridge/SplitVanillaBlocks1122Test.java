package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.flatten.VanillaFlattening;

/** Every block of 1.12.2 that is several blocks today: which of them run a mod's block of the same states registered under the old name. */
class SplitVanillaBlocks1122Test {
    /** What tells these apart was in their tile entity: a mod's of these names is a block of its own, and the world's stay the game's. */
    private static final Set<String> OWN = Set.of("skull", "flower_pot");

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    private static String id(net.minecraft.world.level.block.Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getPath();
    }

    @Test
    void everySplitBlock() {
        var refused = new TreeMap<String, String>();
        var wrong = new ArrayList<String>();
        int split = 0;
        for (int old = 1; old < 256; old++) {
            String name = VanillaFlattening.legacyName(old);
            if (name == null) continue;
            Block vanilla = Registries1122.BLOCKS.getValue(new ResourceLocation(name));
            if (vanilla == null || !(vanilla.mcc$modern instanceof net.minecraft.world.level.block.Block modern)) {
                System.out.println("SPLIT\t" + name + "\tno block\t");
                continue;
            }
            var all = new LinkedHashSet<net.minecraft.world.level.block.Block>();
            for (int meta = 0; meta < 16; meta++) {
                BlockState state = VanillaFlattening.state(old, meta);
                if (state != null && !state.isAir()) all.add(state.getBlock());
            }
            if (all.size() < 2) continue;
            split++;
            String path = name.substring(name.indexOf(':') + 1);
            var moderns = new LinkedHashSet<net.minecraft.world.level.block.Block>();
            String why = VanillaSwap1122.misfit(vanilla, modern, moderns);
            System.out.println("SPLIT\t" + path + "\t" + (why == null ? "runs" : why) + "\t"
                    + all.stream().map(SplitVanillaBlocks1122Test::id).collect(Collectors.joining(" ")));
            if (why != null) {
                refused.put(path, why);
                continue;
            }
            if (!moderns.equals(all)) wrong.add(path + " runs in " + moderns.stream().map(SplitVanillaBlocks1122Test::id).toList());
            int size = BuiltInRegistries.BLOCK.size();
            assertTrue(VanillaSwap1122.adoptBlock(vanilla, vanilla));
            try {
                assertEquals(size, BuiltInRegistries.BLOCK.size());
                for (var block : moderns) {
                    int runs = 0;
                    for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                        if (VanillaSwap1122.swapOf(block, state) == null) continue;
                        runs++;
                        var back = StatesBridge1122.toModern(StatesBridge1122.toLegacy(state));
                        // a tall plant's upper half says no kind: the plant below it does (anUpperHalfStaysWhatItIs)
                        if (back.getBlock() != block && !upperHalf(state)) wrong.add(path + ": " + state + " comes back as " + back);
                    }
                    if (runs == 0) wrong.add(path + " runs in no state of " + id(block));
                }
            } finally {
                for (var block : moderns) VanillaSwap1122.forget(block);
            }
        }
        System.out.println("SPLIT\t" + split + " blocks");
        assertEquals(new TreeSet<>(OWN), new TreeSet<>(refused.keySet()), refused.toString());
        assertEquals(List.of(), wrong);
    }

    private static boolean upperHalf(BlockState state) {
        return state.getBlock() instanceof net.minecraft.world.level.block.DoublePlantBlock
                && state.getValue(net.minecraft.world.level.block.DoublePlantBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
    }

    /** 1.12.2's BlockDoublePlant kept in the upper half only that it is one; what a mod reads there and writes back takes its kind from the block below. */
    @Test
    void anUpperHalfStaysWhatItIs() throws Exception {
        Block vanilla = Registries1122.BLOCKS.getValue(new ResourceLocation("minecraft", "double_plant"));
        var half = net.minecraft.world.level.block.DoublePlantBlock.HALF;
        var upper = net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
        var moderns = new LinkedHashSet<net.minecraft.world.level.block.Block>();
        assertNull(VanillaSwap1122.misfit(vanilla, (net.minecraft.world.level.block.Block) vanilla.mcc$modern, moderns));
        assertEquals(6, moderns.size());
        assertTrue(VanillaSwap1122.adoptBlock(vanilla, vanilla));
        try {
            for (var plant : moderns) {
                var at = new net.minecraft.core.BlockPos(5, 70, 5);
                var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(at, plant.defaultBlockState(), at.above(), plant.defaultBlockState().setValue(half, upper)))
                        .withWorldData().withServer().writable();
                var world = WorldBridge1122.wrap((net.minecraft.world.level.Level) level);
                var above = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 71, 5);
                var read = world.getBlockState(above);
                assertEquals(vanilla, read.getBlock());
                world.setBlockState(above, world.getBlockState(above.down()), 2); // another state, so that the next write is one
                world.setBlockState(above, read, 2);
                assertEquals(plant.defaultBlockState().setValue(half, upper), level.getBlockState(at.above()));
            }
        } finally {
            for (var block : moderns) VanillaSwap1122.forget(block);
        }
    }

    /** A block whose lit and unlit form were two: a mod's unlit redstone torch does not run in the lit one. */
    @Test
    void onlyTheStatesOfTheNameRunIt() {
        Block vanilla = Registries1122.BLOCKS.getValue(new ResourceLocation("minecraft", "unlit_redstone_torch"));
        var floor = net.minecraft.world.level.block.Blocks.REDSTONE_TORCH;
        var wall = net.minecraft.world.level.block.Blocks.REDSTONE_WALL_TORCH;
        var lit = net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
        assertTrue(VanillaSwap1122.adoptBlock(vanilla, vanilla));
        try {
            for (var block : List.of(floor, wall)) {
                assertNotNull(VanillaSwap1122.swapOf(block, block.defaultBlockState().setValue(lit, false)));
                assertNull(VanillaSwap1122.swapOf(block, block.defaultBlockState().setValue(lit, true)));
            }
        } finally {
            VanillaSwap1122.forget(floor);
            VanillaSwap1122.forget(wall);
        }
        assertFalse(VanillaSwap1122.runsIn(floor, vanilla));
    }
}
