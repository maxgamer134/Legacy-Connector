package org.kylebeep.legacyconnector.v1_7_10.bridge;

import io.netty.buffer.Unpooled;
import java.io.IOException;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_7_10.net.minecraft.network.play.server.S34PacketMaps;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.storage.MapData;

/**
 * {@code S34PacketMaps} of a mod's own map ({@code ItemMap} subclass with 1.7.10's {@code map_<damage>} data). The modern map packet would write into the
 * vanilla map of the same number, so the legacy packet travels as it was and is applied to the client's legacy data, as {@code handleMaps} did.
 */
public final class Maps1710 {
    /** The layer's channel for the packet. */
    public static final String CHANNEL = "mcc|map1710";

    private Maps1710() {}

    public static byte[] write(S34PacketMaps packet) {
        var out = new PacketBuffer(Unpooled.buffer());
        try {
            packet.writePacketData(out);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        byte[] bytes = new byte[out.readableBytes()];
        out.readBytes(bytes);
        return bytes;
    }

    static void receive(String channel, byte[] data, Side side, Object netHandler) {
        if (side == Side.CLIENT) Client.receive(data);
    }

    /** Apart, so that a dedicated server never loads client classes. */
    private static final class Client {
        static void receive(byte[] data) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level != null) apply(data, World.mcc$wrap(level));
        }
    }

    /** Updates (or makes) the client's data of the map the packet names. */
    static MapData apply(byte[] data, World world) {
        var packet = new S34PacketMaps();
        try {
            packet.readPacketData(new PacketBuffer(Unpooled.wrappedBuffer(data)));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        String name = "map_" + packet.getMapId();
        // of the mods' own only: the game may have another map of that number
        MapData map = World.mcc$get$mapStorage(world).loadData(MapData.class, name) instanceof MapData known ? known : null;
        if (map == null) world.setItemData(name, map = new MapData(name));
        map.updateMPMapData(packet.getData());
        return map;
    }
}
