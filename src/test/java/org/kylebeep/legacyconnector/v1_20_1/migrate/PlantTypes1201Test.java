package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable;
import legacyconnector.v1_20_1.net.minecraftforge.common.PlantType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** What Forge 1.20.1's plants answered a mod's {@code super.getPlantType} and {@code super.getPlant}. */
class PlantTypes1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A mod's flower that grows on sand, and asks its parent elsewhere. */
    private static final class SandFlower extends net.minecraft.world.level.block.FlowerBlock implements IPlantable {
        private SandFlower() {
            super(net.minecraft.world.effect.MobEffects.LUCK, 1, Properties.of());
        }

        @Override
        public PlantType getPlantType(BlockGetter level, BlockPos pos) {
            return pos.getY() > 0 ? PlantType.DESERT : PlantTypes1201.superType(this, level, pos);
        }
    }

    @Test
    void theGamesPlantsAnswerAsInForge() {
        Object[][] plants = {{Blocks.WHEAT, PlantType.CROP}, {Blocks.PUMPKIN_STEM, PlantType.CROP}, {Blocks.PITCHER_CROP, PlantType.CROP},
                {Blocks.OAK_SAPLING, PlantType.PLAINS}, {Blocks.POPPY, PlantType.PLAINS}, {Blocks.ATTACHED_PUMPKIN_STEM, PlantType.PLAINS},
                {Blocks.DEAD_BUSH, PlantType.DESERT}, {Blocks.LILY_PAD, PlantType.WATER}, {Blocks.RED_MUSHROOM, PlantType.CAVE},
                {Blocks.NETHER_WART, PlantType.NETHER}, {Blocks.CACTUS, PlantType.DESERT}, {Blocks.SUGAR_CANE, PlantType.BEACH}};
        for (Object[] p : plants) {
            assertSame(p[1], PlantTypes1201.superType((Block) p[0], null, null), p[0].toString());
            assertSame(p[1], PlantTypes1201.type((Block) p[0], null, null), p[0].toString());
        }
    }

    @Test
    void aModsPlantIsAskedItselfAndItsSuperCallIsNot() throws ReflectiveOperationException {
        SandFlower flower = Allocated.of(SandFlower.class);
        assertSame(PlantType.DESERT, PlantTypes1201.type(flower, null, new BlockPos(0, 5, 0)));
        assertSame(PlantType.PLAINS, PlantTypes1201.type(flower, null, BlockPos.ZERO));
    }

    @Test
    void aPlantsStateIsTheOneThereExceptForCactusAndCane() throws ReflectiveOperationException {
        var old = Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, 5);
        var cactus = Blocks.CACTUS.defaultBlockState().setValue(net.minecraft.world.level.block.CactusBlock.AGE, 7);
        BlockGetter level = BlocksLevel.of(java.util.Map.of(BlockPos.ZERO, old, BlockPos.ZERO.above(), cactus));
        assertEquals(old, PlantTypes1201.superPlant(Blocks.WHEAT, level, BlockPos.ZERO));
        assertEquals(Blocks.POPPY.defaultBlockState(), PlantTypes1201.superPlant(Blocks.POPPY, level, BlockPos.ZERO));
        assertEquals(Blocks.CACTUS.defaultBlockState(), PlantTypes1201.superPlant(Blocks.CACTUS, level, BlockPos.ZERO.above()));
    }
}
