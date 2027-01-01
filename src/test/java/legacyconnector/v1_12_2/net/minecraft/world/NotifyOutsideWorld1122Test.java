package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMap;
import legacyconnector.v1_12_2.net.minecraft.server.management.PlayerChunkMapEntry;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * 1.12.2 noted a changed block in a list of its chunk, at any height; a chunk holder of today indexes its sections with it and throws. A structure
 * generator that reported a block below the world stopped there, and what it was about to place was lost. The modern level here is -64..320.
 */
class NotifyOutsideWorld1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    private static final int[] OUTSIDE = {-100, -65, 320, 1000}, INSIDE = {-64, 70, 319};

    private static BlocksLevel level() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer();
        level.writes = true; // block entities are answered from a map, which is empty
        level.tiles = new java.util.HashMap<>();
        return level;
    }

    private static List<net.minecraft.core.BlockPos> inside() {
        var out = new ArrayList<net.minecraft.core.BlockPos>();
        for (int y : INSIDE) out.add(new net.minecraft.core.BlockPos(3, y, -5));
        return out;
    }

    @Test
    void aNotificationOutsideTheWorldReachesTheListenersOnly() throws ReflectiveOperationException {
        var level = level();
        var world = WorldBridge1122.wrap((LevelAccessor) level);
        var heard = new ArrayList<Integer>();
        world.addEventListener((IWorldEventListener) Proxy.newProxyInstance(IWorldEventListener.class.getClassLoader(), new Class<?>[] {IWorldEventListener.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("notifyBlockUpdate")) heard.add(((BlockPos) args[1]).getY());
                    return switch (method.getName()) {
                        case "equals" -> proxy == args[0];
                        case "hashCode" -> 0;
                        default -> null;
                    };
                }));
        var state = legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState();
        for (int y : OUTSIDE) world.notifyBlockUpdate(new BlockPos(3, y, -5), state, state, 3);
        assertEquals(List.of(), level.told);
        for (int y : INSIDE) world.notifyBlockUpdate(new BlockPos(3, y, -5), state, state, 3);
        assertEquals(inside(), level.told);
        assertEquals(List.of(-100, -65, 320, 1000, -64, 70, 319), heard);
    }

    @Test
    void theChunkMapMarksNothingOutsideTheWorld() throws ReflectiveOperationException {
        var level = level();
        var map = new PlayerChunkMap(level);
        for (int y : OUTSIDE) map.markBlockForUpdate(new BlockPos(3, y, -5));
        assertEquals(List.of(), level.told);
        for (int y : INSIDE) map.markBlockForUpdate(new BlockPos(3, y, -5));
        assertEquals(inside(), level.told);

        level.told.clear();
        var entry = new PlayerChunkMapEntry(map, 0, -1);
        for (int y : OUTSIDE) entry.blockChanged(3, y, 11);
        assertEquals(List.of(), level.told);
        for (int y : INSIDE) entry.blockChanged(3, y, 11);
        assertEquals(inside(), level.told);
    }
}
