package legacyconnector.v1_7_10.net.minecraft.entity.player;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.client.entity.EntityOtherPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.PlayerNames;

/** A player always has a name to ask for: a mod's figure or fake player may stand there without a profile, or with one that names nobody. */
class NamelessPlayer1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static EntityPlayer viewOf(GameProfile profile) throws ReflectiveOperationException {
        var modern = Allocated.of(RemotePlayer.class);
        Allocated.set(modern, Player.class, "gameProfile", profile);
        var view = Allocated.of(EntityOtherPlayerMP.class);
        Allocated.set(view, Entity.class, "mcc$entity", modern);
        return view;
    }

    @Test
    void withoutAProfileTheNameIsEmpty() throws ReflectiveOperationException {
        var player = viewOf(null);
        assertEquals("", player.getCommandSenderName());
        assertEquals("", player.getDisplayName());
    }

    @Test
    void aProfileWithoutANameIsEmptyToo() throws ReflectiveOperationException {
        var player = viewOf(Allocated.of(GameProfile.class));
        assertEquals("", player.getCommandSenderName());
        assertEquals("", player.getDisplayName());
    }

    @Test
    void withoutAModernPlayerTheNameIsEmpty() throws ReflectiveOperationException {
        assertEquals("", Allocated.of(EntityOtherPlayerMP.class).getCommandSenderName());
    }

    /** EntityPlayer has sounds of its own, not those of any living thing. */
    @Test
    void aPlayerSoundsLikeAPlayer() throws ReflectiveOperationException {
        var player = viewOf(null);
        assertEquals("game.player.hurt", player.mcc$hurtSound());
        assertEquals("game.player.die", player.mcc$deathSound());
    }

    @Test
    void aNamedPlayerKeepsItsName() throws ReflectiveOperationException {
        assertEquals("Alex", viewOf(new GameProfile(new UUID(1, 2), "Alex")).getCommandSenderName());
    }

    /** The private field gameProfile: a mod writes another profile into it, and the player is called by that from then on. */
    @Test
    void aProfileWrittenIntoThePlayerRenamesIt() throws ReflectiveOperationException {
        var player = viewOf(new GameProfile(new UUID(1, 2), "Alex"));
        assertEquals("Alex", EntityPlayer.mcc$get$gameProfile(player).getName());
        EntityPlayer.mcc$set$gameProfile(player, new GameProfile(new UUID(1, 2), "Renamed"));
        assertEquals("Renamed", player.getCommandSenderName());
        assertEquals("Renamed", player.getGameProfile().getName());
    }

    /** 1.6.4 made players from a name alone and took none. */
    @Test
    void aProfileIsMadeOfNoName() {
        assertEquals("", PlayerNames.offline(null).getName());
        assertEquals("Alex", PlayerNames.offline("Alex").getName());
    }
}
