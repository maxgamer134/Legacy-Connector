package legacyconnector.v1_12_2.net.minecraft.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNodeType;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.MapWorld1122;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Block answers of 1.12.2 that a mod may override or ask. */
class BlockAnswers1122Test {
    private static final BlockPos AT = new BlockPos(3, 64, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static class Plain extends Block {
        Plain() {
            super(Material.ROCK);
        }
    }

    /** 1.12.2: a path node is DAMAGE_FIRE when the block says it burns, else null; the four argument form asks the three argument one. */
    @Test
    void aBurningBlockIsAFireNode() throws Exception {
        var world = MapWorld1122.empty();
        var plain = new Plain();
        assertNull(plain.getAiPathNodeType(plain.getDefaultState(), world, AT));
        assertNull(plain.getAiPathNodeType(plain.getDefaultState(), world, AT, null));
        var hot = new Plain() {
            @Override
            public boolean isBurning(IBlockAccess w, BlockPos pos) {
                return true;
            }
        };
        assertEquals(PathNodeType.DAMAGE_FIRE, hot.getAiPathNodeType(hot.getDefaultState(), world, AT));
        assertEquals(PathNodeType.DAMAGE_FIRE, hot.getAiPathNodeType(hot.getDefaultState(), world, AT, null));
    }

    /** 1.12.2 hands back the state itself. */
    @Test
    void theStateSeenFromAPlaceIsTheState() throws Exception {
        var plain = new Plain();
        var state = plain.getDefaultState();
        assertSame(state, plain.getStateAtViewpoint(state, MapWorld1122.empty(), AT, new Vec3d(0.0D, 0.0D, 0.0D)));
    }

    /** 1.12.2: no block draws its own breaking progress unless it says so; the state asks its block. */
    @Test
    void breakingProgressIsTheBlocksAnswer() {
        var plain = new Plain();
        assertFalse(plain.hasCustomBreakingProgress(plain.getDefaultState()));
        assertFalse(plain.getDefaultState().hasCustomBreakingProgress());
        var own = new Plain() {
            @Override
            public boolean hasCustomBreakingProgress(IBlockState state) {
                return true;
            }
        };
        assertTrue(own.getDefaultState().hasCustomBreakingProgress());
    }

    /** A block that records the face it was asked about. */
    private static final class Tinder extends Block {
        final List<EnumFacing> asked = new ArrayList<>();

        Tinder() {
            super(Material.WOOD);
        }

        @Override
        public boolean isFlammable(IBlockAccess world, BlockPos pos, EnumFacing face) {
            asked.add(face);
            return true;
        }
    }

    /** 1.12.2's two argument canCatchFire asks the block whether its top face burns. */
    @Test
    void fireAsksTheTopFace() throws Exception {
        var tinder = new Tinder();
        var world = MapWorld1122.empty().put(AT, tinder.getDefaultState());
        assertTrue(Blocks.FIRE.canCatchFire(world, AT));
        assertEquals(List.of(EnumFacing.UP), tinder.asked);
        assertFalse(Blocks.FIRE.canCatchFire(world, AT.up()), "air does not burn");
    }

    private static final class Rain extends World {
        Set<BlockPos> wet;

        private Rain() {
            super((net.minecraft.world.level.Level) null);
        }

        @Override
        public boolean isRainingAt(BlockPos pos) {
            return wet.contains(pos);
        }
    }

    /** 1.12.2: fire dies in rain at its place or at any of the four sides; rain only above or below does not count. */
    @Test
    void rainAtTheFireOrBesideItEndsIt() throws Exception {
        var rain = Allocated.of(Rain.class);
        rain.wet = new HashSet<>();
        assertFalse(Blocks.FIRE.canDie(rain, AT));
        for (BlockPos wet : List.of(AT, AT.west(), AT.east(), AT.north(), AT.south())) {
            rain.wet = new HashSet<>(Set.of(wet));
            assertTrue(Blocks.FIRE.canDie(rain, AT), "rain at " + wet);
        }
        rain.wet = new HashSet<>(Set.of(AT.up(), AT.down()));
        assertFalse(Blocks.FIRE.canDie(rain, AT));
    }
}
