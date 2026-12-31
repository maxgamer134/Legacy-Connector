package org.kylebeep.legacyconnector.v1_12_2.adapter;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122;

/**
 * The name of a stack as 1.12.2 built it: the mod's own getItemStackDisplayName when it overrides it, otherwise the translation of
 * getUnlocalizedName(stack) + ".name". The key depends on the stack (metadata and NBT): AbyssalCraft's nuggets, essences, scrolls
 * and statues are named "item.nugget.coralium.name" or "tile.statue.3.name", not the key of the item class alone.
 */
final class ItemNames1122 {
    private ItemNames1122() {}

    /** The name component, or null when the legacy item gives no usable name (the caller then keeps the modern default). */
    static Component name(Item legacy, ItemStack stack, int fallbackMeta) {
        Component name = plainName(legacy, stack, fallbackMeta);
        if (name == null || !Hosts1122.overrides(legacy.getClass(), "getForgeRarity", legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class)
                // the game's item classes below Item count: a mod's golden apple or enchanted book keeps their colour
                && !LegacyOverrideLookup1122.overrides(legacy.getClass(), "getRarity", legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class)) return name;
        try {
            // 1.12 drew the name in the colour of Forge's rarity, which is the vanilla one unless the mod has a rarity of its own
            var rarity = legacy.getForgeRarity(Stacks1122.fromModern(stack));
            String code = rarity == null || rarity.getColor() == null ? "" : rarity.getColor().toString();
            var color = code.length() < 2 ? null : net.minecraft.ChatFormatting.getByCode(code.charAt(1));
            return color == null || color == net.minecraft.ChatFormatting.WHITE ? name : name.copy().withStyle(color);
        } catch (RuntimeException | LinkageError e) {
            return name;
        }
    }

    /** The name the mod's own {@code getItemStackDisplayName} builds, or null when the item has none. */
    static Component byCode(Item legacy, ItemStack stack, int meta) {
        return Hosts1122.overrides(legacy.getClass(), "getItemStackDisplayName", legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class)
                ? plainName(legacy, stack, meta) : null;
    }

    private static Component plainName(Item legacy, ItemStack stack, int fallbackMeta) {
        try {
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack view = Stacks1122.fromModern(stack);
            if (view == null || view.isEmpty()) view = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacy, 1, fallbackMeta);
            // a shield has a rule of its own in 1.12.2, which a mod's shield inherits
            if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemShield
                    || Hosts1122.overrides(legacy.getClass(), "getItemStackDisplayName", legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class)) {
                String name = legacy.getItemStackDisplayName(view);
                if (name != null) return Component.literal(name);
            }
            // 1.12's getItemStackDisplayName translates getUnlocalizedNameInefficiently(stack): Botania's ItemMod prefixes the mod id there
            String key = Hosts1122.overrides(legacy.getClass(), "getUnlocalizedNameInefficiently", legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class)
                    ? legacy.getUnlocalizedNameInefficiently(view) : legacy.getUnlocalizedName(view);
            if (key != null) return Component.translatable(key + ".name");
        } catch (RuntimeException | LinkageError e) {
            // keep the default name
        }
        return null;
    }
}
