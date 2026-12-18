package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import testmod1122.HookRenderAndItems;

/**
 * Which 1.12 overrides the layer now calls: an item's share tag (sent and read through the stack's network form) and a model box's own
 * render (drawn through the legacy buffer instead of the modern cube).
 */
class ShareTagsAndBoxes1122Test {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void anItemWithItsOwnShareTagIsSentAndReadThroughIt() {
        var hiding = new HookRenderAndItems.HidingItem();
        assertTrue(ShareTags1122.writesOwnTag(hiding));
        assertTrue(ShareTags1122.readsOwnTag(hiding));
        var silent = new HookRenderAndItems.SilentItem();
        assertTrue(ShareTags1122.writesOwnTag(silent));
        assertFalse(ShareTags1122.readsOwnTag(silent));
    }

    @Test void aPlainItemCrossesTheNetworkUnchanged() {
        var plain = new HookRenderAndItems.PlainItem();
        assertFalse(ShareTags1122.writesOwnTag(plain));
        assertFalse(ShareTags1122.readsOwnTag(plain));
        assertFalse(ShareTags1122.writesOwnTag(null));
    }

    @Test void aBoxThatOverridesRenderDrawsItself() {
        assertTrue(ModelBox.mcc$drawsItself(HookRenderAndItems.OwnBox.class));
        assertTrue(ModelBox.mcc$drawsItself(HookRenderAndItems.InheritedBox.class));
        assertFalse(ModelBox.mcc$drawsItself(HookRenderAndItems.PlainBox.class));
        assertFalse(ModelBox.mcc$drawsItself(ModelBox.class));
    }
}
