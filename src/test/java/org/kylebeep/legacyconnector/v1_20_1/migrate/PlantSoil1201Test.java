package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable;
import legacyconnector.v1_20_1.net.minecraftforge.common.PlantType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.TriState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge's canSustainPlant behind NeoForge's: only what a hook gives or changes is an answer. */
class PlantSoil1201Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        ImmediateWithBuffers1201Test.boot();
    }

    private static TriState ask(PlantSoil1201.Old old, BlockState soil) {
        return PlantSoil1201.ask(old, soil, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP, Blocks.OAK_SAPLING.defaultBlockState());
    }

    @Test
    void theBodyAloneLeavesTheDecisionToThePlant() {
        assertEquals(TriState.DEFAULT, ask(PlantSoil1201::body, Blocks.FARMLAND.defaultBlockState()));
        assertEquals(TriState.DEFAULT, ask(PlantSoil1201::body, Blocks.STONE.defaultBlockState()));
    }

    @Test
    void aHookThatCancelsDecidesEvenWithTheBodysAnswer() {
        assertEquals(TriState.TRUE, ask((s, l, p, f, i) -> true, Blocks.STONE.defaultBlockState()));
        assertEquals(TriState.TRUE, ask((s, l, p, f, i) -> true, Blocks.FARMLAND.defaultBlockState()));
        assertEquals(TriState.FALSE, ask((s, l, p, f, i) -> false, Blocks.FARMLAND.defaultBlockState()));
    }

    @Test
    void aHookThatChangesTheReturnedAnswerDecides() {
        assertEquals(TriState.TRUE, ask((s, l, p, f, i) -> !PlantSoil1201.body(s, l, p, f, i), Blocks.STONE.defaultBlockState()));
    }

    @Test
    void aHookMayAskAboutAnotherBlock() {
        PlantSoil1201.Old asks = (s, l, p, f, i) -> {
            assertEquals(TriState.DEFAULT, ask(PlantSoil1201::body, Blocks.FARMLAND.defaultBlockState()));
            return PlantSoil1201.body(s, l, p, f, i);
        };
        assertEquals(TriState.DEFAULT, ask(asks, Blocks.STONE.defaultBlockState()));
    }

    @Test
    void aSuperCallWithoutHooksGetsForgesRules() {
        var plant = MiddleCompat.plantable(Blocks.OAK_SAPLING.defaultBlockState());
        assertTrue(MiddleCompat.superCanSustainPlant(Blocks.STONE, Blocks.FARMLAND.defaultBlockState(), EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP, plant));
        assertFalse(MiddleCompat.superCanSustainPlant(Blocks.STONE, Blocks.STONE.defaultBlockState(), EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP, plant));
    }

    @Test
    void aModsOwnCallGetsForgesRules() {
        var plant = MiddleCompat.plantable(Blocks.OAK_SAPLING.defaultBlockState());
        assertTrue(PlantSoil1201.body(Blocks.FARMLAND.defaultBlockState(), EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP, plant));
        assertFalse(PlantSoil1201.body(Blocks.STONE.defaultBlockState(), EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP, plant));
    }

    /** A seed item of a mod: it is no block, only its state and its type say which plant it is. */
    private record Seed(net.minecraft.world.level.block.Block grows, PlantType type) implements IPlantable {
        @Override
        public BlockState getPlant(BlockGetter level, BlockPos pos) {
            return grows.defaultBlockState();
        }

        @Override
        public PlantType getPlantType(BlockGetter level, BlockPos pos) {
            return type;
        }
    }

    /** A bush that takes obsidian. */
    private record Bush() implements IPlantable, org.kylebeep.legacyconnector.mixin.BushSoilAccessor {
        @Override
        public boolean legacyconnector$mayPlaceOn(BlockState soil, BlockGetter level, BlockPos pos) {
            return soil.is(Blocks.OBSIDIAN);
        }
    }

    private static boolean takes(IPlantable plant, net.minecraft.world.level.block.Block soil, BlockGetter level) {
        return MiddleCompat.defaultCanSustainPlant(soil.defaultBlockState(), level, BlockPos.ZERO, Direction.UP, plant);
    }

    private static boolean takes(IPlantable plant, net.minecraft.world.level.block.Block soil) {
        return takes(plant, soil, EmptyBlockGetter.INSTANCE);
    }

    /** Forge's order: the cactus and the cane by the plant's state, then the bush's own answer, then the type. No tag is known here, so the blocks named. */
    @Test
    void thePlantItselfComesBeforeItsType() {
        IPlantable cactus = new Seed(Blocks.CACTUS, PlantType.PLAINS), cane = new Seed(Blocks.SUGAR_CANE, PlantType.BEACH);
        assertTrue(takes(cactus, Blocks.CACTUS), "a cactus on a cactus");
        assertFalse(takes(cactus, Blocks.FARMLAND), "a cactus on farmland");
        assertTrue(takes(cane, Blocks.SUGAR_CANE), "a cane on a cane");
        assertFalse(takes(cane, Blocks.STONE), "a cane on stone");
        assertTrue(takes(new Bush(), Blocks.OBSIDIAN), "a bush on what it takes itself");
        assertFalse(takes(new Bush(), Blocks.STONE), "a bush on stone");
    }

    @Test
    void theTypesGroundIsForges() {
        IPlantable desert = new Seed(Blocks.DEAD_BUSH, PlantType.DESERT), water = new Seed(Blocks.LILY_PAD, PlantType.WATER);
        assertTrue(takes(desert, Blocks.TERRACOTTA), "a desert plant on terracotta");
        assertTrue(takes(desert, Blocks.RED_GLAZED_TERRACOTTA), "a desert plant on glazed terracotta");
        assertFalse(takes(desert, Blocks.FARMLAND), "a desert plant on farmland");
        assertTrue(takes(water, Blocks.ICE), "a water plant on ice");
        BlockGetter flooded = new BlockGetter() {
            @Override
            public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos) {
                return null;
            }

            @Override
            public BlockState getBlockState(BlockPos pos) {
                return Blocks.WATER.defaultBlockState();
            }

            @Override
            public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) {
                return getBlockState(pos).getFluidState();
            }

            @Override
            public int getHeight() {
                return 16;
            }

            @Override
            public int getMinBuildHeight() {
                return 0;
            }
        };
        assertFalse(takes(water, Blocks.ICE, flooded), "a water plant under water");
        assertFalse(takes(new Seed(Blocks.POPPY, PlantType.get("somewhere")), Blocks.FARMLAND), "a type nobody knows");
        assertTrue(takes(new Seed(Blocks.POPPY, PlantType.PLAINS), Blocks.FARMLAND), "a plains plant on farmland");
    }
}
