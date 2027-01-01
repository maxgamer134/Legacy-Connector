package legacyconnector.v1_7_10.api.player.server;

import org.kylebeep.legacyconnector.v1_6_4.bridge.PlayerHooks;

/** What Player API (1.7.10) adds to the server player class: the layer's player implements it. */
public interface IServerPlayerAPI {
    default ServerPlayerBase getServerPlayerBase(String id) {
        return (ServerPlayerBase) PlayerHooks.base(PlayerHooks.Side.SERVER, (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) this, id);
    }
}
