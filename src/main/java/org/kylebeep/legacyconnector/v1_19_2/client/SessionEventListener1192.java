package org.kylebeep.legacyconnector.v1_19_2.client;

/** {@code com.mojang.bridge.launcher.SessionEventListener}: told when the client enters and leaves a world ({@link Game1192#setSessionEventListener}). */
public interface SessionEventListener1192 {
    default void onStartGameSession(GameSession1192 session) {}

    default void onLeaveGameSession(GameSession1192 session) {}
}
