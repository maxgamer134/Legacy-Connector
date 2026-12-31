package legacyconnector.v1_12_2.com.mojang.realmsclient.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * 1.12.2's Realms parser: {@code players} is the invited list, accepted ones first and then by name without case, and an empty list when the
 * answer has none; {@code minigameImage} is the string of that name, null when absent.
 */
class RealmsServerFields1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static String player(String name, boolean accepted, int id) {
        return "{\"name\":\"" + name + "\",\"uuid\":\"0000000000000000000000000000000" + id + "\",\"accepted\":" + accepted + "}";
    }

    @Test
    void playersAreSortedAndTheMinigameImageIsRead() {
        var json = "{\"id\":5,\"minigameImage\":\"aW1hZ2U=\",\"players\":[" + player("carol", false, 1) + "," + player("bob", true, 2) + ","
                + player("Alice", true, 3) + "]}";
        var server = RealmsServer.parse(JsonParser.parseString(json).getAsJsonObject());
        assertEquals("aW1hZ2U=", server.minigameImage);
        assertEquals(3, server.players.size());
        assertEquals("Alice", server.players.get(0).getName());
        assertEquals("bob", server.players.get(1).getName());
        assertEquals("carol", server.players.get(2).getName());
    }

    @Test
    void withoutThemThereIsAnEmptyListAndNoImage() {
        var server = RealmsServer.parse(JsonParser.parseString("{\"id\":5}").getAsJsonObject());
        assertNull(server.minigameImage);
        assertNotNull(server.players);
        assertTrue(server.players.isEmpty());
    }
}
