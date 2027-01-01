package org.kylebeep.legacyconnector.v1_20_1.compat.create;

import com.simibubi.create.AllDataComponents;
import com.simibubi.create.AllTags.AllItemTags;
import com.simibubi.create.content.equipment.armor.BacktankItem;
import com.simibubi.create.content.equipment.armor.BacktankUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ModTagKeys;

/**
 * The air of a backtank as 1.20.1 add-ons count it. It was a float; Create 6 for 1.21.1 keeps whole units. An add-on that takes less than one unit at a time
 * would take nothing (or a whole one each time), so what is used of the current unit is kept on the stack until it is a whole one.
 *
 * <p>1.20.1 kept it in the item's tag under {@code Air}, which add-ons also read and write themselves (a creative tab's full tank, a tool that takes air, a
 * tank's loot table): on a stack that holds air for Create, that key is the component and the used part.</p>
 */
public final class BacktankAir1201 {
    private BacktankAir1201() {}

    /** In the custom data: {used part of the unit, the tank's whole units when that was written}. */
    private static final String KEY = "Air";

    /** Called where Create is installed. */
    public static void install() {
        ModTagKeys.add(KEY, AllDataComponents.BACKTANK_AIR, stack -> holdsAir(stack), AIR);
    }

    /** The items Create asks for air. Any other mod's {@code Air} is its own. */
    private static boolean holdsAir(ItemStack stack) {
        return stack.has(AllDataComponents.BACKTANK_AIR) || stack.getItem() instanceof BacktankItem || stack.is(AllItemTags.PRESSURIZED_AIR_SOURCES.tag);
    }

    static final ModTagKeys.Split<Integer> AIR = new ModTagKeys.Split<>() {
        @Override
        public Tag old(Integer air, Tag rest) {
            if (air == null) return rest == null || rest instanceof CompoundTag ? null : rest.copy();
            return FloatTag.valueOf(Math.max(0, air - used(rest, air)));
        }

        @Override
        public Integer component(Tag old) {
            return old instanceof NumericTag n ? (Integer) (int) Math.ceil(Math.max(0, n.getAsFloat())) : null;
        }

        @Override
        public Tag rest(Tag old) {
            float air = Math.max(0, ((NumericTag) old).getAsFloat());
            int whole = (int) Math.ceil(air);
            return whole - air > 0 ? part(whole - air, whole) : null;
        }
    };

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
        return used(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().get(KEY), air);
    }

    private static float used(Tag kept, int air) {
        return !(kept instanceof CompoundTag tag) || air > tag.getInt("air") ? 0 : tag.getFloat("used");
    }

    private static CompoundTag part(float used, int air) {
        CompoundTag part = new CompoundTag();
        part.putFloat("used", used);
        part.putInt("air", air);
        return part;
    }

    static void write(ItemStack stack, float used, int air) {
        if (used == 0 && !stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(KEY)) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.remove(KEY);
            if (used != 0) tag.put(KEY, part(used, air));
        });
    }
}
