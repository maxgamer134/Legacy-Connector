package org.kylebeep.legacyconnector.core.entity;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * The armour of a horse and the carpet of a llama as the old games' data numbers. The number was what the animal showed; the item itself lay in its chest, and
 * no write to the number touched it. The game has the item only, so a number written to an animal that wears nothing puts on an item made for it, which is
 * marked, is not dropped, and goes again with the next number. An item that was put on is never exchanged or taken away.
 */
public final class ArmourByNumber {
    private static final String MARK = "legacyconnector_armour_by_number";

    private ArmourByNumber() {}

    /** Whether only a number put it on. */
    public static boolean is(ItemStack worn) {
        return worn.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(MARK);
    }

    /** 0 none, 1 iron, 2 gold, 3 diamond, in 1.7.10 and in 1.12.2; another number is a mod's and shows nothing the game has. */
    public static void horse(Horse horse, int number) {
        Item item = switch (number) {
            case 0 -> Items.AIR;
            case 1 -> Items.IRON_HORSE_ARMOR;
            case 2 -> Items.GOLDEN_HORSE_ARMOR;
            case 3 -> Items.DIAMOND_HORSE_ARMOR;
            default -> null;
        };
        if (item != null) wear(horse, item);
    }

    /** The colour of the carpet, below 0 for none. A carpet that was put on is dyed and keeps what else it says. */
    public static void llama(Llama llama, int colour) {
        Item carpet = colour < 0 ? Items.AIR
                : BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(DyeColor.byId(colour).getName() + "_carpet"));
        var worn = llama.getBodyArmorItem();
        if (colour >= 0 && llama.getSwag() != null && !is(worn)) llama.setItemSlot(EquipmentSlot.BODY, worn.transmuteCopy(carpet));
        else wear(llama, carpet);
    }

    private static void wear(Mob animal, Item item) {
        var worn = animal.getBodyArmorItem();
        if (!worn.isEmpty() && !is(worn)) return;
        var armour = new ItemStack(item);
        if (!armour.isEmpty()) CustomData.update(DataComponents.CUSTOM_DATA, armour, tag -> tag.putBoolean(MARK, true));
        animal.setItemSlot(EquipmentSlot.BODY, armour);
        animal.setDropChance(EquipmentSlot.BODY, 0.0F);
    }
}
