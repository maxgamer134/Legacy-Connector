package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.commands.arguments.SlotArgument;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * The slot names and numbers of commands as 1.16.5 to 1.20.1 had them ({@code SlotArgument.SLOTS}, a map in the argument class). 1.21.1 keeps them in
 * {@code SlotRanges}, as lists of numbers: {@code horse.armor} (401) is {@code armor.body} (105) there, every other old name kept its number. Names that
 * came later ({@code contents}, {@code player.cursor}, {@code weapon.*}) are not in the map. An entity answers 401 as before
 * ({@link HorseInventory1201#armourSlot}).
 */
public final class SlotNames1201 {
    /** One map for everybody, as the field was; it could be written to. */
    private static final Map<String, Integer> SLOTS = new HashMap<>();

    static {
        for (int i = 0; i < 54; i++) SLOTS.put("container." + i, i);
        for (int i = 0; i < 9; i++) SLOTS.put("hotbar." + i, i);
        for (int i = 0; i < 27; i++) SLOTS.put("inventory." + i, 9 + i);
        for (int i = 0; i < 27; i++) SLOTS.put("enderchest." + i, 200 + i);
        for (int i = 0; i < 8; i++) SLOTS.put("villager." + i, 300 + i);
        for (int i = 0; i < 15; i++) SLOTS.put("horse." + i, 500 + i);
        SLOTS.put("weapon", EquipmentSlot.MAINHAND.getIndex(98));
        SLOTS.put("weapon.mainhand", EquipmentSlot.MAINHAND.getIndex(98));
        SLOTS.put("weapon.offhand", EquipmentSlot.OFFHAND.getIndex(98));
        SLOTS.put("armor.head", EquipmentSlot.HEAD.getIndex(100));
        SLOTS.put("armor.chest", EquipmentSlot.CHEST.getIndex(100));
        SLOTS.put("armor.legs", EquipmentSlot.LEGS.getIndex(100));
        SLOTS.put("armor.feet", EquipmentSlot.FEET.getIndex(100));
        SLOTS.put("horse.saddle", 400);
        SLOTS.put("horse.armor", 401);
        SLOTS.put("horse.chest", 499);
    }

    private SlotNames1201() {}

    /** {@code SlotArgument.SLOTS}. */
    public static Map<String, Integer> names() {
        return SLOTS;
    }

    /** The same, read through an accessor mixin on an argument. */
    public static Map<String, Integer> slots(SlotArgument argument) {
        return SLOTS;
    }
}
