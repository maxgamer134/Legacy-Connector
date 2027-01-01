package legacyconnector.v1_7_10.api.player.client;

import java.util.Set;
import org.kylebeep.legacyconnector.v1_6_4.bridge.PlayerHooks;

/**
 * Player API 1.7.10 (client side), whose coremod cannot patch the modern player: add-ons register a {@link ClientPlayerBase} class under an id and each player
 * gets an object of it. The callbacks run through {@link PlayerHooks}, as those of the older API of 1.0 to 1.4.7 do.
 */
public final class ClientPlayerAPI {
    final legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP player;

    /** For the layer: the API object of one player, which the bases are constructed with. */
    public ClientPlayerAPI(legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP player) {
        this.player = player;
    }

    public static void register(String id, Class<?> baseClass) {
        PlayerHooks.register(PlayerHooks.Side.CLIENT, id, baseClass);
    }

    public static boolean unregister(String id) {
        return PlayerHooks.unregister(PlayerHooks.Side.CLIENT, id);
    }

    public static Set<String> getRegisteredIds() {
        return PlayerHooks.ids(PlayerHooks.Side.CLIENT);
    }
}
