package legacyconnector.v1_7_10.net.minecraft.client.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import sun.misc.Unsafe;

/**
 * A client player class a coremod swapped in for the game's own is the view of the real player from its constructor on: its inventory and abilities
 * are the real player's (#666: Galacticraft's screen counted no materials and saw no creative mode, both were read from an empty stand-in).
 */
class SwappedClientPlayerViewTest {
    /** As a mod writes it: 1.7.10's constructor of the client player. */
    private static final class ModPlayer extends EntityClientPlayerMP {
        ModPlayer() {
            super(null, null, null, null, null);
        }
    }

    private static Unsafe unsafe;
    private static net.neoforged.api.distmarker.Dist before;

    @BeforeAll
    static void bootstrap() throws Exception {
        var f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        unsafe = (Unsafe) f.get(null);
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        before = net.neoforged.fml.loading.FMLEnvironment.getDist();
        setEnvironmentDist(net.neoforged.api.distmarker.Dist.CLIENT);
    }

    @AfterAll
    static void restoreSide() throws Exception {
        setEnvironmentDist(before);
    }

    @SuppressWarnings("removal")
    private static void setEnvironmentDist(net.neoforged.api.distmarker.Dist d) throws Exception {
        var field = net.neoforged.fml.loading.FMLEnvironment.class.getDeclaredField("dist");
        unsafe.putObjectVolatile(unsafe.staticFieldBase(field), unsafe.staticFieldOffset(field), d);
    }

    /** A player without a world: only what the view reads while it is constructed. */
    private static Player hollowPlayer() throws Exception {
        var player = (RemotePlayer) unsafe.allocateInstance(RemotePlayer.class);
        for (var field : Player.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
            Object value = field.getType() == Inventory.class ? new Inventory(player)
                    : field.getType() == Abilities.class ? new Abilities()
                    : field.getType() == FoodData.class ? new FoodData() : null;
            if (value != null) unsafe.putObject(player, unsafe.objectFieldOffset(field), value);
        }
        return player;
    }

    @Test
    void theModsPlayerReadsTheRealPlayersInventoryAndAbilities() throws Exception {
        Player real = hollowPlayer();
        real.getInventory().selected = 5;
        real.getAbilities().instabuild = true;

        var view = (ModPlayer) EntityBridge.construct(real, ModPlayer::new);

        assertSame(real, view.mcc$player());
        assertEquals(5, InventoryPlayer.mcc$get$currentItem(view.inventory));
        assertTrue(PlayerCapabilities.mcc$get$isCreativeMode(view.capabilities));
    }
}
