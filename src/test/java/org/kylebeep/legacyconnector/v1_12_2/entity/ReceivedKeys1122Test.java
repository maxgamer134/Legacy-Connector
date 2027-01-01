package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The entity is told of a received value with its own key, not with the one read from the packet. */
class ReceivedKeys1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theKeyIsTheOneTheModHas() {
        DataParameter<Integer> own = DataSerializers.VARINT.createKey(20);
        var data = new EntityDataManager(null);
        data.register(own, 1);
        assertNotSame(own, DataSerializers.VARINT.createKey(20));
        assertSame(own, data.mcc$registered(DataSerializers.VARINT.createKey(20)));
        var unknown = DataSerializers.VARINT.createKey(21);
        assertSame(unknown, data.mcc$registered(unknown));
    }
}
