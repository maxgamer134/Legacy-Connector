package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.renderer.entity.ItemEntityRenderer;

/**
 * Forge's {@code ItemRenderer.shouldBob()} and {@code shouldSpreadItems()} (1.20.1: {@code ItemEntityRenderer}), both true unless a mod's renderer says
 * otherwise. NeoForge asks the item's client extensions instead, so a renderer with a {@code shouldBob()} of its own is asked by
 * {@code ItemEntityRendererBob1201Mixin}. No mod is known to override {@code shouldSpreadItems()} on this class.
 */
public final class DroppedItemLook1201 {
    private DroppedItemLook1201() {}

    /** A renderer that overrides {@code shouldBob()} (forward/1.20.1/mc-bridges.tsv). */
    public interface Bob {
        boolean shouldBob();
    }

    public static boolean shouldBob(ItemEntityRenderer renderer) {
        Bob own = AskedOverrides1201.own(renderer, Bob.class, "shouldBob()Z");
        return own == null || own.shouldBob();
    }

    public static boolean shouldSpreadItems(ItemEntityRenderer renderer) {
        return true;
    }
}
