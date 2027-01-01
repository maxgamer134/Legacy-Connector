package org.kylebeep.legacyconnector.v1_20_1;

/**
 * While a hosted mod's handler of the event that makes registries runs (Forge 36's {@code RegistryEvent.NewRegistry}, NeoForge's {@code NewRegistryEvent}).
 * It comes before any registration, and a mod may use the game there: one that makes its brews in it asks for the colour of their effects. Another hosted
 * mod's hook in that code then reads an entry of its own. On its own Minecraft version that hook never ran so early, so the entry is made when it is read
 * ({@code EarlyHolder1201}) and registered later as usual.
 */
public final class MakingRegistries1201 {
    private static final ThreadLocal<Boolean> NOW = new ThreadLocal<>();

    private MakingRegistries1201() {}

    public static boolean now() {
        return NOW.get() != null;
    }

    public static void during(Runnable handler) {
        if (now()) {
            handler.run();
            return;
        }
        NOW.set(true);
        try {
            handler.run();
        } finally {
            NOW.remove();
        }
    }
}
