package org.kylebeep.legacyconnector.compat.nei;

import java.util.ArrayList;
import java.util.List;

/** Items a mod registered but never named. */
public final class TechnicalItems {
    private TechnicalItems() {}

    /**
     * True for an item whose mod never named it: the unlocalized name is the placeholder {@code tile.null}/{@code item.null} (a block registered with no name)
     * and no creative tab lists it. A named item with a missing lang entry (old mods ship incomplete lang files) is never hidden: its unlocalized name is its own.
     */
    public static boolean neverNamed(String unlocalized, boolean hasCreativeTab) {
        return !hasCreativeTab && ("tile.null".equals(unlocalized) || "item.null".equals(unlocalized));
    }

    /**
     * Items of blocks their mod never named ("tile.null", e.g. a planted crop block or a multiblock part) are technical: they have no creative tab and
     * nothing to show but the translation key, yet a recipe viewer lists every registered item that is in no tab. Hidden from the list (recipes still work).
     * So is the item of a block that had none in the old game, whatever its name and tab ({@code BlockBridge.hadNoItem}).
     */
    public static List<net.minecraft.world.item.ItemStack> unnamed() {
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        try {
            for (legacyconnector.v1_7_10.net.minecraft.item.Item item : org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.modItems()) {
                try {
                    if (org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.hadNoItem(item)) {
                        for (net.minecraft.world.item.Item variant : item.mcc$variants.values()) out.add(new net.minecraft.world.item.ItemStack(variant));
                        continue;
                    }
                    if (!neverNamed(item.getUnlocalizedName(), item.getCreativeTab() != null)) continue;
                    for (net.minecraft.world.item.Item variant : item.mcc$variants.values()) {
                        var stack = new net.minecraft.world.item.ItemStack(variant);
                        // an item without a name of its own may name each of its kinds (RedPower's parts and machines, #312)
                        if (!org.kylebeep.legacyconnector.v1_7_10.bridge.CreativeTabBridge.named(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack))) out.add(stack);
                    }
                } catch (RuntimeException | LinkageError e) {
                    // an item whose name lookup throws stays listed
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // no legacy items loaded
        }
        return out;
    }
}
