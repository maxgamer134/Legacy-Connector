package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ArrowLayer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** Old armor is drawn where its own version drew it: 1.7.10 before the head's and the hand's item, 1.12.2 where the game's armor layer stands. */
class ArmorLayerPlaceTest {
    static final class Old extends RenderLayer<LivingEntity, HumanoidModel<LivingEntity>> {
        Old() {
            super(null);
        }

        @Override
        public void render(com.mojang.blaze3d.vertex.PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float a, float b, float c, float d, float e, float f) {}
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<RenderLayer<LivingEntity, HumanoidModel<LivingEntity>>> layers(Class<?>... types) throws ReflectiveOperationException {
        var out = new ArrayList<RenderLayer<LivingEntity, HumanoidModel<LivingEntity>>>();
        for (Class<?> type : types) out.add((RenderLayer) Allocated.of(type));
        return out;
    }

    private static List<String> names(List<?> layers) {
        return layers.stream().map(l -> l.getClass().getSimpleName()).toList();
    }

    @Test
    void armorOf1710ComesBeforeTheEquippedItems() throws Exception {
        var player = layers(HumanoidArmorLayer.class, PlayerItemInHandLayer.class, ArrowLayer.class, CustomHeadLayer.class);
        ArmorLayerPlace.beforeEquippedItems(player, new Old());
        assertEquals(List.of("HumanoidArmorLayer", "Old", "PlayerItemInHandLayer", "ArrowLayer", "CustomHeadLayer"), names(player));
        var mob = layers(CustomHeadLayer.class, ElytraLayer.class, ItemInHandLayer.class, HumanoidArmorLayer.class);
        ArmorLayerPlace.beforeEquippedItems(mob, new Old());
        assertEquals(List.of("Old", "CustomHeadLayer", "ElytraLayer", "ItemInHandLayer", "HumanoidArmorLayer"), names(mob));
        var bare = layers(ArrowLayer.class);
        ArmorLayerPlace.beforeEquippedItems(bare, new Old());
        assertEquals(List.of("ArrowLayer", "Old"), names(bare));
    }

    @Test
    void armorOf1122StandsWhereTheGamesDoes() throws Exception {
        var player = layers(HumanoidArmorLayer.class, PlayerItemInHandLayer.class, ArrowLayer.class);
        ArmorLayerPlace.besideTheGames(player, new Old());
        assertEquals(List.of("HumanoidArmorLayer", "Old", "PlayerItemInHandLayer", "ArrowLayer"), names(player));
        var mob = layers(CustomHeadLayer.class, ItemInHandLayer.class, HumanoidArmorLayer.class);
        ArmorLayerPlace.besideTheGames(mob, new Old());
        assertEquals(List.of("CustomHeadLayer", "ItemInHandLayer", "HumanoidArmorLayer", "Old"), names(mob));
    }
}
