package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.kylebeep.legacyconnector.core.EnchantmentLists;

/**
 * The enchantments in the legacy NBT of a stack (1.4.7 to 1.7.10): {@code ench} on an item, {@code StoredEnchantments} in an enchanted book. The modern
 * stack keeps them in the {@code enchantments} and {@code stored_enchantments} components; a legacy tag view shows them as those keys, and a key a mod
 * wrote turns into the component again (see {@link EnchantmentLists}). Vanilla's enchantments have their numeric ids, a mod's enchantment its generated
 * modern twin ({@link Enchantments1710}). Enchantments without a numeric id (Mending, a modern mod's) are not in the lists: legacy code indexes
 * {@code Enchantment.enchantmentsList} with the id, and a -1 threw in every tooltip handler that did. They travel in the tag with {@link ComponentCarrier}.
 */
public final class EnchantmentTags {
    /** The legacy keys and the component each stands for. */
    public static final String[] KEYS = {"ench", "StoredEnchantments"};

    private static final Map<String, Integer> IDS = Map.ofEntries(
            Map.entry("protection", 0), Map.entry("fire_protection", 1), Map.entry("feather_falling", 2), Map.entry("blast_protection", 3),
            Map.entry("projectile_protection", 4), Map.entry("respiration", 5), Map.entry("aqua_affinity", 6), Map.entry("thorns", 7),
            Map.entry("sharpness", 16), Map.entry("smite", 17), Map.entry("bane_of_arthropods", 18), Map.entry("knockback", 19),
            Map.entry("fire_aspect", 20), Map.entry("looting", 21), Map.entry("efficiency", 32), Map.entry("silk_touch", 33),
            Map.entry("unbreaking", 34), Map.entry("fortune", 35), Map.entry("power", 48), Map.entry("punch", 49), Map.entry("flame", 50),
            Map.entry("infinity", 51), Map.entry("luck_of_the_sea", 61), Map.entry("lure", 62));
    private static final Map<Integer, ResourceLocation> BY_ID = new HashMap<>();

    static {
        IDS.forEach((path, id) -> BY_ID.put(id, ResourceLocation.withDefaultNamespace(path)));
    }

    /** The modern id of vanilla's enchantment with this 1.7.10 number, or null. */
    static ResourceLocation vanillaId(int id) {
        return BY_ID.get(id);
    }

    private static final EnchantmentLists.Names NAMES = new EnchantmentLists.Names() {
        @Override
        public ResourceLocation modern(int id) {
            ResourceLocation vanilla = BY_ID.get(id);
            if (vanilla != null) return vanilla;
            var all = legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.enchantmentsList;
            ResourceLocation own = id >= 0 && id < all.length ? Enchantments1710.modernId(all[id]) : null;
            return own != null ? own : org.kylebeep.legacyconnector.compat.backport.BackportSwitches.enchantment(id); // on a stack saved with a copy of the game's
        }

        @Override
        public int legacy(ResourceLocation id) {
            if (!"minecraft".equals(id.getNamespace())) return Enchantments1710.legacyId(id);
            Integer vanilla = IDS.get(id.getPath());
            return vanilla == null ? -1 : vanilla;
        }

        /** 1.7.10 applied an entry of level 0 or less too (mods write them to make an item glint). */
        @Override
        public int level(int lvl) {
            return Math.max(1, lvl);
        }
    };

    static {
        EnchantmentLists.host(NAMES, Map.of("ench", DataComponents.ENCHANTMENTS, "StoredEnchantments", DataComponents.STORED_ENCHANTMENTS));
    }

    private EnchantmentTags() {}

    static DataComponentType<ItemEnchantments> type(String key) {
        return key.equals("ench") ? DataComponents.ENCHANTMENTS : DataComponents.STORED_ENCHANTMENTS;
    }

    /** The key's enchantments on the modern stack, or null for none. */
    public static ItemEnchantments of(ItemStack stack, String key) {
        ItemEnchantments e = stack.get(type(key));
        return e == null || e.isEmpty() ? null : e;
    }

    public static boolean enchanted(ItemStack stack) {
        return of(stack, "ench") != null || of(stack, "StoredEnchantments") != null;
    }

    public static boolean isKey(String key) {
        return key.equals("ench") || key.equals("StoredEnchantments");
    }

    /** Whether lists written before a world existed can become components now. */
    public static boolean ready() {
        return EnchantmentLists.registry() != null;
    }

    /** Whether the stack's custom data has a list, which becomes a component once there is a world. */
    public static boolean waiting(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return false;
        for (String key : KEYS) if (data.getUnsafe().get(key) instanceof ListTag list && !list.isEmpty()) return true;
        return false;
    }

    /** Lists waiting in the custom data become components, if there is a world. */
    public static void adopt(ItemStack stack) {
        for (String key : KEYS) EnchantmentLists.adopt(stack, key, type(key), NAMES);
    }

    /** The list a legacy tag of the stack holds under the key ({@code data}: the custom data), or null. */
    public static ListTag list(ItemStack stack, String key, CompoundTag data) {
        return EnchantmentLists.merge(stack, data != null && data.get(key) instanceof ListTag list ? list : null, type(key), NAMES);
    }

    /** Puts the stack's lists into a legacy tag made from its custom data. */
    public static void show(ItemStack stack, CompoundTag tag) {
        for (String key : KEYS) put(tag, key, list(stack, key, tag), tag.get(key));
    }

    /** Brings one key of a tag up to date; a list that already says the same stays the same object (legacy code may hold it). */
    public static void put(CompoundTag tag, String key, ListTag list, Tag now) {
        if (Objects.equals(now, list)) return;
        if (list != null) tag.put(key, list);
        else if (now instanceof ListTag) tag.remove(key);
    }

    /**
     * Writes the list a legacy tag holds under the key (null: none) to the stack's component.
     *
     * @return what of it belongs in the custom data; the list itself while there is no world yet
     */
    public static Tag write(ItemStack stack, String key, Tag value) {
        if (value != null && !(value instanceof ListTag)) return value;
        ListTag list = value == null ? new ListTag() : (ListTag) value;
        return EnchantmentLists.toModern(list, stack, type(key), NAMES) && value != null ? EnchantmentLists.unexpressed(list, NAMES) : value;
    }

    /** Whether the component holds an enchantment the lists cannot name. */
    static boolean unnamed(ItemEnchantments enchantments) {
        for (var holder : enchantments.keySet()) {
            if (!EnchantmentLists.named(holder.unwrapKey().map(ResourceKey::location).orElse(null), NAMES)) return true;
        }
        return false;
    }

    /** The patch with only those enchantments the lists cannot name (the same one when it holds no enchantments). */
    static DataComponentPatch onlyUnnamed(DataComponentPatch patch) {
        DataComponentPatch out = patch;
        for (String key : KEYS) {
            var held = patch.get(type(key));
            if (held == null || held.isEmpty()) continue;
            var rest = new ItemEnchantments.Mutable(held.get());
            rest.removeIf(h -> EnchantmentLists.named(h.unwrapKey().map(ResourceKey::location).orElse(null), NAMES));
            DataComponentPatch.Builder b = DataComponentPatch.builder();
            for (var e : out.entrySet()) {
                if (e.getValue().isEmpty()) b.remove(e.getKey());
                else if (e.getKey() != type(key)) ComponentCarrier.set(b, e.getKey(), e.getValue().get());
            }
            b.set(type(key), rest.toImmutable());
            out = b.build();
        }
        return out;
    }

    public static boolean holds(DataComponentPatch patch, String key) {
        var held = patch.get(type(key));
        return held != null && held.isPresent();
    }
}
