package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.ref.WeakReference;
import legacyconnector.v1_7_10.net.minecraft.item.ItemMap;
import legacyconnector.v1_7_10.net.minecraft.network.NetworkManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.WorldStateReset;
import org.kylebeep.legacyconnector.v1_6_4.bridge.Manager164;

/** Old views that hold what they stand for are no reason to keep it: a map after its world was left, a connection after it ended. */
class OldViewsFreedTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static MapItemSavedData map() {
        return MapItemSavedData.createFresh(0, 0, (byte) 0, true, false, Level.OVERWORLD);
    }

    private static Object view(MapItemSavedData map) throws ReflectiveOperationException {
        var m = ItemMap.class.getDeclaredMethod("mcc$view", int.class, MapItemSavedData.class);
        m.setAccessible(true);
        return m.invoke(null, 1, map);
    }

    private static WeakReference<Object> aMapThatWasRead() throws ReflectiveOperationException {
        var map = map();
        view(map);
        return new WeakReference<>(map);
    }

    private static WeakReference<Object> aConnectionThatWasUsed() {
        var connection = new NetworkManager();
        assertNotNull(Manager164.of(connection, null));
        return new WeakReference<>(connection);
    }

    private static void isFreed(WeakReference<Object> held) throws InterruptedException {
        long end = System.nanoTime() + 10_000_000_000L;
        while (held.get() != null && System.nanoTime() < end) {
            System.gc();
            Thread.sleep(50);
        }
        assertNull(held.get(), "still held");
    }

    @Test
    void aMapHasOneViewWhileItsWorldRuns() throws Exception {
        var map = map();
        assertSame(view(map), view(map));
    }

    @Test
    void aMapGoesWithItsWorld() throws Exception {
        var held = aMapThatWasRead();
        WorldStateReset.serverStopped();
        isFreed(held);
        held = aMapThatWasRead();
        WorldStateReset.clientLoggedOut();
        isFreed(held);
    }

    @SuppressWarnings("unchecked")
    private static java.util.Map<Object, Object> scratch(Class<?> in) throws ReflectiveOperationException {
        var f = in.getDeclaredField("SCRATCH");
        f.setAccessible(true);
        return (java.util.Map<Object, Object>) f.get(null);
    }

    /** The modern map that a mod's own map is drawn through knows the player who holds it. */
    @Test
    void whatAModsMapIsDrawnThroughGoesWithTheWorld() throws ReflectiveOperationException {
        var old = scratch(ItemMap.class);
        var newer = scratch(org.kylebeep.legacyconnector.v1_12_2.bridge.Maps1122.class);
        var data = new legacyconnector.v1_7_10.net.minecraft.world.storage.MapData("map_1");
        var data1122 = new legacyconnector.v1_12_2.net.minecraft.world.storage.MapData("map_1");
        old.put(data, map());
        newer.put(data1122, map());
        WorldStateReset.serverStopped();
        assertFalse(old.containsKey(data));
        assertFalse(newer.containsKey(data1122));
    }

    @Test
    void aConnectionHasOneManager() {
        var connection = new NetworkManager();
        var manager = Manager164.of(connection, null);
        assertSame(manager, Manager164.of(connection, null));
        assertSame(connection, manager.mcc$connection());
        assertNotSame(manager, Manager164.of(new NetworkManager(), null));
        assertNotSame(Manager164.of(NetworkManager.MCC_DUMMY, null), Manager164.of(NetworkManager.MCC_DUMMY, null));
    }

    @Test
    void anEndedConnectionIsFreed() throws Exception {
        isFreed(aConnectionThatWasUsed());
    }
}
