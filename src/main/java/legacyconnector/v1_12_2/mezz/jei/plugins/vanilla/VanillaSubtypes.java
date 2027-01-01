package legacyconnector.v1_12_2.mezz.jei.plugins.vanilla;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.mezz.jei.api.ISubtypeRegistry.ISubtypeInterpreter;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.brewing.PotionSubtypeInterpreter;
import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBanner;
import legacyconnector.v1_12_2.net.minecraft.item.ItemEnchantedBook;
import legacyconnector.v1_12_2.net.minecraft.item.ItemMonsterPlacer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/** What JEI 4's (1.12.2) own plugin told its subtype registry about the game's items. */
public final class VanillaSubtypes {
    private VanillaSubtypes() {}

    /** The interpreter of one of the game's items, or null. */
    public static ISubtypeInterpreter of(Item item) {
        if (item == Items.TIPPED_ARROW || item == Items.POTIONITEM || item == Items.SPLASH_POTION || item == Items.LINGERING_POTION) return PotionSubtypeInterpreter.INSTANCE;
        if (item == Items.BANNER) return stack -> ItemBanner.getBaseColor(stack).toString();
        if (item == Items.SPAWN_EGG) return VanillaSubtypes::egg;
        return item == Items.ENCHANTED_BOOK ? VanillaSubtypes::book : null;
    }

    private static String egg(ItemStack stack) {
        var id = ItemMonsterPlacer.getNamedIdFrom(stack);
        return id == null ? ISubtypeInterpreter.NONE : id.toString();
    }

    private static String book(ItemStack stack) {
        List<String> names = new ArrayList<>();
        var stored = ItemEnchantedBook.getEnchantments(stack);
        for (int i = 0; i < stored.tagCount(); i++) {
            var tag = stored.getCompoundTagAt(i);
            Enchantment enchantment = Enchantment.getEnchantmentByID(tag.getShort("id"));
            if (enchantment != null) names.add(enchantment.getName() + ".lvl" + tag.getShort("lvl"));
        }
        names.sort(null);
        return names.toString();
    }
}
