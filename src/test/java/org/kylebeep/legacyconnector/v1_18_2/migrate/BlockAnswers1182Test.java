package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** An older block's own offset, loot table and rain method reach the properties and methods of today. */
class BlockAnswers1182Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ((MappedRegistry<Block>) BuiltInRegistries.BLOCK).unfreeze(); // the test's blocks are never registered
    }

    private static final BlockPos POS = new BlockPos(7, 64, 13);

    @Test
    void theOffsetMovesABlockWithoutCollision() {
        Block flower = new Block(BlockBehaviour.Properties.of().noCollision());
        BlockAnswers1182.offset(flower, BlockBehaviour.OffsetType.XZ);
        assertNotEquals(Vec3.ZERO, flower.defaultBlockState().getOffset(EmptyBlockGetter.INSTANCE, POS));
        BlockAnswers1182.offset(flower, BlockBehaviour.OffsetType.NONE);
        assertFalse(flower.defaultBlockState().hasOffsetFunction());
    }

    /** The game's plant classes said their offset by method up to 1.18.2, whatever the properties were made from; their copy says none. */
    @Test
    void aPlantOfTheGamesClassStandsOffTheMiddle() {
        var copied = org.kylebeep.legacyconnector.v1_19_2.migrate.Materials1192.copyInPlace(net.minecraft.world.level.block.Blocks.POPPY);
        var flower = new net.minecraft.world.level.block.FlowerBlock(net.minecraft.world.effect.MobEffects.LUCK, 5, copied);
        assertFalse(flower.defaultBlockState().hasOffsetFunction());
        BlockAnswers1182.offset(flower, BlockAnswers1182.offsetOf(flower));
        Vec3 moved = flower.defaultBlockState().getOffset(EmptyBlockGetter.INSTANCE, POS);
        assertTrue(moved.x != 0 && moved.y == 0, moved.toString());
        String[] xz = {"poppy", "sunflower", "tall_grass", "tall_seagrass", "bamboo", "bamboo_sapling", "nether_sprouts", "warped_roots", "hanging_roots", "pointed_dripstone"};
        for (String id : xz) assertSame(BlockBehaviour.OffsetType.XZ, of(id), id);
        for (String id : new String[] {"short_grass", "fern", "small_dripleaf"}) assertSame(BlockBehaviour.OffsetType.XYZ, of(id), id);
        for (String id : new String[] {"stone", "dead_bush", "oak_sapling", "seagrass"}) assertSame(BlockBehaviour.OffsetType.NONE, of(id), id);
        assertTrue(BlockAnswers1182.offsetByClass("1.14.4") && BlockAnswers1182.offsetByClass("1.18.2"));
        assertFalse(BlockAnswers1182.offsetByClass("1.19.2") || BlockAnswers1182.offsetByClass("") || BlockAnswers1182.offsetByClass("1.12.2"));
    }

    private static BlockBehaviour.OffsetType of(String id) {
        return BlockAnswers1182.offsetOf(BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(id)));
    }

    @Test
    void aSolidBlockStaysWhereItIsAndItsCacheCanBeBuilt() {
        Block stone = new Block(BlockBehaviour.Properties.of());
        BlockAnswers1182.offset(stone, BlockBehaviour.OffsetType.XZ);
        assertFalse(stone.defaultBlockState().hasOffsetFunction());
        stone.defaultBlockState().initCache();
    }

    @Test
    void theLootTableIsTheOneNamed() {
        Block torch = new Block(BlockBehaviour.Properties.of());
        BlockAnswers1182.loot(torch, Identifier.fromNamespaceAndPath("mod", "blocks/torch"));
        assertEquals("mod:blocks/torch", torch.getLootTable().identifier().toString());
    }

    @Test
    void onlyRainIsHandedOn() {
        int[] calls = {0};
        class Basin extends Block implements BlockAnswers1182.RainSource {
            Basin() {
                super(BlockBehaviour.Properties.of());
            }

            @Override
            public void handleRain(Level level, BlockPos pos) {
                calls[0]++;
            }
        }
        Basin basin = new Basin();
        BlockAnswers1182.precipitation(basin, basin.defaultBlockState(), null, POS, Biome.Precipitation.SNOW);
        assertEquals(0, calls[0]);
        BlockAnswers1182.precipitation(basin, basin.defaultBlockState(), null, POS, Biome.Precipitation.RAIN);
        assertTrue(calls[0] == 1);
    }
}
