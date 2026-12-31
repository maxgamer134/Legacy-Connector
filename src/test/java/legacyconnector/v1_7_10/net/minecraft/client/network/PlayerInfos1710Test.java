package legacyconnector.v1_7_10.net.minecraft.client.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiPlayerInfo;
import org.junit.jupiter.api.Test;

/** The client's list of players and the same entries by name: mods look a ping up by name and replace entries by their own. */
class PlayerInfos1710Test {
    @Test
    void disconnectDetachesCustomEntriesBeforeTheNextConnection() throws Exception {
        var field = NetHandlerPlayClient.class.getDeclaredField("players");
        field.setAccessible(true);
        var old = (NetHandlerPlayClient.PlayerInfos) field.get(null);
        old.update(Map.of("Anna", 20));
        NetHandlerPlayClient.mcc$connectionClosed();
        var next = (NetHandlerPlayClient.PlayerInfos) field.get(null);
        assertTrue(next.map.isEmpty());
        assertTrue(next.list.isEmpty());
        assertEquals(1, old.list.size());
    }

    @Test
    void anEntryIsFoundByNameAndKeepsItsPing() {
        var players = new NetHandlerPlayClient.PlayerInfos();
        players.update(Map.of("Anna", 20));
        GuiPlayerInfo anna = players.map.get("Anna");
        assertSame(anna, players.list.get(0));
        players.update(Map.of("Anna", 70));
        assertSame(anna, players.map.get("Anna"));
        assertEquals(70, anna.responseTime);
    }

    @Test
    void aModsOwnEntryStaysUntilThePlayerLeaves() {
        var players = new NetHandlerPlayClient.PlayerInfos();
        players.update(Map.of("Anna", 20));
        players.list.remove(players.map.remove("Anna"));
        var own = new GuiPlayerInfo("Anna");
        players.map.put("Anna", own);
        players.list.add(own);
        players.update(Map.of("Anna", 30));
        assertEquals(List.of(own), players.list);
        assertEquals(30, own.responseTime);
        players.update(Map.of());
        assertTrue(players.list.isEmpty());
        assertTrue(players.map.isEmpty());
    }
}
