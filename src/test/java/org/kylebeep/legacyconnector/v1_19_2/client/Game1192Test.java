package org.kylebeep.legacyconnector.v1_19_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** A session listener (Custom Portal API's) hears of each world it entered being left, once, and of nothing else. */
class Game1192Test {
    private static GameSession1192 session(String difficulty) {
        return new GameSession1192() {
            @Override
            public int getPlayerCount() { return 1; }

            @Override
            public boolean isRemoteServer() { return false; }

            @Override
            public String getDifficulty() { return difficulty; }

            @Override
            public String getGameMode() { return "survival"; }

            @Override
            public UUID getSessionId() { return new UUID(0, 0); }
        };
    }

    @Test
    void worldsEnteredAndLeftAreToldToTheListener() {
        List<String> heard = new ArrayList<>();
        Game1192.of(null).setSessionEventListener(new SessionEventListener1192() {
            @Override
            public void onStartGameSession(GameSession1192 s) { heard.add("start " + s.getDifficulty()); }

            @Override
            public void onLeaveGameSession(GameSession1192 s) { heard.add("leave " + s.getDifficulty()); }
        });
        Game1192.left();
        Game1192.entered(session("easy"));
        Game1192.entered(session("hard"));
        Game1192.left();
        Game1192.left();
        assertEquals(List.of("start easy", "leave easy", "start hard", "leave hard"), heard);
    }
}
