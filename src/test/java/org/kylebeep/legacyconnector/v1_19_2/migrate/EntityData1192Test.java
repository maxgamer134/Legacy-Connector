package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData.DataItem;
import net.minecraft.network.syncher.SynchedEntityData.DataValue;
import net.minecraft.world.entity.Pose;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The entity data packet as 1.19.2 and older handed it to a mod: items, and the packet's own list. */
class EntityData1192Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static ClientboundSetEntityDataPacket packet() {
        List<DataValue<?>> values = new ArrayList<>();
        values.add(new DataValue<>(1, EntityDataSerializers.INT, 300));
        values.add(new DataValue<>(6, EntityDataSerializers.POSE, Pose.CROUCHING));
        values.add(new DataValue<>(9, EntityDataSerializers.FLOAT, 20.0F));
        return new ClientboundSetEntityDataPacket(7, values);
    }

    @Test
    void theItemsNameTheValues() {
        List<DataItem<?>> items = EntityData1192.unpackedData(packet());
        assertEquals(3, items.size());
        assertEquals(new EntityDataAccessor<>(6, EntityDataSerializers.POSE), items.get(1).getAccessor());
        assertEquals(EntityDataSerializers.POSE, items.get(1).getAccessor().serializer());
        assertEquals(Pose.CROUCHING, items.get(1).getValue());
    }

    @Test
    void whatAModTakesOutLeavesThePacket() {
        ClientboundSetEntityDataPacket packet = packet();
        EntityData1192.unpackedData(packet).removeIf(i -> i.getAccessor().serializer().equals(EntityDataSerializers.POSE));
        assertEquals(List.of(1, 9), packet.packedItems().stream().map(DataValue::id).toList());
    }

    @Test
    void whatAModPutsInIsAValueInThePacket() {
        ClientboundSetEntityDataPacket packet = packet();
        List<DataItem<?>> items = EntityData1192.unpackedData(packet);
        items.set(0, new DataItem<>(new EntityDataAccessor<>(1, EntityDataSerializers.INT), 5));
        items.add(new DataItem<>(new EntityDataAccessor<>(2, EntityDataSerializers.BOOLEAN), true));
        assertEquals(4, packet.packedItems().size());
        assertEquals(5, packet.packedItems().get(0).value());
        assertEquals(new DataValue<>(2, EntityDataSerializers.BOOLEAN, true), packet.packedItems().get(3));
    }
}
