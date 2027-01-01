package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/**
 * Calls of {@code RenderProvider}, by which GeckoLib 4's Fabric build for 1.20.1 found an item's renderers. GeckoLib 4.9 calls it {@code GeoRenderProvider}
 * (lib-classes.tsv) and answers null where the old one answered the game's own renderer or the armor model it was given. Only the client asks these.
 */
public final class GeckoClientRenderProviders {
    private static volatile Method itemRenderer, armorRenderer;

    private GeckoClientRenderProviders() {}

    public static BlockEntityWithoutLevelRenderer customRenderer(Object provider) {
        Method m = itemRenderer;
        if (m == null) itemRenderer = m = GeckoRenderProviders.method(provider, "getGeoItemRenderer");
        Object own = GeckoRenderProviders.call(m, provider);
        return own != null ? (BlockEntityWithoutLevelRenderer) own : Minecraft.getInstance().getItemRenderer().getBlockEntityRenderer();
    }

    public static HumanoidModel<?> humanoidArmorModel(Object provider, LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        Method m = armorRenderer;
        if (m == null) armorRenderer = m = GeckoRenderProviders.method(provider, "getGeoArmorRenderer", LivingEntity.class, ItemStack.class, EquipmentSlot.class, HumanoidModel.class);
        Object own = GeckoRenderProviders.call(m, provider, entity, stack, slot, original);
        return own != null ? (HumanoidModel<?>) own : original;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Model genericArmorModel(Object provider, LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        HumanoidModel<?> own = humanoidArmorModel(provider, entity, stack, slot, original);
        if (own != original) ((HumanoidModel) original).copyPropertiesTo(own);
        return own;
    }

    /**
     * {@code IClientItemExtensions.getHumanoidArmorModel}, asked by a mod (a layer that puts a player's armor on its own mob). An item of a GeckoLib mod answered
     * its armor renderer there, set up for this entity; the builds for GeckoLib 4.9 answer the plain model and keep the renderer in a {@code GeoRenderProvider}.
     */
    public static HumanoidModel<?> askedHumanoid(IClientItemExtensions extensions, LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        HumanoidModel<?> own = extensions.getHumanoidArmorModel(entity, stack, slot, original);
        return own != original ? own : geoArmor(entity, stack, slot, original);
    }

    /** {@code IClientItemExtensions.getGenericArmorModel}, see {@link #askedHumanoid}. */
    public static Model askedGeneric(IClientItemExtensions extensions, LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        return posed(extensions.getGenericArmorModel(entity, stack, slot, original), entity, stack, slot, original);
    }

    /** {@code ForgeHooksClient.getArmorModel}, which asks the item's extensions. */
    public static Model hookedArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        return posed(ClientHooks.getArmorModel(entity, stack, slot, original), entity, stack, slot, original);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Model posed(Model answered, LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        if (answered != original) return answered;
        HumanoidModel<?> own = geoArmor(entity, stack, slot, original);
        if (own != original) ((HumanoidModel) original).copyPropertiesTo(own);
        return own;
    }

    private static HumanoidModel<?> geoArmor(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        Method find = Providers.OF;
        if (find == null) return original;
        Object provider = GeckoRenderProviders.call(find, null, stack.getItem());
        Object own = provider == null ? null : GeckoRenderProviders.call(Providers.ARMOR, provider, entity, stack, slot, original);
        if (own == null) return original;
        if (Providers.RENDERER.isInstance(own)) GeckoRenderProviders.call(Providers.PREPARE, own, entity, stack, slot, original);
        return (HumanoidModel<?>) own;
    }

    /** GeckoLib 4.9's own look-up; nothing without it, and nothing where GeckoLib runs as its old build (its items answer the extensions themselves). */
    private static final class Providers {
        static final Method OF, ARMOR, PREPARE;
        static final Class<?> RENDERER;

        static {
            Method of = null, armor = null, prepare = null;
            Class<?> renderer = null;
            try {
                ClassLoader loader = GeckoClientRenderProviders.class.getClassLoader();
                Class<?> provider = Class.forName("software.bernie.geckolib.animatable.client.GeoRenderProvider", true, loader);
                renderer = Class.forName("software.bernie.geckolib.renderer.GeoArmorRenderer", true, loader);
                armor = provider.getMethod("getGeoArmorRenderer", LivingEntity.class, ItemStack.class, EquipmentSlot.class, HumanoidModel.class);
                prepare = renderer.getMethod("prepForRender", Entity.class, ItemStack.class, EquipmentSlot.class, HumanoidModel.class);
                of = provider.getMethod("of", Item.class);
            } catch (ClassNotFoundException | NoSuchMethodException e) {
                // no GeckoLib 4.9 here
            }
            OF = of;
            ARMOR = armor;
            PREPARE = prepare;
            RENDERER = renderer;
        }
    }
}
