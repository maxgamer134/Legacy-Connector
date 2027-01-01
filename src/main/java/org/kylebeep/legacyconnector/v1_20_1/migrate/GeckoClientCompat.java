package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;

/**
 * GeckoLib 4.8's {@code ItemArmorGeoLayer} hooks for vanilla armor: {@code getVanillaArmorResource} (the texture) and {@code getArmorBuffer} (the buffer)
 * became one method, {@code getVanillaArmorBuffer}, called per material layer and once more for the glint.
 */
public final class GeckoClientCompat {
    private static final Map<String, ResourceLocation> PATHS = new ConcurrentHashMap<>();

    private GeckoClientCompat() {
    }

    /** The partial tick 4.8's object renderer, and its item renderer in a GUI, asked the game for. */
    public static float frameTime() {
        return ClientCompat.getFrameTime(net.minecraft.client.Minecraft.getInstance());
    }

    /** 4.8's {@code GeoModel.getBakedGeoModel(String)} made the id of the text itself. */
    public static ResourceLocation modelId(String location) {
        return ResourceLocation.parse(location);
    }

    public static Map<String, ResourceLocation> armorPathCache() {
        return PATHS;
    }

    /** The 4.9 method of a layer that overrides one of the 4.8 hooks or both. The last parameter asks for the glint's own buffer. */
    public static VertexConsumer vanillaArmorBuffer(Object self, MultiBufferSource buffers, LivingEntity entity, ItemStack stack, EquipmentSlot slot, Object bone,
            ArmorMaterial.Layer layer, int light, int overlay, boolean glint) {
        if (glint) return buffers.getBuffer(RenderType.armorEntityGlint());
        ResourceLocation texture = self instanceof GeckoArmorTexture t
                ? t.getVanillaArmorResource(entity, stack, slot, isOverlay(layer) ? "overlay" : "")
                : layer.texture(slot == EquipmentSlot.LEGS);
        if (self instanceof GeckoArmorBuffer b) return b.getArmorBuffer(buffers, null, texture, false);
        return buffers.getBuffer(RenderType.armorCutoutNoCull(texture));
    }

    private static boolean isOverlay(ArmorMaterial.Layer layer) {
        return layer.texture(false).getPath().endsWith("_overlay.png");
    }

    /** 4.8's own {@code getVanillaArmorResource}: the material's texture, or what the item answers for it. */
    public static ResourceLocation armorResource(Object self, Entity entity, ItemStack stack, EquipmentSlot slot, String type) {
        boolean legs = slot == EquipmentSlot.LEGS;
        boolean overlay = "overlay".equals(type);
        if (stack.getItem() instanceof ArmorItem armor) {
            for (ArmorMaterial.Layer layer : armor.getMaterial().value().layers()) {
                if (isOverlay(layer) == overlay) return ClientHooks.getArmorTexture(entity, stack, layer, legs, slot);
            }
        }
        return ResourceLocation.withDefaultNamespace("textures/models/armor/leather_layer_" + (legs ? 2 : 1) + (overlay ? "_overlay" : "") + ".png");
    }

    /** 4.8's own {@code getArmorBuffer}. */
    public static VertexConsumer armorBuffer(Object self, MultiBufferSource buffers, RenderType type, ResourceLocation texture, boolean glint) {
        return ItemRenderer.getArmorFoilBuffer(buffers, type == null ? RenderType.armorCutoutNoCull(texture) : type, glint);
    }
}
