package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.discovery.ASMDataTable;
import legacyconnector.v1_7_10.cpw.mods.fml.common.discovery.ContainerType;
import legacyconnector.v1_7_10.cpw.mods.fml.common.discovery.ModCandidate;
import legacyconnector.v1_7_10.net.minecraft.client.multiplayer.ServerData;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.WorldRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.culling.ICamera;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.network.EnumConnectionState;
import legacyconnector.v1_7_10.net.minecraft.network.NetworkManager;
import legacyconnector.v1_7_10.net.minecraft.network.NetworkStatistics;
import legacyconnector.v1_7_10.net.minecraft.network.handshake.client.C00Handshake;
import legacyconnector.v1_7_10.net.minecraft.network.status.INetHandlerStatusClient;
import legacyconnector.v1_7_10.net.minecraft.network.status.client.C00PacketServerQuery;
import legacyconnector.v1_7_10.net.minecraft.network.status.client.C01PacketPing;
import legacyconnector.v1_7_10.net.minecraft.network.status.server.S00PacketServerInfo;
import legacyconnector.v1_7_10.net.minecraft.network.status.server.S01PacketPong;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** What members of 1.7.10 do that the shim lacked: the numbers and orders are those of the original classes. */
class PlaceholderBehaviour1710Test {
    @BeforeAll
    static void boot(@TempDir Path dir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
    }

    @Test
    void aServerEntryIsKeptAsNbt() {
        ServerData entry = new ServerData("Home", "example.invalid:25570");
        NBTTagCompound tag = entry.getNBTCompound();
        assertEquals("Home", tag.getString("name"));
        assertEquals("example.invalid:25570", tag.getString("ip"));
        assertFalse(tag.hasKey("icon"), "no icon yet");
        assertFalse(tag.hasKey("acceptTextures"), "the player is asked");
        entry.setBase64EncodedIconData("aWNvbg==");
        entry.setResourceMode(ServerData.ServerResourceMode.ENABLED);
        tag = entry.getNBTCompound();
        assertEquals("aWNvbg==", tag.getString("icon"));
        assertTrue(tag.getBoolean("acceptTextures"));
        ServerData read = ServerData.getServerDataFromNBTCompound(tag);
        assertEquals("Home", read.serverName);
        assertEquals("example.invalid:25570", read.serverIP);
        assertEquals("aWNvbg==", read.getBase64EncodedIconData());
        assertSame(ServerData.ServerResourceMode.ENABLED, read.getResourceMode());
        entry.setResourceMode(ServerData.ServerResourceMode.DISABLED);
        tag = entry.getNBTCompound();
        assertTrue(tag.hasKey("acceptTextures"));
        assertSame(ServerData.ServerResourceMode.DISABLED, ServerData.getServerDataFromNBTCompound(tag).getResourceMode());
    }

    @Test
    void packetSizesAreCountedByIdAndDirection() {
        NetworkStatistics stats = new NetworkStatistics();
        stats.func_152469_a(3, 100);
        stats.func_152469_a(3, 51);
        stats.func_152469_a(7, 500);
        stats.func_152464_b(9, 8);
        stats.func_152469_a(100, 1000); // out of range: not counted
        assertEquals(651, stats.func_152465_a());
        assertEquals(3, stats.func_152472_c());
        assertEquals(8, stats.func_152471_b());
        assertEquals(1, stats.func_152473_d());
        assertEquals("PacketStat(7){totalBytes=500, count=1, averageBytes=500.0}", stats.func_152477_e().toString());
        assertEquals("PacketStat(3){totalBytes=151, count=2, averageBytes=75.0}", stats.func_152467_f().toString());
        assertEquals("PacketStat(9){totalBytes=8, count=1, averageBytes=8.0}", stats.func_152475_g().toString());
        assertEquals("PacketStat(9){totalBytes=8, count=1, averageBytes=8.0}", stats.func_152470_h().toString());
        assertEquals("PacketStat(3){totalBytes=151, count=2, averageBytes=75.0}", stats.func_152466_a(3).toString());
        assertEquals("PacketStat(3){totalBytes=0, count=0, averageBytes=0.0}", stats.func_152468_b(3).toString());
        assertNull(stats.func_152466_a(100));
        assertNotNull(NetworkManager.STATISTICS);
    }

    /** A box counts as seen when it lies east of 0. */
    private static final class EastCamera implements ICamera {
        int asked;

        @Override
        public boolean isBoundingBoxInFrustum(AxisAlignedBB box) {
            asked++;
            return box.maxX > 0;
        }

        @Override
        public void setPosition(double x, double y, double z) {
        }
    }

    @Test
    void renderersSeenLastTimeAreAskedEverySixteenthCall() throws Exception {
        WorldRenderer[] all = new WorldRenderer[3];
        for (int i = 0; i < 3; i++) {
            all[i] = new WorldRenderer(null, new ArrayList<>(), i == 1 ? -64 : 64, 64, 0, -1);
            all[i].skipRenderPass[0] = false;
            all[i].isInitialized = true;
        }
        all[2].skipRenderPass[0] = true; // nothing to draw in either pass
        RenderGlobal global = new RenderGlobal();
        RenderGlobal.mcc$set$worldRenderers(global, all);
        RenderGlobal.mcc$set$sortedWorldRenderers(global, all);
        assertSame(all, RenderGlobal.mcc$get$worldRenderers(global), "an array a mod assigned stays, whatever its length");
        assertSame(all, RenderGlobal.mcc$get$sortedWorldRenderers(global));
        EastCamera camera = new EastCamera();
        global.clipRenderersByFrustum(camera, 1);
        assertTrue(all[0].isInFrustum);
        assertFalse(all[1].isInFrustum);
        assertFalse(all[2].isInFrustum, "a renderer without passes is not asked");
        assertEquals(2, camera.asked);
        for (int call = 1; call < 16; call++) global.clipRenderersByFrustum(camera, 1);
        assertEquals(2 + 15, camera.asked, "the hidden one every time, the seen one not");
        global.clipRenderersByFrustum(camera, 1);
        assertEquals(2 + 15 + 2, camera.asked);
        global.deleteAllDisplayLists();
        assertFalse(all[0].skipAllRenderPasses(), "deleting the lists leaves what the renderers know of their passes");
    }

    @Test
    void theEntityLineOfAnOwnRendererIsLaidOutAsTheOriginals() {
        RenderGlobal global = new RenderGlobal();
        assertEquals("E: 0/0. B: 0, I: 0", global.getDebugInfoEntities());
    }

    @Test
    void aSectionAModMadeKeepsItsLight() {
        ExtendedBlockStorage section = new ExtendedBlockStorage(64, true);
        NibbleArray sky = new NibbleArray(4096, 4), block = new NibbleArray(4096, 4);
        sky.set(1, 2, 3, 11);
        block.set(4, 5, 6, 7);
        section.setSkylightArray(sky);
        section.setBlocklightArray(block);
        assertEquals(11, section.getExtSkylightValue(1, 2, 3));
        assertEquals(7, section.getExtBlocklightValue(4, 5, 6));
        section.setExtSkylightValue(1, 2, 3, 4);
        assertEquals(4, section.getSkylightArray().get(1, 2, 3));
        assertArrayEquals(block.data, section.getBlocklightArray().data);
    }

    @Test
    void aCandidateKnowsItsModsAndItsTable() {
        ModCandidate candidate = new ModCandidate(new File("mods/some.jar"), new File("mods/some.jar"), ContainerType.JAR);
        ASMDataTable table = new ASMDataTable();
        candidate.explore(table);
        assertSame(table, ModCandidate.mcc$get$table(candidate));
        assertEquals(candidate.getContainedMods(), ModCandidate.mcc$get$mods(candidate));
    }

    /** Asks a server (a socket that answers as the status protocol says) as a mod's own ping command does. */
    @Test
    void aModAsksAServerForItsStatus() throws Exception {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            List<String> heard = new ArrayList<>();
            Thread server = new Thread(() -> answer(socket, heard), "status server of the test");
            server.setDaemon(true);
            server.start();
            NetworkManager connection = NetworkManager.provideLanClient(InetAddress.getLoopbackAddress(), socket.getLocalPort());
            List<String> told = java.util.Collections.synchronizedList(new ArrayList<>());
            connection.setNetHandler(new INetHandlerStatusClient() {
                @Override
                public void handleServerInfo(S00PacketServerInfo info) {
                    var status = info.func_149294_c();
                    told.add(status.getServerDescription().getUnformattedText() + " " + status.getPlayerCountData().getOnlinePlayerCount() + "/"
                            + status.getPlayerCountData().getMaxPlayers() + " " + status.getProtocolVersionInfo().getName());
                    connection.scheduleOutboundPacket(new C01PacketPing(4711L));
                }

                @Override
                public void handlePong(S01PacketPong pong) {
                    told.add("pong " + pong.func_149292_c());
                }

                @Override
                public void onConnectionStateTransition(EnumConnectionState from, EnumConnectionState to) {
                    told.add(from + " to " + to);
                }
            });
            connection.scheduleOutboundPacket(new C00Handshake(5, "localhost", socket.getLocalPort(), EnumConnectionState.STATUS));
            connection.scheduleOutboundPacket(new C00PacketServerQuery());
            for (int i = 0; i < 500 && told.size() < 3; i++) {
                connection.processReceivedPackets();
                Thread.sleep(10);
            }
            assertEquals(List.of("HANDSHAKING to STATUS", "A test server 3/20 1.21.1", "pong 4711"), List.copyOf(told));
            assertEquals(List.of("handshake", "status question", "ping"), heard);
        }
    }

    @Test
    void aServerThatIsNotThereIsAnError() throws Exception {
        int closed;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closed = socket.getLocalPort();
        }
        assertThrows(Exception.class, () -> NetworkManager.provideLanClient(InetAddress.getLoopbackAddress(), closed));
    }

    private static void answer(ServerSocket socket, List<String> heard) {
        try (var client = socket.accept()) {
            DataInputStream in = new DataInputStream(client.getInputStream());
            var out = client.getOutputStream();
            in.readFully(new byte[varInt(in)]);
            heard.add("handshake");
            in.readFully(new byte[varInt(in)]);
            heard.add("status question");
            byte[] json = "{\"version\":{\"name\":\"1.21.1\",\"protocol\":767},\"players\":{\"max\":20,\"online\":3},\"description\":{\"text\":\"A test server\"}}"
                    .getBytes(StandardCharsets.UTF_8);
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            varInt(body, 0);
            varInt(body, json.length);
            body.write(json);
            varInt(out, body.size());
            out.write(body.toByteArray());
            out.flush();
            byte[] ping = new byte[varInt(in)];
            in.readFully(ping);
            heard.add("ping");
            varInt(out, ping.length); // the pong is the ping: id 1 and its time
            out.write(ping);
            out.flush();
            in.read();
        } catch (IOException e) {
            heard.add(e.toString());
        }
    }

    private static int varInt(DataInputStream in) throws IOException {
        int out = 0, shift = 0, b;
        do {
            b = in.readUnsignedByte();
            out |= (b & 127) << shift;
            shift += 7;
        } while ((b & 128) != 0);
        return out;
    }

    private static void varInt(java.io.OutputStream out, int value) throws IOException {
        while ((value & ~127) != 0) {
            out.write(value & 127 | 128);
            value >>>= 7;
        }
        out.write(value);
    }
}
