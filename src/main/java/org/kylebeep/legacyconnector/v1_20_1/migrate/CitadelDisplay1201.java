package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.MapMaker;
import com.mojang.serialization.DynamicOps;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Citadel's display items ({@code icon_item}, {@code fancy_item}, {@code effect_item}: advancement and book icons), which 1.20.1 mods name in their data.
 * Citadel 2.6.3 for 1.20.1 read what to show from the stack's tag ({@code IconLocation}, {@code DisplayItem} with its {@code Display*} flags,
 * {@code DisplayEffect}); the 1.21.1 builds read data components, whose names differ between 2.7.1 and 2.7.6, and show their default picture without them.
 * The renderer gets a stack with the component of the installed build, made from the old tag.
 *
 * <p>Not carried: {@code DisplayItemNBT} on 2.7.6, whose component holds only the item's id.
 */
public final class CitadelDisplay1201 {
    private CitadelDisplay1201() {}

    /** The shown stack per custom data instance (weak keys compare by identity): a changed tag of a stack is another instance or written before it is drawn. */
    private static final Map<CustomData, ItemStack> SHOWN = new MapMaker().weakKeys().makeMap();

    /** {@code stack}, or a copy with the installed Citadel's components when it carries only the 1.20.1 tag. */
    public static ItemStack shown(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return stack;
        CompoundTag tag = data.tag;
        if (!tag.contains("IconLocation") && !tag.contains("DisplayItem")) return stack;
        ItemStack known = SHOWN.get(data);
        if (known != null && known.getItem() == stack.getItem() && known.get(DataComponents.CUSTOM_DATA).tag.equals(tag)) return known;
        ItemStack made = withComponents(stack, tag, BuiltInRegistries.DATA_COMPONENT_TYPE::getValue, MigrateContext.registries().createSerializationContext(NbtOps.INSTANCE));
        if (made != stack) SHOWN.put(data, made);
        return made;
    }

    static ItemStack withComponents(ItemStack stack, CompoundTag tag, Function<Identifier, DataComponentType<?>> types, DynamicOps<Tag> ops) {
        ItemStack out = stack.copy();
        out.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        boolean set = false;
        if (tag.contains("IconLocation")) {
            String icon = tag.getStringOr("IconLocation", "");
            CompoundTag record = new CompoundTag(); // 2.7.6: {icon_location}
            record.putString("icon_location", icon);
            set |= put(out, types, "icon_item_display", record, ops);
            set |= put(out, types, "icon_location", net.minecraft.nbt.StringTag.valueOf(icon), ops); // 2.7.1: the location itself
        }
        if (tag.contains("DisplayItem")) {
            String item = tag.getStringOr("DisplayItem", "");
            CompoundTag flags = new CompoundTag(); // 2.7.6: {display_item, display_*}
            flags.putString("display_item", item);
            for (String flag : new String[] {"Shake", "Bob", "Spin", "Zoom"}) flags.putBoolean("display_" + flag.toLowerCase(java.util.Locale.ROOT), tag.getBooleanOr("Display" + flag, false));
            float scale = tag.contains("DisplayScale") ? tag.getFloatOr("DisplayScale", 0.0F) : 1;
            flags.putFloat("display_scale", scale);
            set |= put(out, types, "fancy_item_display", flags, ops);
            Tag shown = displayItem(item, tag, ops);
            if (shown != null) {
                CompoundTag record = new CompoundTag(); // 2.7.1: {item: a stack, shake, bob, spin, zoom, scale}
                record.put("item", shown);
                for (String flag : new String[] {"shake", "bob", "spin", "zoom"}) record.putBoolean(flag, flags.getBooleanOr("display_" + flag, false));
                record.putFloat("scale", scale);
                set |= put(out, types, "custom_render_display", record, ops);
            }
        }
        return set ? out : stack;
    }

    /** The stack 1.20.1 made: the item, with {@code DisplayItemNBT} as its tag; null for an item that does not exist (1.20.1 drew nothing for it). */
    private static Tag displayItem(String name, CompoundTag tag, DynamicOps<Tag> ops) {
        Identifier id = Identifier.tryParse(name);
        Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item == null) return null;
        ItemStack stack = new ItemStack(item);
        if (stack.isEmpty()) return null;
        if (tag.contains("DisplayItemNBT")) ItemStackNbt.setTag(stack, tag.getCompoundOrEmpty("DisplayItemNBT").copy());
        return ItemStack.CODEC.encodeStart(ops, stack).result().orElse(null);
    }

    private static boolean put(ItemStack stack, Function<Identifier, DataComponentType<?>> types, String name, Tag value, DynamicOps<Tag> ops) {
        DataComponentType<?> type = types.apply(Identifier.fromNamespaceAndPath("citadel", name));
        return type != null && type.codec() != null && !stack.has(type) && put(stack, type, value, ops);
    }

    private static <T> boolean put(ItemStack stack, DataComponentType<T> type, Tag value, DynamicOps<Tag> ops) {
        T parsed = type.codec().parse(ops, value).result().orElse(null);
        if (parsed == null) return false;
        stack.set(type, parsed);
        return true;
    }

    /**
     * The effect an {@code effect_item} shows: 1.20.1's {@code DisplayEffect} (Speed for an effect that does not exist, as there), else {@code turn}, the one
     * whose turn it is in Citadel's cycle through all effects. 2.7.6 knows only the cycle.
     */
    public static Object effect(ItemStack stack, Object turn) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains("DisplayEffect")) return turn;
        Identifier id = Identifier.tryParse(data.tag.getStringOr("DisplayEffect", ""));
        Holder<MobEffect> effect = id == null ? null : BuiltInRegistries.MOB_EFFECT.get(id).orElse(null);
        return effect == null ? MobEffects.SPEED.getDelegate() : effect;
    }
}
