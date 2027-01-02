package org.kylebeep.legacyconnector.v1_19_2.client;

import java.util.Locale;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.WorldVersion;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Minecraft 1.19.2's {@code net.minecraft.client.Game} ({@code Minecraft.getGame()}), removed in 1.19.3 with the {@code com.mojang.bridge} interfaces: it
 * answered the running game's version ({@code forward/1.19.2/mc-classes.tsv} maps the class here, {@code mc-calls.tsv} the getter).
 */
public final class Game1192 {
    private static final Game1192 INSTANCE = new Game1192();

    private Game1192() {}

    private static SessionEventListener1192 listener;
    /** The session the listener was told had begun; null outside a world. */
    private static GameSession1192 session;
    private static boolean hooked;

    /** {@code Game.setSessionEventListener(listener)}: the one listener, told about every world entered and left from now on. */
    public void setSessionEventListener(SessionEventListener1192 listener) {
        Game1192.listener = listener;
        if (!hooked) {
            hooked = true;
            NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> entered(current()));
            NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> left());
        }
    }

    static void entered(GameSession1192 next) {
        left();
        session = next;
        if (listener != null) listener.onStartGameSession(next);
    }

    /** NeoForge also says "logging out" when a world is cleared without one having been joined, which ends nothing. */
    static void left() {
        GameSession1192 ended = session;
        session = null;
        if (ended != null && listener != null) listener.onLeaveGameSession(ended);
    }

    private static GameSession1192 current() {
        Minecraft minecraft = Minecraft.getInstance();
        UUID id = UUID.randomUUID();
        return new GameSession1192() {
            @Override
            public int getPlayerCount() {
                var connection = minecraft.getConnection();
                return connection == null ? 0 : connection.getOnlinePlayers().size();
            }

            @Override
            public boolean isRemoteServer() {
                return !minecraft.isLocalServer();
            }

            @Override
            public String getDifficulty() {
                return minecraft.level == null ? "" : minecraft.level.getDifficulty().getKey();
            }

            @Override
            public String getGameMode() {
                return minecraft.gameMode == null ? "" : minecraft.gameMode.getPlayerMode().getName().toLowerCase(Locale.ROOT);
            }

            @Override
            public UUID getSessionId() {
                return id;
            }
        };
    }

    /** {@code Minecraft.getGame()}. */
    public static Game1192 of(Minecraft minecraft) {
        return INSTANCE;
    }

    /** {@code Game.getVersion()}: a {@code com.mojang.bridge.game.GameVersion}, now {@link WorldVersion}. */
    public WorldVersion getVersion() {
        return SharedConstants.getCurrentVersion();
    }
}
