package legacyconnector.v1_12_2.com.mojang.realmsclient.client;

import java.io.IOException;
import legacyconnector.v1_12_2.com.mojang.realmsclient.dto.RealmsServerList;
import legacyconnector.v1_12_2.com.mojang.realmsclient.exception.RealmsServiceException;

/** Questions to the Realms service, asked through the game's own Realms client with the player's session. */
public class RealmsClient {
    private final com.mojang.realmsclient.client.RealmsClient modern;

    private RealmsClient(com.mojang.realmsclient.client.RealmsClient modern) {
        this.modern = modern;
    }

    /** Null without a signed in player. */
    public static RealmsClient createRealmsClient() {
        var user = net.minecraft.client.Minecraft.getInstance().getUser();
        if (user.getName() == null || user.getSessionId() == null) return null;
        return new RealmsClient(com.mojang.realmsclient.client.RealmsClient.getOrCreate());
    }

    /** The player's Realms; asks the service and waits for the answer, as in 1.12.2. */
    public RealmsServerList listWorlds() throws RealmsServiceException, IOException {
        try {
            return RealmsServerList.mcc$of(modern.listRealms());
        } catch (com.mojang.realmsclient.exception.RealmsServiceException e) {
            throw RealmsServiceException.mcc$of(e);
        }
    }
}
