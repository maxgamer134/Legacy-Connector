package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's server packets hand themselves to the handler they are given: a mod that wraps one in a packet of its own (LittleTiles' tile updates) lets it do so. */
class PacketsReachHandler1122Test {
    /** Names of 1.8 that 1.12.2 no longer had; the first and the third extend a packet of 1.12.2. */
    private static final List<String> OLDER = List.of("S21PacketChunkData", "S26PacketMapChunkBulk", "S3DPacketDisplayScoreboard", "S46PacketSetCompressionLevel");
    /** Where the handler's method is not named after the packet (the original's processPacket). */
    private static final Map<String, String> NAMED = Map.of("SPacketUnloadChunk", "processChunkUnload", "SPacketEntity", "handleEntityMovement",
            "SPacketResourcePackSend", "handleResourcePack");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    @SuppressWarnings("unchecked")
    void everyPacketCallsItsMethod() throws Exception {
        var url = SPacketUpdateTileEntity.class.getResource("SPacketUpdateTileEntity.class");
        List<String> names;
        try (var files = Files.list(Path.of(url.toURI()).getParent())) {
            names = files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".class") && !n.contains("$")).map(n -> n.substring(0, n.length() - 6)).sorted().toList();
        }
        var wrong = new ArrayList<String>();
        int asked = 0;
        for (String name : names) {
            if (OLDER.contains(name)) continue;
            var type = Class.forName(SPacketUpdateTileEntity.class.getPackageName() + "." + name);
            if (!Packet.class.isAssignableFrom(type) || Modifier.isAbstract(type.getModifiers())) continue;
            var packet = (Packet<INetHandlerPlayClient>) Allocated.of(type);
            var calls = new ArrayList<String>();
            packet.processPacket((INetHandlerPlayClient) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {INetHandlerPlayClient.class}, (proxy, method, args) -> {
                calls.add(method.getName() + (args.length == 1 && args[0] == packet ? "" : " with something else"));
                return null;
            }));
            asked++;
            var expected = List.of(NAMED.getOrDefault(name, "handle" + name.substring("SPacket".length())));
            if (!calls.equals(expected)) wrong.add(name + " " + calls);
        }
        assertEquals(List.of(), wrong);
        assertTrue(asked > 60, asked + " packets");
    }
}
