package legacyconnector.v1_12_2.net.minecraft.client.network;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.authlib.GameProfile;
import java.lang.ref.WeakReference;
import java.util.UUID;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The view of a player list entry goes with the entry, and is the same one until then. */
class PlayerInfoViews1122Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void theViewOfAPlayerWhoLeftIsLetGo() throws InterruptedException {
        PlayerInfo stays = new PlayerInfo(new GameProfile(new UUID(1, 1), "stays"), false);
        NetworkPlayerInfo view = NetworkPlayerInfo.mcc$of(stays);
        WeakReference<PlayerInfo> left = entry();
        for (int i = 0; i < 50 && left.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
            NetworkPlayerInfo.mcc$of(stays); // the map sweeps on use
        }
        assertNull(left.get());
        assertSame(view, NetworkPlayerInfo.mcc$of(stays), "a cape a mod gave it stays");
        assertSame(stays, view.mcc$modern());
    }

    private static WeakReference<PlayerInfo> entry() {
        PlayerInfo info = new PlayerInfo(new GameProfile(new UUID(2, 2), "leaves"), false);
        assertSame(info, NetworkPlayerInfo.mcc$of(info).mcc$modern());
        return new WeakReference<>(info);
    }
}
