package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.netty.buffer.Unpooled;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketMaps;
import legacyconnector.v1_12_2.net.minecraft.world.storage.MapData;
import legacyconnector.v1_12_2.net.minecraft.world.storage.MapDecoration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.OwnMaps1122;

/** A mod's map item makes the packet of its own map data (it was always null, so the client never had a picture to draw). */
class OwnMaps1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    @Test
    void theMapsOwnDataReachesTheClient() throws Exception {
        var item = new OwnMaps1122();
        var stack = new ItemStack(item, 1, 7);
        legacyconnector.v1_12_2.net.minecraft.world.storage.MapData.mcc$set$scale(item.data, (byte) 4);
        item.data.colors[5 + 9 * 128] = 42;
        item.data.mapDecorations.put("x", new MapDecoration(MapDecoration.Type.TARGET_X, (byte) 10, (byte) -20, (byte) 8));
        assertNull(item.createMapDataPacket(stack, null, null), "nobody holds it yet");
        item.data.getMapInfo(null);

        MapData client = roundTrip(assertInstanceOf(SPacketMaps.class, item.createMapDataPacket(stack, null, null)), 7);
        assertArrayEquals(item.data.colors, client.colors);
        assertEquals(4, legacyconnector.v1_12_2.net.minecraft.world.storage.MapData.mcc$get$scale(client));
        assertEquals(item.data.mapDecorations.get("x"), client.mapDecorations.get("icon-0"));

        item.data.colors[100 + 50 * 128] = 13;
        item.data.updateMapData(100, 50);
        client = roundTrip(assertInstanceOf(SPacketMaps.class, item.createMapDataPacket(stack, null, null)), 7);
        assertEquals(13, client.colors[100 + 50 * 128]);
        assertEquals(0, client.colors[5 + 9 * 128], "only what changed is sent");
    }

    private static MapData roundTrip(SPacketMaps packet, int id) throws Exception {
        var buf = new PacketBuffer(Unpooled.buffer());
        packet.writePacketData(buf);
        var read = new SPacketMaps();
        read.readPacketData(buf);
        assertEquals(0, buf.readableBytes());
        assertEquals(id, read.getMapId());
        var client = new MapData("client");
        read.setMapdataTo(client);
        return client;
    }
}
