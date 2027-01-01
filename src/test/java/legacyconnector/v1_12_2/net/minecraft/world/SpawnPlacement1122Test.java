package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.SpawnPlacementType;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.12.2 placement type asked for a place. */
class SpawnPlacement1122Test {
    private static final BlockPos AT = new BlockPos(3, 64, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Floor extends World {
        final LevelAccessor level;
        final IBlockState below;

        Floor(LevelAccessor level, IBlockState below) {
            super((LevelAccessor) null);
            this.level = level;
            this.below = below;
        }

        @Override
        public LevelAccessor mcc$access() {
            return level;
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return pos.getY() < 64 ? below : Blocks.AIR.getDefaultState();
        }
    }

    /** 1.12.2: without a mod's own rule, the game's rule of the constant: a floor under it on the ground, water for swimmers. */
    @Test
    void aConstantUsesTheGamesRule() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var stone = new Floor(level, Blocks.STONE.getDefaultState());
        var nothing = new Floor(level, Blocks.AIR.getDefaultState());
        assertTrue(SpawnPlacementType.ON_GROUND.canSpawnAt(stone, AT));
        assertFalse(SpawnPlacementType.ON_GROUND.canSpawnAt(nothing, AT));
        assertFalse(SpawnPlacementType.IN_WATER.canSpawnAt(stone, AT));
    }
}
