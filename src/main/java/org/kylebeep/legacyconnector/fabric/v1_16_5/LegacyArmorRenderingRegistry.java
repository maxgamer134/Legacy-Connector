package org.kylebeep.legacyconnector.fabric.v1_16_5;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/**
 * Fabric API 1.16.5's {@code ArmorRenderingRegistry}: a model and a texture provider per armor item, drawn by one {@link ArmorRenderer} of today's API
 * (which replaces the game's own drawing of the item, so the game's model and texture serve where a provider is missing). Also stands in for the impl
 * class some libraries ask for the model and texture.
 */
public final class LegacyArmorRenderingRegistry {
    private LegacyArmorRenderingRegistry() {}

    public interface ModelProvider {
        HumanoidModel<LivingEntity> getArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<LivingEntity> defaultModel);
    }

    public interface TextureProvider {
        Identifier getArmorTexture(LivingEntity entity, ItemStack stack, EquipmentSlot slot, boolean secondLayer, String suffix, Identifier defaultTexture);
    }

    private static final Map<Item, ModelProvider> MODELS = new HashMap<>();
    private static final Map<Item, TextureProvider> TEXTURES = new HashMap<>();
    private static final Set<Item> DRAWN = new HashSet<>();

    public static void registerModel(ModelProvider provider, Item... items) {
        registerModel(provider, Arrays.asList(items));
    }

    public static void registerModel(ModelProvider provider, Iterable<Item> items) {
        for (Item item : items) {
            MODELS.put(item, provider);
            draw(item);
        }
    }

    public static void registerTexture(TextureProvider provider, Item... items) {
        registerTexture(provider, Arrays.asList(items));
    }

    public static void registerTexture(TextureProvider provider, Iterable<Item> items) {
        for (Item item : items) {
            TEXTURES.put(item, provider);
            draw(item);
        }
    }

    public static void registerSimpleTexture(Identifier name, Item... items) {
        registerTexture((entity, stack, slot, secondLayer, suffix, texture) -> Identifier.fromNamespaceAndPath(name.getNamespace(),
                "textures/models/armor/" + name.getPath() + "_layer_" + (secondLayer ? 2 : 1) + (suffix == null ? "" : "_" + suffix) + ".png"), items);
    }

    /** {@code ArmorRenderingRegistryImpl.getArmorModel}. */
    public static HumanoidModel<LivingEntity> getArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<LivingEntity> defaultModel) {
        ModelProvider provider = MODELS.get(stack.getItem());
        return provider == null ? defaultModel : provider.getArmorModel(entity, stack, slot, defaultModel);
    }

    /** {@code ArmorRenderingRegistryImpl.getArmorTexture}. */
    public static Identifier getArmorTexture(LivingEntity entity, ItemStack stack, EquipmentSlot slot, boolean secondLayer, String suffix,
            Identifier defaultTexture) {
        TextureProvider provider = TEXTURES.get(stack.getItem());
        return provider == null ? defaultTexture : provider.getArmorTexture(entity, stack, slot, secondLayer, suffix, defaultTexture);
    }

    /** One renderer per item: the API refuses a second one. */
    private static void draw(Item item) {
        if (DRAWN.add(item)) ArmorRenderer.register(new Renderer(), item);
    }

    private static final class Renderer implements ArmorRenderer {
        private HumanoidModel<LivingEntity> inner, outer;

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, ItemStack stack, LivingEntity entity, EquipmentSlot slot, int light,
                HumanoidModel<LivingEntity> wearer) {
            if (outer == null) {
                var models = Minecraft.getInstance().getEntityModels();
                inner = new HumanoidModel<>(models.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR));
                outer = new HumanoidModel<>(models.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));
            }
            boolean legs = slot == EquipmentSlot.LEGS;
            HumanoidModel<LivingEntity> model = getArmorModel(entity, stack, slot, legs ? inner : outer);
            wearer.copyPropertiesTo(model);
            model.setAllVisible(false);
            switch (slot) {
                case HEAD -> model.head.visible = model.hat.visible = true;
                case CHEST -> model.body.visible = model.rightArm.visible = model.leftArm.visible = true;
                case LEGS -> model.body.visible = model.rightLeg.visible = model.leftLeg.visible = true;
                case FEET -> model.rightLeg.visible = model.leftLeg.visible = true;
                default -> { }
            }
            if (stack.getItem() instanceof ArmorItem armor) {
                for (ArmorMaterial.Layer layer : armor.getMaterial().value().layers()) {
                    int color = layer.dyeable() ? ARGB.ARGB32.opaque(DyedItemColor.getOrDefault(stack, -6265536)) : -1;
                    piece(pose, buffers, stack, light, model, getArmorTexture(entity, stack, slot, legs, layer.dyeable() ? null : layerSuffix(layer),
                            layer.texture(legs)), color);
                }
            } else {
                Identifier texture = getArmorTexture(entity, stack, slot, legs, null, null);
                if (texture != null) piece(pose, buffers, stack, light, model, texture, -1);
            }
        }

        /** The "overlay" of a leather-like material: the layer that is not dyed under a dyed one. */
        private static String layerSuffix(ArmorMaterial.Layer layer) {
            return layer.texture(false).getPath().endsWith("_overlay.png") ? "overlay" : null;
        }

        private static void piece(PoseStack pose, MultiBufferSource buffers, ItemStack stack, int light, HumanoidModel<LivingEntity> model,
                Identifier texture, int color) {
            VertexConsumer out = ItemRenderer.getArmorFoilBuffer(buffers, net.minecraft.client.renderer.rendertype.RenderTypes.armorCutoutNoCull(texture), stack.hasFoil());
            model.renderToBuffer(pose, out, light, OverlayTexture.NO_OVERLAY, color);
        }
    }
}
