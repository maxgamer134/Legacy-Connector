package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OresGivingWay1710;

/** The rocks that took stone's place underground answer a 1.7.10 mod's {@code isReplaceableOreGen} as stone did, and a vein in them still stands once. */
class RockForVeins1710Test {
    private static final Map<Block, List<TagKey<Block>>> TAGS = new HashMap<>();
    private static final List<Block> OVER_ZERO = List.of(net.minecraft.world.level.block.Blocks.STONE, net.minecraft.world.level.block.Blocks.GRANITE,
            net.minecraft.world.level.block.Blocks.DIORITE, net.minecraft.world.level.block.Blocks.ANDESITE);
    private static final List<Block> UNDER_ZERO = List.of(net.minecraft.world.level.block.Blocks.DEEPSLATE, net.minecraft.world.level.block.Blocks.TUFF);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        for (Block rock : OVER_ZERO) tag(rock, BlockTags.BASE_STONE_OVERWORLD, BlockTags.STONE_ORE_REPLACEABLES);
        for (Block rock : UNDER_ZERO) tag(rock, BlockTags.BASE_STONE_OVERWORLD, BlockTags.DEEPSLATE_ORE_REPLACEABLES);
        for (Block ore : List.of(net.minecraft.world.level.block.Blocks.IRON_ORE, net.minecraft.world.level.block.Blocks.DEEPSLATE_IRON_ORE)) tag(ore, Tags.Blocks.ORES);
        OresGivingWay1710.forget();
    }

    @SafeVarargs
    private static void tag(Block block, TagKey<Block>... tags) {
        TAGS.put(block, block.builtInRegistryHolder().tags().toList());
        bind(block, List.of(tags));
    }

    private static void bind(Block block, List<TagKey<Block>> tags) {
        try {
            var m = Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
            m.setAccessible(true);
            m.invoke(block.builtInRegistryHolder(), tags);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @AfterAll
    static void tagsAsBefore() {
        TAGS.forEach(RockForVeins1710Test::bind);
        OresGivingWay1710.forget();
    }

    @AfterEach
    void noPassLeft() {
        World.mcc$setOreMode(0);
        World.mcc$takeDeepKept();
        World.mcc$takeDeepStructure();
    }

    private static boolean gives(Block rock, legacyconnector.v1_7_10.net.minecraft.block.Block target) {
        return BlockBridge.legacyBlock(rock.defaultBlockState()).isReplaceableOreGen(null, 0, 0, 0, target);
    }

    @Test
    void todaysRocksAnswerAsStone() {
        for (Block rock : OVER_ZERO) assertTrue(gives(rock, Blocks.stone), rock.toString());
        for (Block rock : UNDER_ZERO) assertTrue(gives(rock, Blocks.stone), rock.toString());
        for (Block rock : UNDER_ZERO) assertFalse(gives(rock, Blocks.dirt), rock.toString());
        for (Block other : List.of(net.minecraft.world.level.block.Blocks.DIRT, net.minecraft.world.level.block.Blocks.BEDROCK, net.minecraft.world.level.block.Blocks.AIR,
                net.minecraft.world.level.block.Blocks.CALCITE, net.minecraft.world.level.block.Blocks.IRON_ORE, net.minecraft.world.level.block.Blocks.NETHERRACK)) {
            assertFalse(gives(other, Blocks.stone), other.toString());
        }
        assertTrue(gives(net.minecraft.world.level.block.Blocks.NETHERRACK, Blocks.netherrack));
    }

    /** What each pass changed for one vein, the deep passes from the bottom up, then the normal one. {@code edge}: the first height of stone. */
    private static List<Map<BlockPos, BlockState>> passes(int edge, int[] shifts, int x, int y, int z) throws ReflectiveOperationException {
        var region = GenRegionForTests.modernHeights();
        var at = new BlockPos.MutableBlockPos();
        for (int bx = -4; bx < 28; bx++) {
            for (int bz = -4; bz < 28; bz++) {
                for (int by = -64; by < 64; by++) {
                    region.setBlock(at.set(bx, by, bz), (by < edge ? net.minecraft.world.level.block.Blocks.DEEPSLATE : net.minecraft.world.level.block.Blocks.STONE).defaultBlockState(), 2);
                }
            }
        }
        var world = World.mcc$wrap(region);
        var all = new ArrayList<Map<BlockPos, BlockState>>();
        for (int shift : shifts) {
            var before = new HashMap<>(region.blocks);
            if (shift != 0) World.mcc$enterShiftedPass(shift);
            else World.mcc$setOreMode(shifts.length == 1 ? 0 : 2);
            try {
                world.mcc$building("test", () -> new WorldGenMinable(Blocks.iron_ore, 9, Blocks.stone).generate(world, new Random(31L * x + 7L * y + z), x, y, z));
                World.mcc$takeDeepKept();
                World.mcc$takeDeepStructure();
            } finally {
                if (shift != 0) World.mcc$leaveDeepPass();
                World.mcc$setOreMode(0);
            }
            var now = new HashMap<BlockPos, BlockState>();
            region.blocks.forEach((p, s) -> {
                if (before.get(p) != s) now.put(p, s);
            });
            all.add(now);
        }
        java.lang.ref.Reference.reachabilityFence(region);
        return all;
    }

    /** Deepslate reaches up to 8 in today's land. A vein there is made whole, by one pass alone. */
    @Test
    void aVeinAcrossTheDeepslateEdgeStandsOnce() throws ReflectiveOperationException {
        int normal = 0;
        for (int x = 0; x < 8; x++) {
            for (int y = 4; y <= 10; y += 2) {
                int whole = passes(-64, new int[] {0}, x, y, 3).get(0).size();
                assertTrue(whole > 0);
                var made = passes(8, new int[] {-64, -48, -32, -16, 0}, x, y, 3);
                int by = 0, blocks = 0;
                for (var one : made) {
                    if (!one.isEmpty()) by++;
                    blocks += one.size();
                }
                String vein = "vein at " + x + " " + y;
                assertEquals(1, by, vein);
                assertEquals(whole, blocks, vein);
                if (!made.get(4).isEmpty()) normal++;
            }
        }
        assertTrue(normal > 2, "veins of the normal pass: " + normal);
    }
}
