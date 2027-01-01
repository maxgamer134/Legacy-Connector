package legacyconnector.v1_7_10.api.player.client;

import org.kylebeep.legacyconnector.v1_6_4.bridge.PlayerHooks;

/** What Player API (1.7.10) adds to the client player class: the layer's player implements it. */
public interface IClientPlayerAPI {
    default ClientPlayerBase getClientPlayerBase(String id) {
        return (ClientPlayerBase) PlayerHooks.base(PlayerHooks.Side.CLIENT, (legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP) this, id);
    }
}
