package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.server.integrated.IntegratedServer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Answers of 1.12.2's server, entities and players, as read from the bytecode of the game with Forge's patches. */
class WorldAnswers1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @Test
    void theBuildLimitIsWhatWasSet() {
        var server = new MinecraftServer();
        server.setBuildLimit(40);
        assertEquals(40, server.getBuildLimit());
        server.setBuildLimit(1000);
        assertEquals(1000, server.getBuildLimit());
    }

    @Test
    void aSinglePlayerServerNeverSaysItMakesStructures() {
        assertFalse(new IntegratedServer().canStructuresSpawn());
    }

    @Test
    void anEntityPutSomewhereSaysSoOnce() throws ReflectiveOperationException {
        var modern = new PrimedTnt(EntityType.TNT, BlocksLevel.of(Map.of()));
        var entity = new Entity(modern) {};
        assertFalse(entity.setPositionNonDirty());
        entity.setPosition(1.0D, 70.0D, 1.0D);
        assertFalse(entity.setPositionNonDirty(), "only setPositionAndUpdate marks it");
        entity.setPositionAndUpdate(4.5D, 71.0D, 6.5D);
        assertTrue(entity.setPositionNonDirty());
        assertFalse(entity.setPositionNonDirty());
        assertEquals(4.5D, modern.getX());
    }

    @Test
    void theDimensionAModChoseForAPlayer() throws ReflectiveOperationException {
        var modern = AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
        var player = new EntityPlayerMP(modern);
        assertFalse(player.hasSpawnDimension());
        assertEquals(0, player.getSpawnDimension());
        player.setSpawnDimension(7);
        assertTrue(player.hasSpawnDimension());
        assertEquals(7, player.getSpawnDimension());
        assertEquals(7, new EntityPlayerMP(modern).getSpawnDimension(), "kept with the player, not with the view of it");
        player.setSpawnDimension(null);
        assertFalse(player.hasSpawnDimension());
        assertEquals(0, player.getSpawnDimension());
    }

    /** A player over a table of blocks that notes on what it is said to fall. */
    private static final class Falling extends EntityPlayerMP {
        private final MapWorld1122 world;
        IBlockState state;
        BlockPos pos;

        Falling(net.minecraft.server.level.ServerPlayer modern, MapWorld1122 world) {
            super(modern);
            this.world = world;
        }

        @Override
        public World mcc$world() {
            return world;
        }

        @Override
        public void updateFallState(double y, boolean onGroundIn, IBlockState state, BlockPos pos) {
            this.state = state;
            this.pos = pos;
        }
    }

    @Test
    void aPlayerFallsOnWhatIsAFifthOfABlockUnderIt() throws ReflectiveOperationException {
        var modern = AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
        var world = MapWorld1122.empty();
        var player = new Falling(modern, world);
        var stone = Blocks.STONE.getDefaultState();
        world.put(new BlockPos(2, 63, -4), stone);
        modern.setPos(2.5D, 64.0D, -3.5D);
        player.handleFalling(-0.5D, true);
        assertSame(stone, player.state);
        assertEquals(new BlockPos(2, 63, -4), player.pos);

        modern.setPos(2.5D, 64.5D, -3.5D); // over a slab: still the block it stands in
        world.put(new BlockPos(2, 64, -4), Blocks.STONE_SLAB.getDefaultState());
        player.handleFalling(-0.5D, true);
        assertEquals(new BlockPos(2, 64, -4), player.pos);
    }

    @Test
    void aFenceReachesIntoTheAirAboveIt() throws ReflectiveOperationException {
        var modern = AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
        var world = MapWorld1122.empty();
        var player = new Falling(modern, world);
        modern.setPos(2.5D, 64.5D, -3.5D);
        for (var block : new legacyconnector.v1_12_2.net.minecraft.block.Block[] {Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL, Blocks.OAK_FENCE_GATE}) {
            var state = block.getDefaultState();
            world.put(new BlockPos(2, 63, -4), state);
            player.handleFalling(-0.5D, true);
            assertSame(state, player.state);
            assertEquals(new BlockPos(2, 63, -4), player.pos);
        }
        world.put(new BlockPos(2, 63, -4), Blocks.STONE.getDefaultState());
        player.handleFalling(-0.5D, true);
        assertEquals(new BlockPos(2, 64, -4), player.pos, "another block under air is not reached");
    }

    @Test
    void aSavedSpawnDimensionIsReadBack() throws ReflectiveOperationException {
        var player = new EntityPlayerMP(AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL));
        var tag = new NBTTagCompound();
        tag.setBoolean("HasSpawnDimensionSet", true);
        tag.setInteger("SpawnDimension", -1);
        player.readEntityFromNBT(tag);
        assertTrue(player.hasSpawnDimension());
        assertEquals(-1, player.getSpawnDimension());
    }
}
