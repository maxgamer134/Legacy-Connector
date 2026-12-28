package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.EffectCure;
import net.neoforged.neoforge.common.EffectCures;

/**
 * Forge's curative items (up to 1.20.1): an effect names the items that end it, the bucket of milk unless the mod says otherwise (often none). NeoForge names
 * kinds of cure instead, chosen when an effect instance is made. The bucket of milk is NeoForge's milk cure; any other item is a cure of its own,
 * {@code item:<id>}. A totem ended every effect and a honey bottle ended poison whatever the list said, so those two cures are left as they are.
 */
public final class Cures1201 {
    /** An effect class of a translated mod with its own {@code getCurativeItems}. */
    public interface Named {
        List<ItemStack> getCurativeItems();
    }

    private static final String ITEM = "item:";

    private Cures1201() {}

    /** The cure an item stands for. */
    public static EffectCure cure(ItemStack stack) {
        return stack.is(Items.MILK_BUCKET) ? EffectCures.MILK : EffectCure.get(ITEM + BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    /** The curative item a hook of Forge's {@code curePotionEffects(stack)} gets for a kind of cure ({@link #cure}), the empty stack for one without an item. */
    public static ItemStack stackOf(EffectCure cure) {
        if (cure == EffectCures.MILK) return new ItemStack(Items.MILK_BUCKET);
        if (cure == EffectCures.HONEY) return new ItemStack(Items.HONEY_BOTTLE);
        Identifier id = cure != null && cure.name().startsWith(ITEM) ? Identifier.tryParse(cure.name().substring(ITEM.length())) : null;
        return id == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(id));
    }

    /** NeoForge's {@code effect.fillEffectCures(cures, instance)} for a mod effect that names its items. */
    public static void fill(Object effect, Set<EffectCure> cures, MobEffectInstance instance) {
        List<ItemStack> items;
        try {
            items = ((Named) effect).getCurativeItems();
        } catch (RuntimeException tooEarly) {
            // Forge asked when a cure was tried; an instance made while the mod's items are not there yet (a potion's) gets NeoForge's cures
            cures.addAll(EffectCures.DEFAULT_CURES);
            return;
        }
        cures.add(EffectCures.PROTECTED_BY_TOTEM);
        name(cures, items);
    }

    /** Makes {@code items} the ones among the cures. */
    static void name(Set<EffectCure> cures, List<ItemStack> items) {
        cures.removeIf(c -> c == EffectCures.MILK || c.name().startsWith(ITEM));
        if (items != null) for (ItemStack s : items) if (!s.isEmpty()) cures.add(cure(s));
    }

    /** {@code effectInstance.getCurativeItems()}. */
    public static List<ItemStack> items(MobEffectInstance instance) {
        List<ItemStack> out = new ArrayList<>();
        for (EffectCure c : instance.getCures()) {
            if (c == EffectCures.MILK) out.add(new ItemStack(Items.MILK_BUCKET));
            else if (c.name().startsWith(ITEM)) {
                Identifier id = Identifier.tryParse(c.name().substring(ITEM.length()));
                Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(id);
                if (item != Items.AIR) out.add(new ItemStack(item));
            }
        }
        return out;
    }

    /** {@code effect.getCurativeItems()}. */
    public static List<ItemStack> ofEffect(MobEffect effect) {
        if ((Object) effect instanceof Named own) return own.getCurativeItems();
        return milk(effect);
    }

    /** {@code super.getCurativeItems()}: Forge's default, the bucket of milk, in a list the caller may change. */
    public static List<ItemStack> milk(MobEffect effect) {
        List<ItemStack> out = new ArrayList<>();
        out.add(new ItemStack(Items.MILK_BUCKET));
        return out;
    }

    /** {@code effectInstance.setCurativeItems(items)}. */
    public static void set(MobEffectInstance instance, List<ItemStack> items) {
        name(instance.getCures(), items);
    }

    /** {@code effectInstance.addCurativeItem(stack)}. */
    public static void add(MobEffectInstance instance, ItemStack stack) {
        if (!stack.isEmpty()) instance.getCures().add(cure(stack));
    }

    /** {@code effectInstance.isCurativeItem(stack)}. */
    public static boolean isCurative(MobEffectInstance instance, ItemStack stack) {
        return !stack.isEmpty() && instance.getCures().contains(cure(stack));
    }

    /** {@code livingEntity.curePotionEffects(stack)}: ends the effects that name the item. */
    public static boolean cureEffects(LivingEntity entity, ItemStack stack) {
        return !stack.isEmpty() && entity.removeEffectsCuredBy(cure(stack));
    }

    /** {@code MobEffectInstance.writeCurativeItems(tag)}: the items that cure this effect, as a list {@code CurativeItems}. */
    public static void write(MobEffectInstance instance, net.minecraft.nbt.CompoundTag tag) {
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (ItemStack stack : items(instance)) list.add(ItemStackNbt.save(stack, new net.minecraft.nbt.CompoundTag()));
        tag.put("CurativeItems", list);
    }
}
