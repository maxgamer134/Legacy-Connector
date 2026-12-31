package legacyconnector.v1_7_10.net.minecraftforge.common.util;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.world.WorldServer;
import net.minecraft.server.level.ServerLevel;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** Forge's cache of fake players, backed by NeoForge's. */
public class FakePlayerFactory {
    private static final GameProfile MINECRAFT = new GameProfile(UUID.fromString("41C82C87-7AfB-4024-BA57-13D2C99CAE77"), "[Minecraft]");

    public static FakePlayer get(WorldServer world, GameProfile username) {
        ServerLevel level = (ServerLevel) world.mcc$fullLevel();
        // a player class of a mod made on the client shares the fake player of its profile
        var modern = org.kylebeep.legacyconnector.core.LegacyFakePlayers.get(level, username);
        return EntityBridge.wrap(modern) instanceof FakePlayer p ? p : FakePlayer.mcc$kept(modern);
    }

    public static FakePlayer getMinecraft(WorldServer world) {
        return get(world, MINECRAFT);
    }

    /** 1.6.4 passed a plain {@code World}: the fake player of a server world, null on a client world. */
    public static FakePlayer getMinecraft(legacyconnector.v1_7_10.net.minecraft.world.World world) {
        return world instanceof WorldServer server ? get(server, MINECRAFT) : null;
    }

    public static void unloadWorld(WorldServer world) {
    }
}
