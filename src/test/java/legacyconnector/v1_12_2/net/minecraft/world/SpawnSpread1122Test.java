package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.border.WorldBorder;
import legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Where a provider puts a new player: somewhere around the spawn point, except in adventure mode or where the border leaves no room. */
class SpawnSpread1122Test {
    private static final BlockPos SPAWN = new BlockPos(100, 64, 100);

    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    public static class Info extends WorldInfo {
        GameType type;

        @Override
        public GameType getGameType() {
            return type;
        }
    }

    public static class Border extends WorldBorder {
        double room;

        @Override
        public double getClosestDistance(double x, double z) {
            return room;
        }
    }

    public static class Spawn extends WorldServer {
        Info info;
        Border border;

        private Spawn() {
            super((net.minecraft.world.level.LevelAccessor) null);
        }

        @Override
        public BlockPos getSpawnPoint() {
            return SPAWN;
        }

        @Override
        public WorldInfo getWorldInfo() {
            return info;
        }

        @Override
        public WorldBorder getWorldBorder() {
            return border;
        }

        @Override
        public MinecraftServer getMinecraftServer() {
            return null;
        }

        @Override
        public BlockPos getTopSolidOrLiquidBlock(BlockPos pos) {
            return pos.up(6);
        }
    }

    public static class Type extends WorldType {
        public Type() {
            super("lcspread");
        }

        @Override
        public int getSpawnFuzz(WorldServer world, MinecraftServer server) {
            return 20;
        }
    }

    private static BlockPos point(GameType type, double room) throws Exception {
        var world = Allocated.of(Spawn.class);
        world.info = Allocated.of(Info.class);
        world.info.type = type;
        world.border = Allocated.of(Border.class);
        world.border.room = room;
        Allocated.set(world, World.class, "rand", new Random(3));
        var provider = new WorldProviderSurface();
        provider.world = world;
        Allocated.set(provider, WorldProvider.class, "terrainType", Allocated.of(Type.class));
        return provider.getRandomizedSpawnPoint();
    }

    private static BlockPos spread(int fuzz) {
        var random = new Random(3);
        return new BlockPos(100 + random.nextInt(fuzz) - fuzz / 2, 70, 100 + random.nextInt(fuzz) - fuzz / 2);
    }

    @Test
    void adventurePlayersAreNotSpread() throws Exception {
        assertSame(SPAWN, point(GameType.ADVENTURE, 1000.0));
    }

    @Test
    void othersAreSpreadAsFarAsTheBorderAllows() throws Exception {
        assertEquals(spread(20), point(GameType.SURVIVAL, 1000.0));
        assertEquals(spread(5), point(GameType.SURVIVAL, 5.9), "the border is near");
        assertSame(SPAWN, point(GameType.SURVIVAL, 0.5), "no room at all");
    }
}
