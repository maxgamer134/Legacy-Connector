package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.DimensionType;
import net.neoforged.neoforge.common.Tags;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.core.worldgen.OreSpread;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;

/** What a 1.12.2 generator writes into a chunk its step does not hold: every run of it, at the mod's heights and lower down, comes past the same place. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class OresPastTheRegion1122Test {
    private static final int MIN = -64;
    private static final Map<Block, List<TagKey<Block>>> BEFORE = new HashMap<>();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        for (Block b : new Block[] {Blocks.STONE, Blocks.COAL_ORE, Blocks.DIRT}) {
            // the state ids are filled when the registries are baked, which a unit test never does
            var state = b.defaultBlockState();
            if (Block.BLOCK_STATE_REGISTRY.getId(state) < 0) Block.BLOCK_STATE_REGISTRY.add(state);
        }
        bind(Blocks.STONE, List.of(BlockTags.BASE_STONE_OVERWORLD));
        bind(Blocks.COAL_ORE, List.of(Tags.Blocks.ORES));
    }

    @AfterAll
    static void unbind() {
        BEFORE.forEach(OresPastTheRegion1122Test::bindNow);
    }

    @AfterEach
    void leave() {
        World.mcc$leaveShifted();
        World.mcc$setRefuseOres(false);
        OreSpread.reset();
    }

    private static void bind(Block block, List<TagKey<Block>> tags) {
        BEFORE.putIfAbsent(block, block.builtInRegistryHolder().tags().toList());
        bindNow(block, tags);
    }

    private static void bindNow(Block block, List<TagKey<Block>> tags) {
        try {
            var m = Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
            m.setAccessible(true);
            m.invoke(block.builtInRegistryHolder(), tags);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static GenRegionForTests region() throws ReflectiveOperationException {
        var region = GenRegionForTests.modernHeights();
        var d = region.getLevel().dimensionType();
        Allocated.set(region.getLevel(), Level.class, "dimensionTypeRegistration", Holder.direct(new DimensionType(d.fixedTime(), d.hasSkyLight(), d.hasCeiling(), d.ultraWarm(),
                d.natural(), d.coordinateScale(), d.bedWorks(), d.respawnAnchorWorks(), MIN, 384, 384, d.infiniburn(), d.effectsLocation(), d.ambientLight(), d.monsterSettings())));
        return region;
    }

    /** The heights of legacy y = 0 in the runs of a generator, the mod's own first. */
    private static List<Integer> runs() {
        var shifts = new ArrayList<Integer>(List.of(0));
        for (int k = 0; k < OreSpread.deepPasses(MIN); k++) shifts.add(OreSpread.bottomOfPass(MIN, k));
        return shifts;
    }

    private static void enter(int shift) {
        if (shift == 0) World.mcc$setRefuseOres(true);
        else World.mcc$enterShifted(shift);
    }

    private static void leaveRun(int shift) {
        if (shift == 0) World.mcc$setRefuseOres(false);
        else World.mcc$leaveShifted();
    }

    @Test
    void aVeinStandsAtOneHeight() throws Exception {
        var region = region();
        World world = WorldBridge1122.wrap(region);
        var ore = legacyconnector.v1_12_2.net.minecraft.init.Blocks.COAL_ORE.getDefaultState();
        int passes = OreSpread.deepPasses(MIN), moved = 0, stayed = 0;
        assertTrue(passes > 1, "the ores of a mod are spread over several heights");
        for (int i = 0; i < 48; i++) {
            int x = 33 + i % 9, y = 6 + i, z = 1 + i % 11; // chunk 2, 0: two away from the one that is populated
            Map<Integer, Integer> at = new TreeMap<>();
            DeferredGenWrites.dropped(() -> {
                for (int shift : runs()) each(x, y + shift, z, p -> DeferredGenWrites.block(region.getLevel(), p, Blocks.STONE.defaultBlockState()));
                for (int shift : runs()) {
                    enter(shift);
                    try {
                        each(x, y, z, p -> world.setBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(p.getX(), p.getY(), p.getZ()), ore, 2));
                    } finally {
                        leaveRun(shift);
                    }
                }
                for (int shift : runs()) {
                    each(x, y + shift, z, p -> {
                        if (DeferredGenWrites.pendingState(region.getLevel(), p).is(Blocks.COAL_ORE)) at.merge(shift, 1, Integer::sum);
                    });
                }
            });
            int pass = OreSpread.decide(x, y, z, passes);
            int height = pass == 0 ? 0 : OreSpread.bottomOfPass(MIN, passes - pass);
            assertEquals(Map.of(height, 8), at, "vein " + i + " at " + x + " " + y + " " + z);
            if (pass == 0) stayed++;
            else moved++;
        }
        assertTrue(moved > 10 && stayed > 2, moved + " lower down, " + stayed + " at the mod's own height");
    }

    /** The runs lower down are for the ores: the walls of a building are written by the one at the mod's own heights. */
    @Test
    void aBuildingIsWrittenOnce() throws Exception {
        var region = region();
        World world = WorldBridge1122.wrap(region);
        var wall = legacyconnector.v1_12_2.net.minecraft.init.Blocks.DIRT.getDefaultState();
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(36, 40, 5);
        DeferredGenWrites.dropped(() -> {
            for (int shift : runs()) {
                DeferredGenWrites.block(region.getLevel(), new BlockPos(36, 40 + shift, 5), Blocks.STONE.defaultBlockState());
                enter(shift);
                try {
                    world.setBlockState(at, wall, 2);
                } finally {
                    leaveRun(shift);
                }
                assertSame(shift == 0 ? Blocks.DIRT : Blocks.STONE, DeferredGenWrites.pendingState(region.getLevel(), new BlockPos(36, 40 + shift, 5)).getBlock(), "run " + shift);
            }
        });
    }

    /** Two by two by two blocks, from the corner its generator starts at. */
    private static void each(int x, int y, int z, java.util.function.Consumer<BlockPos> write) {
        for (int i = 0; i < 8; i++) write.accept(new BlockPos(x + (i & 1), y + (i >> 1 & 1), z + (i >> 2)));
    }
}
