package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** What a 1.7.10 mod adds to the data watcher of one of the game's mobs goes to the clients. */
class ViewData1710Test {
    private static final class ACow extends Cow implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        ACow(Level level) {
            super(EntityType.COW, level);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static Cow cow() throws ReflectiveOperationException {
        return new ACow(BlocksLevel.of(Map.of()).withWorldData());
    }

    @Test
    void aChangeReachesTheClientsCopy() throws ReflectiveOperationException {
        Cow here = cow(), there = cow();
        var server = EntityBridge.wrap(here).getDataWatcher();
        var client = EntityBridge.wrap(there).getDataWatcher();
        server.addObject(30, 50);
        server.addObject(31, 7);
        client.addObject(30, 50);
        var kind = new ViewData1710();
        assertNull(kind.changed(here), "a value that was only added is no change");
        assertNotNull(kind.all(here));
        server.updateObject(30, 40);
        server.updateObject(31, 8);
        var news = kind.changed(here);
        assertNotNull(news);
        assertNull(kind.changed(here), "sent once");
        ViewData1710.receive(there, news);
        assertEquals(40, client.getWatchableObjectInt(30));
        assertNull(client.getWatchedObject(31), "a value the client has not added is left out");
    }

    /** 1.7.10's new value starts as changed: it goes with the next change of any other. */
    @Test
    void aValueOnlyAddedGoesWithTheNextChange() throws ReflectiveOperationException {
        Cow here = cow(), there = cow();
        var server = EntityBridge.wrap(here).getDataWatcher();
        var client = EntityBridge.wrap(there).getDataWatcher();
        for (var both : java.util.List.of(server, client)) both.addObject(30, 50);
        server.addObject(28, 9);
        client.addObject(28, 1);
        server.updateObject(30, 40);
        ViewData1710.receive(there, new ViewData1710().changed(here));
        assertEquals(9, client.getWatchableObjectInt(28));
    }

    /** Other players get everything on seeing somebody; the player itself only what is sent. */
    @Test
    void aPlayerIsSentWhatWasAddedToIt() throws ReflectiveOperationException {
        var player = org.kylebeep.legacyconnector.AServerPlayer.of(BlocksLevel.of(Map.of()).withWorldData(), net.minecraft.world.level.GameType.SURVIVAL);
        var watcher = EntityBridge.wrap(player).getDataWatcher();
        var kind = new ViewData1710();
        kind.changed(player);
        watcher.addObject(28, 9);
        assertNotNull(kind.changed(player));
        assertNull(kind.changed(player), "sent once");
    }

    @Test
    void oneWhoComesLaterGetsAllOfThem() throws ReflectiveOperationException {
        Cow here = cow(), there = cow();
        var server = EntityBridge.wrap(here).getDataWatcher();
        var client = EntityBridge.wrap(there).getDataWatcher();
        var kind = new ViewData1710();
        assertNull(kind.all(here), "nothing of a mod's on it");
        server.addObject(29, "calm");
        client.addObject(29, "calm");
        server.updateObject(29, "angry");
        kind.changed(here);
        ViewData1710.receive(there, kind.all(here));
        assertEquals("angry", client.getWatchableObjectString(29));
    }
}
