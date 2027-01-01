package org.kylebeep.legacyconnector.v1_17_1.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.SimpleWeightedRandomList;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.17.1's growing plant: body blocks until the height is reached or the next block is not free, and the tip there. */
class GrowingPlantFeature1171Test {
    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static GrowingPlantConfiguration1171 config(int height) {
        return new GrowingPlantConfiguration1171(SimpleWeightedRandomList.<IntProvider>single(ConstantInt.of(height)), Direction.DOWN,
                BlockStateProvider.simple(Blocks.CAVE_VINES_PLANT), BlockStateProvider.simple(Blocks.CAVE_VINES), false);
    }

    /** Grows down from y 70 above stone whose top is {@code floor}, with {@code first} at y 70; answers the blocks set, lowest first. */
    private static Map<Integer, Block> grow(int height, int floor, BlockState first) {
        Map<Integer, Block> set = new TreeMap<>();
        WorldGenLevel level = (WorldGenLevel) Proxy.newProxyInstance(GrowingPlantFeature1171Test.class.getClassLoader(), new Class<?>[] {WorldGenLevel.class}, (p, m, a) -> {
            int y = ((BlockPos) a[0]).getY();
            if (m.getName().equals("getBlockState")) return y <= floor ? Blocks.STONE.defaultBlockState() : y == 70 ? first : Blocks.AIR.defaultBlockState();
            if (m.getName().equals("setBlock")) {
                assertEquals(2, a[2]);
                set.put(y, ((BlockState) a[1]).getBlock());
                return true;
            }
            throw new UnsupportedOperationException(m.getName());
        });
        assertTrue(GrowingPlantFeature1171.INSTANCE.place(
                new FeaturePlaceContext<>(Optional.empty(), level, null, RandomSource.create(1L), new BlockPos(0, 70, 0), config(height))));
        return set;
    }

    @Test
    void growsToItsHeightOrToTheGround() {
        BlockState air = Blocks.AIR.defaultBlockState();
        assertEquals(Map.of(70, Blocks.CAVE_VINES_PLANT, 69, Blocks.CAVE_VINES_PLANT, 68, Blocks.CAVE_VINES), grow(3, 60, air));
        assertEquals(Map.of(70, Blocks.CAVE_VINES_PLANT, 69, Blocks.CAVE_VINES), grow(9, 68, air));
        assertEquals(Map.of(70, Blocks.CAVE_VINES), grow(1, 60, air));
        assertEquals(Map.of(), grow(0, 60, air));
        // a taken first block stays and the plant goes on below it, as 1.17.1 had it
        assertEquals(Map.of(69, Blocks.CAVE_VINES_PLANT, 68, Blocks.CAVE_VINES), grow(3, 60, Blocks.STONE.defaultBlockState()));
    }

    @Test
    void isWrittenAndReadAsData() {
        JsonElement json = GrowingPlantConfiguration1171.CODEC.encodeStart(JsonOps.INSTANCE, config(4)).getOrThrow();
        GrowingPlantConfiguration1171 read = GrowingPlantConfiguration1171.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(Direction.DOWN, read.direction);
        assertEquals(4, read.heightDistribution.unwrap().get(0).data().getMaxValue());
        assertEquals(json, GrowingPlantConfiguration1171.CODEC.encodeStart(JsonOps.INSTANCE, read).getOrThrow());
    }
}
