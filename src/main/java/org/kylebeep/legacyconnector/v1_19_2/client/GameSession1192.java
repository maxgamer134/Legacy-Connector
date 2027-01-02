package org.kylebeep.legacyconnector.v1_19_2.client;

import java.util.UUID;

/** {@code com.mojang.bridge.game.GameSession} (gone with the bridge library in 1.19.3): what a {@link SessionEventListener1192} is told about the world. */
public interface GameSession1192 {
    int getPlayerCount();

    boolean isRemoteServer();

    String getDifficulty();

    String getGameMode();

    UUID getSessionId();
}
