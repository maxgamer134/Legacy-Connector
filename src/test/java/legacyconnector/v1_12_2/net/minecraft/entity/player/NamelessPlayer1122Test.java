package legacyconnector.v1_12_2.net.minecraft.entity.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityOtherPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A player always has a name to ask for: a mod's figure or fake player may stand there without a world, a profile or a name in it. */
class NamelessPlayer1122Test {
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
        assertEquals("", player.getName());
        assertEquals("", player.getDisplayNameString());
    }

    @Test
    void aProfileWithoutANameIsEmptyToo() throws ReflectiveOperationException {
        var player = viewOf(Allocated.of(GameProfile.class));
        assertEquals("", player.getName());
        assertEquals("", player.getDisplayNameString());
    }

    /** A figure a mod makes for a window before a world is loaded is called what its profile says. */
    @Test
    void aFigureWithoutAWorldHasItsProfilesName() {
        var profile = new GameProfile(new UUID(1, 2), "Figure");
        var player = new EntityOtherPlayerMP((World) null, profile);
        assertEquals("Figure", player.getName());
        assertSame(profile, player.getGameProfile());
        assertEquals("Figure", player.getDisplayNameString());
        player.addPrefix(new TextComponentString("Sir "));
        player.addSuffix(new TextComponentString("!"));
        assertEquals("Sir Figure!", player.getDisplayName().getUnformattedText());
    }

    /** EntityPlayer has sounds of its own, not those of any living thing. */
    @Test
    void aPlayerSoundsLikeAPlayer() throws ReflectiveOperationException {
        var player = viewOf(null);
        var source = legacyconnector.v1_12_2.net.minecraft.util.DamageSource.GENERIC;
        assertEquals("minecraft:entity.player.hurt", name(player.getHurtSound(source)));
        assertEquals("minecraft:entity.player.hurt_on_fire", name(player.getHurtSound(legacyconnector.v1_12_2.net.minecraft.util.DamageSource.ON_FIRE)));
        assertEquals("minecraft:entity.player.hurt_drown", name(player.getHurtSound(legacyconnector.v1_12_2.net.minecraft.util.DamageSource.DROWN)));
        assertEquals("minecraft:entity.player.death", name(player.getDeathSound()));
        assertEquals("minecraft:entity.player.small_fall", name(player.getFallSound(4)));
        assertEquals("minecraft:entity.player.big_fall", name(player.getFallSound(5)));
        assertEquals("minecraft:entity.player.swim", name(player.getSwimSound()));
        assertEquals("minecraft:entity.player.splash", name(player.getSplashSound()));
    }

    private static String name(legacyconnector.v1_12_2.net.minecraft.util.SoundEvent sound) {
        return sound.getSoundName().toString();
    }

    @Test
    void aNamedPlayerKeepsItsName() throws ReflectiveOperationException {
        assertEquals("Alex", viewOf(new GameProfile(new UUID(1, 2), "Alex")).getName());
    }
}
