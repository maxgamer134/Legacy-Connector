package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_12_2.net.minecraft.item.EnumAction;
import net.minecraft.world.item.ItemUseAnimation;
import org.junit.jupiter.api.Test;

/** The flags 1.7.10's RenderPlayer gave its models: 0 empty hand, 1 item, 3 blocking; aimedBow for a drawn bow (#103). */
class HeldPose1710Test {
    @Test
    void theHeldItemSetsTheFlags() throws Exception {
        // without its boxes: they ask for the side the game runs on
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        ModelBiped m = (ModelBiped) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(ModelBiped.class);
        check(m, false, ItemUseAnimation.NONE, 0, false);
        check(m, true, ItemUseAnimation.NONE, 1, false);
        check(m, true, ItemUseAnimation.BLOCK, 3, false);
        check(m, true, ItemUseAnimation.BOW, 1, true);
        check(m, true, ItemUseAnimation.EAT, 1, false); // and the bow is let go
    }

    @Test
    void thePlayerRendererOf1122PosesTheArmOfAnItemInUse() {
        // the constants themselves: a name can be added again (RepeatedEnumNamesTest does), and valueOf then answers the added one
        assertEquals("EMPTY", pose(false, null));
        assertEquals("ITEM", pose(true, null));
        assertEquals("ITEM", pose(true, EnumAction.EAT));
        assertEquals("BLOCK", pose(true, EnumAction.BLOCK));
        assertEquals("BOW_AND_ARROW", pose(true, EnumAction.BOW));
    }

    private static String pose(boolean holds, EnumAction used) {
        return legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer.mcc$armPose(holds, used).name();
    }

    private static void check(ModelBiped m, boolean holds, ItemUseAnimation used, int held, boolean bow) {
        HeldPose1710.apply(m, holds, used);
        assertEquals(held, m.heldItemRight);
        assertEquals(bow, m.aimedBow);
    }
}
