package org.kylepitcock.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import testmod1122.HookRenderAndItems;

/** Forge's getHighlightTip and getCreatorModId of a mod's item reach the modern hotbar name and maker; other items keep the modern ones. */
class ItemTips1122Test {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void anItemWithItsOwnTipAndMakerIsAsked() {
        var cb = new ItemCallbacks1122(new HookRenderAndItems.TippedItem());
        assertTrue(cb.highlightTip);
        assertTrue(cb.creatorModId);
        assertEquals("* Sword", cb.highlightTip(net.minecraft.world.item.ItemStack.EMPTY, Component.literal("Sword")).getString());
        assertEquals("othermod", cb.creatorModId(net.minecraft.world.item.ItemStack.EMPTY));
    }

    @Test void aPlainItemKeepsTheModernNameAndMaker() {
        var cb = new ItemCallbacks1122(new HookRenderAndItems.PlainItem());
        assertFalse(cb.highlightTip);
        assertFalse(cb.creatorModId);
        // an unchanged tip keeps the modern component (its colour and style) as it is
        var shown = Component.literal("Sword");
        assertSame(shown, new ItemCallbacks1122(new legacyconnector.v1_12_2.net.minecraft.item.Item()).highlightTip(net.minecraft.world.item.ItemStack.EMPTY, shown));
    }
}
