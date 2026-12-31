package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * The end of an item's use on the client. Forge 1.7.10's EntityPlayer.onUpdate: {@code itemInUseCount = onItemUseTick(...); if (itemInUseCount <= 0)
 * onItemUseFinish(); else ... --itemInUseCount}, and onItemUseFinish ends in clearItemInUse on both sides. So a frame saw the count at 0 for one tick and
 * then no use at all. 1.21.1's client counts -1, -2 ... until the server answers.
 */
class ItemUseEnd1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** Uses a bow whose whole draw takes 13 ticks; {@code left} is what the modern game still counts. */
    private static final class Archer extends Player implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;
        private int left;

        Archer(Level level) {
            super(level, BlockPos.ZERO, 0.0F, new GameProfile(new UUID(3, 4), "Somebody"));
        }

        @Override
        public boolean isUsingItem() {
            return true;
        }

        @Override
        public ItemStack getUseItem() {
            return getMainHandItem();
        }

        @Override
        public InteractionHand getUsedItemHand() {
            return InteractionHand.MAIN_HAND;
        }

        @Override
        public int getUseItemRemainingTicks() {
            return left;
        }

        @Override
        public int getTicksUsingItem() {
            return 13 - left;
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    private static final class View extends EntityPlayer {
        View(Player modern) {
            super(modern);
        }
    }

    private static Archer archer(boolean client, int left) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of());
        Allocated.set(level, Level.class, "isClientSide", client);
        var archer = new Archer(level);
        archer.getInventory().setItem(0, new ItemStack(Items.BOW));
        archer.left = left;
        return archer;
    }

    private static boolean aimed(Archer archer) {
        var model = new ModelBiped();
        HeldPose1710.apply(model, archer);
        return model.aimedBow;
    }

    @Test
    void theLastTickStillShowsTheUse() throws ReflectiveOperationException {
        var archer = archer(true, 0);
        var old = new View(archer);
        assertTrue(old.isUsingItem());
        assertNotNull(old.getItemInUse());
        assertNotNull(EntityPlayer.mcc$get$itemInUse(old));
        assertEquals(0, old.getItemInUseCount());
        assertEquals(13, old.getItemInUseDuration());
        assertTrue(aimed(archer));
    }

    @Test
    void theClientEndsAUseThatRanOut() throws ReflectiveOperationException {
        for (int left = -1; left > -4; left--) {
            var archer = archer(true, left);
            var old = new View(archer);
            assertFalse(old.isUsingItem());
            assertNull(old.getItemInUse());
            assertNull(EntityPlayer.mcc$get$itemInUse(old));
            assertEquals(0, old.getItemInUseCount());
            assertEquals(0, EntityPlayer.mcc$get$itemInUseCount(old));
            assertEquals(0, old.getItemInUseDuration());
            assertFalse(aimed(archer));
        }
    }

    @Test
    void theServerDecidesItself() throws ReflectiveOperationException {
        var old = new View(archer(false, -1));
        assertTrue(old.isUsingItem());
        assertEquals(-1, old.getItemInUseCount());
    }
}
