package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;

/**
 * The two places of the player's drawing no event of Forge covers, for a mod that shipped its own copy of {@code ModelBiped} and {@code RenderPlayer}: the end of
 * {@code ModelBiped.setRotationAngles} and the end of {@code RenderPlayer.renderFirstPersonArm}. Nothing happens here without such a mod. Render thread only.
 */
public interface PlayerExtras {
    /** The model has its pose. */
    void posed(ModelBiped model, Entity entity);

    /** The player's right arm was drawn in first person; the draw context stands where it was drawn. */
    void armDrawn(RenderPlayer renderer, EntityPlayer player);

    final class Holder {
        private static volatile PlayerExtras extras;

        private Holder() {}
    }

    static void set(PlayerExtras extras) {
        Holder.extras = extras;
    }

    static boolean any() {
        return Holder.extras != null;
    }

    static void modelPosed(ModelBiped model, Entity entity) {
        PlayerExtras extras = Holder.extras;
        if (extras != null) extras.posed(model, entity);
    }

    static void firstPersonArm(RenderPlayer renderer, EntityPlayer player) {
        PlayerExtras extras = Holder.extras;
        if (extras != null) extras.armDrawn(renderer, player);
    }
}
