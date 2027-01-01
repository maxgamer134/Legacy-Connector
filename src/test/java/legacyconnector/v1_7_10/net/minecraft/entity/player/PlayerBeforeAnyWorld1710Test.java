package legacyconnector.v1_7_10.net.minecraft.entity.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A dedicated server that loads its mods has no world yet, and a mod makes a player all the same (#919: one tried until it worked, and wrote each failure down). */
class PlayerBeforeAnyWorld1710Test {
    private static final class Gardener extends EntityPlayer {
        Gardener(GameProfile profile) {
            super(null, profile);
        }

        @Override
        public void addChatMessage(IChatComponent message) {}

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return false;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return null;
        }
    }

    private static Dist before;

    @BeforeAll
    static void server() throws Exception {
        GameForTests.boot();
        before = FMLEnvironment.dist;
        side(Dist.DEDICATED_SERVER);
    }

    @AfterAll
    static void restore() throws Exception {
        side(before);
    }

    @SuppressWarnings("removal")
    private static void side(Dist dist) throws Exception {
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) f.get(null);
        var field = FMLEnvironment.class.getDeclaredField("dist");
        unsafe.putObjectVolatile(unsafe.staticFieldBase(field), unsafe.staticFieldOffset(field), dist);
    }

    @Test
    void thePlayerIsThereWithHandsOfItsOwn() {
        var one = new Gardener(new GameProfile(new UUID(9, 19), "Gardener"));
        var other = new Gardener(new GameProfile(new UUID(9, 20), "Other"));
        assertNotSame(one.mcc$player(), other.mcc$player());
        assertEquals("Gardener", one.getCommandSenderName());
        assertFalse(one.mcc$player().getClass().getName().contains(".client."), "a server has no client classes");

        assertNull(one.getHeldItem());
        one.inventory.setInventorySlotContents(one.inventory.currentItem, new ItemStack(Items.stick, 3));
        assertNotNull(one.getHeldItem());
        assertEquals(3, ItemStack.mcc$get$stackSize(one.getHeldItem()));
        assertNull(other.getHeldItem());
        assertFalse(PlayerCapabilities.mcc$get$isCreativeMode(one.capabilities));
    }
}
