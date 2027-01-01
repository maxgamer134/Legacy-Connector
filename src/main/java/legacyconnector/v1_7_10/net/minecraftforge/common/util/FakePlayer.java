package legacyconnector.v1_7_10.net.minecraftforge.common.util;

import com.mojang.authlib.GameProfile;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.world.WorldServer;
import net.minecraft.server.level.ServerLevel;

/** Forge's fake player: a server player no connection belongs to (machines use it to act for a player). */
public class FakePlayer extends EntityPlayerMP {
    public FakePlayer(WorldServer world, GameProfile profile) {
        super(org.kylebeep.legacyconnector.core.LegacyFakePlayers.made((ServerLevel) world.mcc$fullLevel(), profile));
        mcc$madeByMod();
    }

    /** The view of the player {@link FakePlayerFactory} keeps, where another object of a mod stood for it. */
    static FakePlayer mcc$kept(net.minecraft.server.level.ServerPlayer modern) {
        var view = new FakePlayer(modern);
        view.mcc$madeByMod();
        return view;
    }

    /** The view of an existing modern fake player. */
    public FakePlayer(net.minecraft.server.level.ServerPlayer modern) {
        super(modern);
    }

    /** It may use no command, whoever's name it carries. */
    @Override
    public boolean canCommandSenderUseCommand(int level, String command) {
        return false;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates getPlayerCoordinates() {
        return new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(0, 0, 0);
    }

    @Override
    public void travelToDimension(int dimension) {
    }
}
