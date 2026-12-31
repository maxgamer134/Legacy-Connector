package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerArrow;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerCape;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerCustomHead;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerDeadmau5Head;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerElytra;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerEntityOnShoulder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerHeldItem;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.layers.ArrowLayer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.Deadmau5EarsLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.Entity;

/**
 * 1.12.2 drew of a player only what stood in its renderer's layer list. A mod that put its own layer in the place of vanilla's (a held item hidden in a
 * vehicle) or took one out had it drawn a second time by the game's layer. The game's armour layer stays: it draws no legacy armour, and the legacy one
 * draws no other.
 */
public final class PlayerLayers1122 {
    private PlayerLayers1122() {
    }

    /** Whether the game's layer is drawn for this entity. */
    public static boolean drawn(RenderLayer<?, ?> layer, Entity entity) {
        if (!(entity instanceof AbstractClientPlayer player) || !Client1122.present()) return true;
        Class<?> legacy = legacyOf(layer);
        if (legacy == null) return true;
        RenderPlayer renderer = RenderManager.mcc$instance().getSkinMap().get(player.getSkin().model() == PlayerSkin.Model.SLIM ? "slim" : "default");
        return renderer == null || renderer.mcc$keeps(legacy);
    }

    /** The 1.12.2 layer the game's own stands for. A modern mod's subclass of one draws something else and stays. */
    static Class<?> legacyOf(RenderLayer<?, ?> layer) {
        Class<?> type = layer.getClass();
        if (type == PlayerItemInHandLayer.class || type == ItemInHandLayer.class) return LayerHeldItem.class;
        if (type == CustomHeadLayer.class) return LayerCustomHead.class;
        if (type == Deadmau5EarsLayer.class) return LayerDeadmau5Head.class;
        if (type == CapeLayer.class) return LayerCape.class;
        if (type == ElytraLayer.class) return LayerElytra.class;
        if (type == ArrowLayer.class) return LayerArrow.class;
        return type == ParrotOnShoulderLayer.class ? LayerEntityOnShoulder.class : null;
    }
}
