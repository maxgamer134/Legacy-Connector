package legacyconnector.v1_12_2.net.minecraft.server;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.WorldData;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.Allocated;

/** A running server for one test: a game server made without its constructor, put where the game keeps the current one until closed. */
public final class FakeRunningServer1122 implements AutoCloseable {
    public final DedicatedServer server;
    private final Object before;

    public GameType gameType = GameType.SURVIVAL;
    public Difficulty difficulty = Difficulty.NORMAL;
    public WorldOptions options = new WorldOptions(1L, true, false);

    public FakeRunningServer1122() throws ReflectiveOperationException {
        server = Allocated.of(DedicatedServer.class);
        set("levels", new LinkedHashMap<>());
        set("worldData", Proxy.newProxyInstance(FakeRunningServer1122.class.getClassLoader(), new Class<?>[] {WorldData.class}, (p, m, a) -> switch (m.getName()) {
            case "getGameType" -> gameType;
            case "getDifficulty" -> difficulty;
            case "worldGenOptions" -> options;
            default -> throw new UnsupportedOperationException(m.getName());
        }));
        var current = ServerLifecycleHooks.class.getDeclaredField("currentServer");
        current.setAccessible(true);
        before = current.get(null);
        current.set(null, server);
    }

    public void set(String field, Object value) throws ReflectiveOperationException {
        Allocated.set(server, net.minecraft.server.MinecraftServer.class, field, value);
    }

    /** The world folder of the server. */
    public void worldFolder(Path folder) throws ReflectiveOperationException {
        var access = Allocated.of(LevelStorageSource.LevelStorageAccess.class);
        Allocated.set(access, LevelStorageSource.LevelStorageAccess.class, "levelDirectory", new LevelStorageSource.LevelDirectory(folder));
        Allocated.set(access, LevelStorageSource.LevelStorageAccess.class, "resources", new HashMap<>());
        set("storageSource", access);
    }

    @Override
    public void close() throws ReflectiveOperationException {
        var current = ServerLifecycleHooks.class.getDeclaredField("currentServer");
        current.setAccessible(true);
        current.set(null, before);
    }
}
