package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.SpawnPlacementType;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** Where 1.12.2 aims lightning and where it lets a creature spawn. */
class LightningAimAndSpawnPlace1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static final class Living extends EntityLivingBase {
        boolean alive;
        BlockPos at;

        private Living() {
            super((World) null);
        }

        @Override
        public boolean isEntityAlive() {
            return alive;
        }

        @Override
        public BlockPos getPosition() {
            return at;
        }
    }

    private static Living living(boolean alive, BlockPos at) throws Exception {
        var made = Allocated.of(Living.class);
        made.alive = alive;
        made.at = at;
        return made;
    }

    private static final class Sky extends WorldServer {
        int top = 70;
        final List<Object> entities = new ArrayList<>();
        final List<BlockPos> covered = new ArrayList<>();
        AxisAlignedBB searched;

        Sky(net.minecraft.server.level.ServerLevel level) {
            super(level);
        }

        @Override
        public BlockPos getPrecipitationHeight(BlockPos pos) {
            return new BlockPos(pos.getX(), top, pos.getZ());
        }

        @Override
        public int getHeight() {
            return 256;
        }

        @Override
        public boolean canSeeSky(BlockPos pos) {
            return !covered.contains(pos);
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public List getEntitiesWithinAABB(Class type, AxisAlignedBB box) {
            searched = box;
            return entities;
        }
    }

    /**
     * The box runs from the rain height to the top of the world, 3 wider on every side. A living entity in it that is alive and sees the sky draws the
     * strike; else the rain height, two higher when that is -1.
     */
    @Test
    void lightningGoesToAnEntityUnderTheOpenSky() throws Exception {
        var world = new Sky(BlocksLevel.of(Map.of()));
        var covered = new BlockPos(11, 70, 20);
        var open = new BlockPos(12, 71, 21);
        world.covered.add(covered);
        world.entities.add(living(false, new BlockPos(9, 70, 20)));
        world.entities.add(living(true, covered));
        world.entities.add(living(true, open));
        var column = new BlockPos(10, 0, 20);

        assertEquals(open, world.adjustPosToNearbyEntity(column));
        assertEquals(7.0, world.searched.minX);
        assertEquals(67.0, world.searched.minY);
        assertEquals(17.0, world.searched.minZ);
        assertEquals(13.0, world.searched.maxX);
        assertEquals(259.0, world.searched.maxY);
        assertEquals(23.0, world.searched.maxZ);

        world.entities.clear();
        assertEquals(new BlockPos(10, 70, 20), world.adjustPosToNearbyEntity(column));
        world.top = -1;
        assertEquals(new BlockPos(10, 1, 20), world.adjustPosToNearbyEntity(column));
    }

    /**
     * Inside the world border only. On the ground: a floor that lets creatures spawn, not bedrock or barrier, and two free blocks. In water: water here
     * and below, no full block above.
     */
    @Test
    void aCreatureSpawnsOnAFloorOrInWaterInsideTheBorder() throws Exception {
        var water = Blocks.WATER.defaultBlockState();
        var stone = Blocks.STONE.defaultBlockState();
        Map<net.minecraft.core.BlockPos, BlockState> blocks = new java.util.HashMap<>();
        blocks.put(at(0, 63), stone);
        blocks.put(at(1, 63), Blocks.BEDROCK.defaultBlockState());
        blocks.put(at(2, 63), stone);
        blocks.put(at(2, 65), stone);
        blocks.put(at(3, 63), water);
        blocks.put(at(3, 64), water);
        blocks.put(at(4, 63), water);
        blocks.put(at(4, 64), water);
        blocks.put(at(4, 65), stone);
        blocks.put(at(20, 63), stone);
        var level = BlocksLevel.of(blocks).withServer();
        var world = WorldBridge1122.wrap(level);

        assertTrue(spawns(SpawnPlacementType.ON_GROUND, world, 0));
        assertFalse(spawns(SpawnPlacementType.ON_GROUND, world, 1), "bedrock");
        assertFalse(spawns(SpawnPlacementType.ON_GROUND, world, 2), "no room for the head");
        assertFalse(spawns(SpawnPlacementType.ON_GROUND, world, 5), "no floor");
        assertTrue(spawns(SpawnPlacementType.IN_WATER, world, 3));
        assertFalse(spawns(SpawnPlacementType.IN_WATER, world, 4), "a full block above");
        assertFalse(spawns(SpawnPlacementType.IN_WATER, world, 0), "no water");
        assertTrue(spawns(SpawnPlacementType.ON_GROUND, world, 20));

        level.getWorldBorder().setSize(10.0);
        assertFalse(spawns(SpawnPlacementType.ON_GROUND, world, 20), "outside the border");
        assertTrue(spawns(SpawnPlacementType.ON_GROUND, world, 0));
    }

    private static net.minecraft.core.BlockPos at(int x, int y) {
        return new net.minecraft.core.BlockPos(x, y, 0);
    }

    private static boolean spawns(SpawnPlacementType type, World world, int x) {
        return WorldEntitySpawner.canCreatureTypeSpawnAtLocation(type, world, new BlockPos(x, 64, 0));
    }
}
