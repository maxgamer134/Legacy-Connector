package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.kylebeep.legacyconnector.core.EnchantmentLists;

/**
 * Translates 1.12 enchantment NBT through the current world's enchantment registry: an enchanted book's {@code StoredEnchantments} and any other
 * item's {@code ench} (what 1.12 code put on loot, trades, mob gear and rewards), as the modern stored-enchantments and enchantments components.
 */
public final class StoredEnchantments1122 {
    private static final String KEY = "StoredEnchantments";
    private static final String ENCH = "ench";
    private StoredEnchantments1122() {}

    /** Converts an explicit legacy list, retaining native enchantments with no legacy representation. */
    public static boolean toModern(CompoundTag tag, net.minecraft.world.item.ItemStack stack) {
        return toModern(tag, stack, KEY, DataComponents.STORED_ENCHANTMENTS);
    }

    /** {@link #toModern(CompoundTag, net.minecraft.world.item.ItemStack)} for an item's own {@code ench} list. */
    public static boolean enchToModern(CompoundTag tag, net.minecraft.world.item.ItemStack stack) {
        return toModern(tag, stack, ENCH, DataComponents.ENCHANTMENTS);
    }

    /** The modern component of the stack's enchantments: stored enchantments for an enchanted book, else the item's enchantments. */
    public static net.minecraft.core.component.DataComponentType<ItemEnchantments> typeFor(net.minecraft.world.item.ItemStack stack) {
        return stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK) ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS;
    }

    /** {@link #toModern} or {@link #enchToModern}, as the stack is a book or not. */
    public static boolean anyToModern(CompoundTag tag, net.minecraft.world.item.ItemStack stack) {
        return stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK) ? toModern(tag, stack) : enchToModern(tag, stack);
    }

    /** The legacy tag key of the stack's enchantments: {@code StoredEnchantments} for an enchanted book, else {@code ench}. */
    public static String keyFor(net.minecraft.world.item.ItemStack stack) {
        return stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK) ? KEY : ENCH;
    }

    static final EnchantmentLists.Names NAMES = new EnchantmentLists.Names() {
        @Override
        public ResourceLocation modern(int id) {
            return Enchantments1122.idOf(Enchantment.getEnchantmentByID(id));
        }

        @Override
        public int legacy(ResourceLocation id) {
            Enchantment e = Enchantments1122.byId(id);
            return e == null ? -1 : Enchantment.getEnchantmentID(e);
        }
    };

    static {
        EnchantmentLists.host(NAMES, java.util.Map.of(ENCH, DataComponents.ENCHANTMENTS, KEY, DataComponents.STORED_ENCHANTMENTS));
    }

    private static boolean toModern(CompoundTag tag, net.minecraft.world.item.ItemStack stack, String key,
            net.minecraft.core.component.DataComponentType<ItemEnchantments> type) {
        if (tag == null || !tag.contains(key, 9)) return true;
        return EnchantmentLists.toModern(tag.getList(key, 10), stack, type, NAMES);
    }

    /**
     * Leaves in the stack's custom data only those entries of its list that its component does not express. A copy of the whole list there showed a mod
     * the enchantments again after the game had taken them away (a grindstone).
     */
    public static void dropExpressed(net.minecraft.world.item.ItemStack stack) {
        String key = keyFor(stack);
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null && data.getUnsafe().get(key) instanceof ListTag list) EnchantmentLists.store(stack, key, EnchantmentLists.unexpressed(list, NAMES));
    }

    /** Adds representable native entries to the old tag while retaining unrecognized legacy entries. */
    public static void fromModern(net.minecraft.world.item.ItemStack stack, ItemStack out) {
        NBTTagCompound tag = out.getTagCompound();
        CompoundTag data = mergeFromModern(stack, tag == null ? null : tag.mcc$modern());
        if (data != null && !data.isEmpty()) out.setTagCompound(new NBTTagCompound(data));
        else if (tag != null) out.setTagCompound(null);
    }

    /** {@link #fromModern} for an item's own enchantments ({@code ench}). */
    public static void enchFromModern(net.minecraft.world.item.ItemStack stack, ItemStack out) {
        NBTTagCompound tag = out.getTagCompound();
        CompoundTag data = merge(stack, tag == null ? null : tag.mcc$modern(), ENCH, DataComponents.ENCHANTMENTS);
        if (data != null && !data.isEmpty()) out.setTagCompound(new NBTTagCompound(data));
        else if (tag != null) out.setTagCompound(null);
    }

    /** Whether the tag's own list names every enchantment of the stack. */
    static boolean shown(net.minecraft.world.item.ItemStack stack, CompoundTag tag) {
        ItemEnchantments held = stack.get(typeFor(stack));
        if (held == null || held.isEmpty()) return true;
        if (tag == null || tag.getList(keyFor(stack), 10).size() < held.size()) return false;
        for (var e : held.entrySet()) {
            var id = e.getKey().unwrapKey();
            if (id.isEmpty() || !EnchantmentLists.named(id.get().location(), NAMES)) return false;
        }
        return true;
    }

    /** Builds a view of native enchantments without modifying the backing stack. */
    public static CompoundTag mergeFromModern(net.minecraft.world.item.ItemStack stack, CompoundTag existing) {
        return stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK) ? merge(stack, existing, KEY, DataComponents.STORED_ENCHANTMENTS)
                : merge(stack, existing, ENCH, DataComponents.ENCHANTMENTS);
    }

    private static CompoundTag merge(net.minecraft.world.item.ItemStack stack, CompoundTag existing, String key,
            net.minecraft.core.component.DataComponentType<ItemEnchantments> type) {
        ListTag old = existing != null && existing.contains(key, 9) ? existing.getList(key, 10) : null;
        ListTag list = EnchantmentLists.merge(stack, old, type, NAMES);
        if (existing == null && list == null) return null;
        CompoundTag data = existing == null ? new CompoundTag() : existing.copy();
        if (list != null) data.put(key, list.copy());
        else if (old != null) data.remove(key);
        return data;
    }
}
