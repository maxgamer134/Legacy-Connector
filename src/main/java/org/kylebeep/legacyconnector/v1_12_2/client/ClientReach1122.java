package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.PlayerControllerMP;

/**
 * A mod lengthens the reach by putting a subclass in {@code mc.playerController} that overrides {@code getBlockReachDistance}. The modern game picks with
 * its own controller, so the override is asked from the player's range instead.
 */
public final class ClientReach1122 {
    private static final ThreadLocal<Boolean> ASKING = new ThreadLocal<>();
    private static int failures;

    private ClientReach1122() {}

    /** The client reach of a mod's controller, or {@code normal}. */
    public static double blockReach(double normal) {
        if (!Client1122.present()) return normal;
        return reach(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().playerController, normal);
    }

    static double reach(PlayerControllerMP controller, double normal) {
        if (controller == null || controller.getClass() == PlayerControllerMP.class) return normal;
        if (ASKING.get() != null) return normal; // the override's own super call asks the game for the plain reach
        ASKING.set(Boolean.TRUE);
        try {
            return controller.getBlockReachDistance();
        } catch (RuntimeException | LinkageError e) {
            if (failures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("A mod's PlayerControllerMP.getBlockReachDistance failed", e);
            return normal;
        } finally {
            ASKING.remove();
        }
    }
}
