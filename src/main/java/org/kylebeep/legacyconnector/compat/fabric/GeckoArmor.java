package org.kylebeep.legacyconnector.compat.fabric;

import java.lang.reflect.Method;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.fabric.v1_16_5.LegacyArmorRenderingRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The armour of GeckoLib 3 for Fabric 1.16.5: an item says through {@code software.bernie.geckolib3.ArmorProvider} which model and texture it is drawn
 * with. Each such item gets a Fabric API armour renderer asking it (the loader takes GeckoLib's own armour layer mixin off,
 * {@code FabricGeckoArmorMixin}). The Forge build has no such interface and needs nothing: its items override Forge's armour methods.
 */
public final class GeckoArmor {
    private GeckoArmor() {}

    private static final String PROVIDER = "software.bernie.geckolib3.ArmorProvider";
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Fabric");
    private static boolean warned;

    /** Client setup: items are registered by then. */
    public static void register() {
        Class<?> provider;
        try {
            provider = Class.forName(PROVIDER, false, GeckoArmor.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            return; // no GeckoLib 3 of Fabric here
        }
        Method model = method(provider, "getArmorModel");
        Method texture = method(provider, "getArmorTexture");
        if (model == null || texture == null) return;
        int n = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            if (!provider.isInstance(item)) continue;
            try {
                LegacyArmorRenderingRegistry.registerModel((entity, stack, slot, fallback) -> model(model, item, entity, stack, slot, fallback), item);
                LegacyArmorRenderingRegistry.registerTexture(
                        (entity, stack, slot, second, suffix, fallback) -> texture(texture, item, entity, stack, slot, fallback), item);
            } catch (IllegalArgumentException e) {
                continue; // the mod gave the item a Fabric API armour renderer of its own
            }
            n++;
        }
        if (n > 0) LOG.info("GeckoLib 3 armour: {} item(s) drawn through Fabric API's armour renderer", n);
    }

    private static Method method(Class<?> type, String name) {
        for (Method m : type.getMethods()) if (m.getName().equals(name) && m.getParameterCount() == 4) return m;
        LOG.warn("GeckoLib 3's {} has no {}: its armour is drawn as vanilla armour", type.getName(), name);
        return null;
    }

    @SuppressWarnings("unchecked")
    private static HumanoidModel<LivingEntity> model(Method method, Item item, LivingEntity entity, ItemStack stack, EquipmentSlot slot,
            HumanoidModel<LivingEntity> fallback) {
        Object model = call(method, item, entity, stack, slot, fallback);
        return model == null ? fallback : (HumanoidModel<LivingEntity>) model;
    }

    private static Identifier texture(Method method, Item item, LivingEntity entity, ItemStack stack, EquipmentSlot slot, Identifier fallback) {
        Object texture = call(method, item, entity, stack, slot, fallback);
        return texture == null ? fallback : (Identifier) texture;
    }

    private static Object call(Method method, Item item, Object... args) {
        try {
            return method.invoke(item, args);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!warned) {
                warned = true;
                LOG.warn("GeckoLib 3 armour of {} could not be asked for", BuiltInRegistries.ITEM.getKey(item), e);
            }
            return null;
        }
    }
}
