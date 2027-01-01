package legacyconnector.v1_7_10.net.minecraft.client.multiplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** The old server list over {@code servers.dat}: it reads and writes name, address, icon and the resource pack choice. */
class ServerListFile1710Test {
    @TempDir
    Path folder;

    private RunningGame game;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void start() throws Exception {
        game = new RunningGame();
        Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "gameDirectory", folder.toFile());
        var list = new ListTag();
        var first = new CompoundTag();
        first.putString("name", "first");
        first.putString("ip", "one.invalid");
        first.putString("icon", "aWNvbg==");
        first.putBoolean("acceptTextures", true);
        list.add(first);
        var second = new CompoundTag();
        second.putString("name", "second");
        second.putString("ip", "two.invalid");
        list.add(second);
        var hidden = new CompoundTag();
        hidden.putString("name", "direct");
        hidden.putString("ip", "three.invalid");
        hidden.putBoolean("hidden", true);
        list.add(hidden);
        var root = new CompoundTag();
        root.put("servers", list);
        NbtIo.write(root, folder.resolve("servers.dat"));
    }

    @AfterEach
    void stop() throws Exception {
        game.close();
    }

    private static ServerList open() {
        return new ServerList((Minecraft) null);
    }

    private ListTag written() throws Exception {
        return NbtIo.read(folder.resolve("servers.dat")).getList("servers", Tag.TAG_COMPOUND);
    }

    /** The third entry is the modern game's hidden one (direct connect): no old list showed such a thing. */
    @Test
    void theEntriesAreCountedAndRead() {
        ServerList list = open();
        assertEquals(2, list.countServers());
        assertEquals("first", list.getServerData(0).serverName);
        assertEquals("two.invalid", list.getServerData(1).serverIP);
    }

    /** ServerData.getServerDataFromNBTCompound also reads the icon and "acceptTextures". */
    @Test
    void theIconAndThePackChoiceAreRead() {
        ServerData first = open().getServerData(0);
        assertEquals("aWNvbg==", first.getBase64EncodedIconData());
        assertEquals(ServerData.ServerResourceMode.ENABLED, first.getResourceMode());
    }

    @Test
    void savingKeepsTheIconThePackChoiceAndTheHiddenEntry() throws Exception {
        open().saveServerList();
        ListTag list = written();
        assertEquals(3, list.size());
        assertEquals("aWNvbg==", list.getCompound(0).getString("icon"));
        assertTrue(list.getCompound(0).getBoolean("acceptTextures"));
        assertFalse(list.getCompound(1).contains("acceptTextures"), "still to be asked");
        assertTrue(list.getCompound(2).getBoolean("hidden"));
    }

    /** The old swapServers saved the list. */
    @Test
    void swappingIsSaved() {
        open().swapServers(0, 1);
        assertEquals("second", open().getServerData(0).serverName);
    }

    @Test
    void onlyTheLanEntrySaysItIsOne() {
        assertTrue(new ServerData("a", "b", true).isLanServer());
        assertFalse(new ServerData("a", "b", false).isLanServer());
        assertFalse(new ServerData("a", "b").isLanServer());
    }
}
