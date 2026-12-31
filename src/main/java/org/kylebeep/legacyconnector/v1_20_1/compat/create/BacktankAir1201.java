package org.kylebeep.legacyconnector.v1_20_1.compat.create;

import com.simibubi.create.content.equipment.armor.BacktankUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * The air of a backtank as 1.20.1 add-ons count it. It was a float; Create 6 for 1.21.1 keeps whole units. An add-on that takes less than one unit at a time
 * would take nothing (or a whole one each time), so what is used of the current unit is kept on the stack until it is a whole one.
 */
public final class BacktankAir1201 {
    private BacktankAir1201() {}

    /** {used part of the unit, the tank's whole units when that was written}. */
    private static final String KEY = "legacyconnector:backtank_air";

    public static float getAir(ItemStack stack) {
        int air = BacktankUtil.getAir(stack);
        return Math.max(0, air - used(stack, air));
    }

    public static void consumeAir(LivingEntity entity, ItemStack stack, float amount) {
        int air = BacktankUtil.getAir(stack);
        Taken taken = take(used(stack, air), amount);
        if (taken.whole() != 0) BacktankUtil.consumeAir(entity, stack, taken.whole());
        int left = BacktankUtil.getAir(stack);
        write(stack, left > 0 ? taken.part() : 0, left);
    }

    /** The units to take now, and the part of the next one that is used after it. */
    record Taken(int whole, float part) {}

    static Taken take(float used, float amount) {
        float total = used + amount;
        int whole = (int) Math.floor(total);
        return new Taken(whole, total - whole);
    }

    /** Nothing once the tank holds more than when the part was written: it was filled since. */
    static float used(ItemStack stack, int air) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(KEY);
        return air > tag.getInt("air") ? 0 : tag.getFloat("used");
    }

    static void write(ItemStack stack, float used, int air) {
        if (used == 0 && !stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(KEY)) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.remove(KEY);
            if (used == 0) return;
            CompoundTag part = new CompoundTag();
            part.putFloat("used", used);
            part.putInt("air", air);
            tag.put(KEY, part);
        });
    }
}
