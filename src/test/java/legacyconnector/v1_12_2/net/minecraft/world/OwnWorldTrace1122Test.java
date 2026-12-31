package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A line through a world a mod made itself (a preview of a building) meets the blocks the mod's getBlockState answers. */
class OwnWorldTrace1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Preview extends World {
        final Map<BlockPos, IBlockState> blocks = new HashMap<>();

        Preview() {
            super((LevelAccessor) null);
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return blocks.getOrDefault(pos, Blocks.AIR.getDefaultState());
        }
    }

    private static final Vec3d FROM = new Vec3d(0.5, 64.5, 0.5);

    @Test
    void theFirstBlockIsHit() {
        var world = new Preview();
        world.blocks.put(new BlockPos(4, 64, 0), Blocks.STONE.getDefaultState());
        world.blocks.put(new BlockPos(6, 64, 0), Blocks.STONE.getDefaultState());
        var hit = world.rayTraceBlocks(FROM, new Vec3d(9.5, 64.5, 0.5));
        assertNotNull(hit);
        assertEquals(RayTraceResult.Type.BLOCK, hit.typeOfHit);
        assertEquals(new BlockPos(4, 64, 0), hit.getBlockPos());
        assertEquals(EnumFacing.WEST, hit.sideHit);
        assertEquals(4, hit.hitVec.x, 1e-6);
        var back = world.rayTraceBlocks(new Vec3d(9.5, 64.5, 0.5), FROM);
        assertEquals(new BlockPos(6, 64, 0), back.getBlockPos());
        assertEquals(EnumFacing.EAST, back.sideHit);
        assertNull(world.rayTraceBlocks(FROM, new Vec3d(3.5, 64.5, 0.5)));
        assertNull(world.rayTraceBlocks(FROM, new Vec3d(Double.NaN, 64.5, 0.5)));
    }

    @Test
    void upAndDown() {
        var world = new Preview();
        world.blocks.put(new BlockPos(0, 60, 0), Blocks.STONE.getDefaultState());
        var down = world.rayTraceBlocks(FROM, new Vec3d(0.5, 55, 0.5));
        assertEquals(EnumFacing.UP, down.sideHit);
        assertEquals(61, down.hitVec.y, 1e-6);
    }

    /** A miss with the last cell asked for, as the original answered it: where the line entered the last cell without a block. */
    @Test
    void theLastEmptyCell() {
        var miss = new Preview().rayTraceBlocks(FROM, new Vec3d(3.5, 64.5, 0.5), false, false, true);
        assertEquals(RayTraceResult.Type.MISS, miss.typeOfHit);
        assertEquals(new BlockPos(3, 64, 0), miss.getBlockPos());
        assertNull(new Preview().rayTraceBlocks(FROM, new Vec3d(3.5, 64.5, 0.5), false, false, false));
    }
}
