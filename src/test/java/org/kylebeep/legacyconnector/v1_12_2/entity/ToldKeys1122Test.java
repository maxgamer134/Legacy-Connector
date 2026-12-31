package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartEmpty;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod that asks "is it my key" with == is told so when the server's value arrives. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class ToldKeys1122Test {
    private static final World NONE = null;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    static class Told extends EntityMinecartEmpty {
        static final DataParameter<Integer> OWN = EntityDataManager.createKey(Told.class, DataSerializers.VARINT);
        List<DataParameter<?>> keys;

        Told() {
            super(NONE);
            keys = new ArrayList<>();
        }

        @Override
        public void entityInit() {
            super.entityInit();
            getDataManager().register(OWN, 5);
        }

        @Override
        public void notifyDataManagerChange(DataParameter<?> key) {
            if (keys != null && OWN.equals(key)) keys.add(key);
        }
    }

    @Test
    void theKeyIsTheModsOwn() {
        var server = new Told();
        var client = new Told();
        server.getDataManager().set(Told.OWN, 9);
        client.keys.clear();
        DataSync1122.apply(client, DataSync1122.changed(server));
        assertEquals(9, client.getDataManager().get(Told.OWN));
        assertEquals(1, client.keys.size());
        assertSame(Told.OWN, client.keys.get(0));
    }
}
