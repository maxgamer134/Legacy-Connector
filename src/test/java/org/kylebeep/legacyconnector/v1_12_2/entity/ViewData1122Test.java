package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityCow;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** What a 1.12.2 mod adds to the data manager of one of the game's mobs goes to the clients. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class ViewData1122Test {
    private static legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> key;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        assertNotNull(EntityBridge1122.wrap(cow())); // the cow's own keys come first
        key = EntityDataManager.createKey(EntityCow.class, DataSerializers.VARINT);
    }

    private static Entity cow() throws ReflectiveOperationException {
        return EntityType.COW.create(BlocksLevel.of(Map.of()).withWorldData());
    }

    @Test
    void aChangeReachesTheClientsCopy() throws ReflectiveOperationException {
        var server = EntityBridge1122.wrap(cow());
        var client = EntityBridge1122.wrap(cow());
        assertFalse(server.getDataManager().mcc$foreign());
        server.getDataManager().register(key, 5);
        client.getDataManager().register(key, 5);
        assertTrue(server.getDataManager().mcc$foreign());
        assertNull(DataSync1122.changed(server), "a value that was only added is no change");
        server.getDataManager().set(key, 9);
        assertTrue(org.kylebeep.legacyconnector.core.ForeignDataPeek.waits(server.mcc$entity), "the tick's end has it to send");
        var news = DataSync1122.changed(server);
        assertNotNull(news);
        DataSync1122.apply(client, news);
        assertEquals(9, client.getDataManager().get(key));
    }

    /** The original tells the entity of each value it takes over. */
    @Test
    void theEntityHearsOfEachValueTakenOver() throws ReflectiveOperationException {
        var heard = new java.util.ArrayList<Object>();
        var old = EntityBridge1122.wrap(cow());
        var next = new EntityCow((legacyconnector.v1_12_2.net.minecraft.world.World) null) {
            @Override
            public void notifyDataManagerChange(legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<?> changed) {
                heard.add(changed);
            }
        };
        old.getDataManager().register(key, 5);
        next.getDataManager().register(key, 5);
        old.getDataManager().set(key, 9);
        heard.clear();
        next.getDataManager().setEntryValues(old.getDataManager().getAll());
        assertTrue(heard.contains(key));
        assertEquals(9, next.getDataManager().get(key));
    }

    @Test
    void theNextPlayerKeepsTheValues() throws ReflectiveOperationException {
        var before = cow();
        var now = cow();
        EntityBridge1122.wrap(before).getDataManager().register(key, 5);
        EntityBridge1122.wrap(now).getDataManager().register(key, 5);
        EntityBridge1122.wrap(before).getDataManager().set(key, 9);
        MixedViews1122.takeOver(before, now);
        assertEquals(9, EntityBridge1122.wrap(now).getDataManager().get(key));
    }
}
