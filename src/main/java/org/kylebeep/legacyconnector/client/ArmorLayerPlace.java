package org.kylebeep.legacyconnector.client;

import java.util.List;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Where among a modern renderer's layers an old mod's armor is drawn. Appended at the end it came after the held item: what a suit draws without writing
 * depth (a see-through shield, a light around the arm) lay over the block in the hand, which covered it in the original.
 */
public final class ArmorLayerPlace {
    private ArmorLayerPlace() {}

    /**
     * 1.7.10 and older: every living renderer ran the armor passes first ({@code RendererLivingEntity.shouldRenderPass}) and then
     * {@code renderEquippedItems}, which drew the head's item and the held one.
     */
    public static <T extends LivingEntity, M extends EntityModel<T>> void beforeEquippedItems(List<RenderLayer<T, M>> layers, RenderLayer<T, M> armor) {
        int at = 0;
        while (at < layers.size() && !(layers.get(at) instanceof ItemInHandLayer) && !(layers.get(at) instanceof CustomHeadLayer)) at++;
        layers.add(at, armor);
    }

    /**
     * 1.8 to 1.12.2: the armor was a layer itself, in the place the game's own still has (first on a player and an armor stand, after the held item on a
     * zombie). A renderer without one gets it at the end.
     */
    public static <T extends LivingEntity, M extends EntityModel<T>> void besideTheGames(List<RenderLayer<T, M>> layers, RenderLayer<T, M> armor) {
        int at = layers.size();
        for (int i = 0; i < layers.size(); i++) if (layers.get(i) instanceof HumanoidArmorLayer) at = i + 1;
        layers.add(at, armor);
    }
}
