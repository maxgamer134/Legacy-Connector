package org.kylebeep.legacyconnector.v1_6_4;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory;
import org.junit.jupiter.api.Test;

/** Members with the shapes they had up to Forge 1.6.4, which mods of that time call by those shapes. */
class OldSignatures164Test {
    @Test
    void theRenderEventsNeedNoPosition() {
        assertEquals(0, new RenderLivingEvent.Pre(null, null).x);
        assertNotNull(new RenderLivingEvent.Post(null, null));
        assertNotNull(new RenderLivingEvent.Specials.Pre(null, null));
        assertNotNull(new RenderLivingEvent.Specials.Post(null, null));
    }

    @Test
    void breakSpeedAndToolWearTakeTheOldArguments() throws ReflectiveOperationException {
        assertNotNull(ForgeEventFactory.class.getMethod("getBreakSpeed", EntityPlayer.class, legacyconnector.v1_7_10.net.minecraft.block.Block.class, int.class, float.class));
        assertNotNull(ItemStack.class.getMethod("onBlockDestroyed", World.class, int.class, int.class, int.class, int.class, EntityPlayer.class));
    }
}
