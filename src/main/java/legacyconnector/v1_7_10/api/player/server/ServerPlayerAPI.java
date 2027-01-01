package legacyconnector.v1_7_10.api.player.server;

import java.util.Set;
import org.kylebeep.legacyconnector.v1_6_4.bridge.PlayerHooks;

/**
 * Player API 1.7.10 (server side), whose coremod cannot patch the modern player: add-ons register a {@link ServerPlayerBase} class under an id and each player
 * gets an object of it. The callbacks run through {@link PlayerHooks}, as those of the older API of 1.0 to 1.4.7 do.
 */
public final class ServerPlayerAPI {
    final legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP player;

    /** For the layer: the API object of one player, which the bases are constructed with. */
    public ServerPlayerAPI(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP player) {
        this.player = player;
    }

    public static void register(String id, Class<?> baseClass) {
        PlayerHooks.register(PlayerHooks.Side.SERVER, id, baseClass);
    }

    public static boolean unregister(String id) {
        return PlayerHooks.unregister(PlayerHooks.Side.SERVER, id);
    }

    public static Set<String> getRegisteredIds() {
        return PlayerHooks.ids(PlayerHooks.Side.SERVER);
    }
}
