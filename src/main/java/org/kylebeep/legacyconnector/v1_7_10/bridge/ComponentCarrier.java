package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import org.slf4j.LoggerFactory;

/**
 * A legacy stack is its id, damage and NBT tag, and that is all a legacy storage keeps (Applied Energistics' disks, a mod's own inventory
 * or packet). What a modern stack holds in data components that damage and tag do not express (a potion 1.7.10 did not have, enchantments,
 * a custom name, a shulker box's contents, a goat horn's tune, another mod's data) therefore travels inside the legacy tag under {@link #KEY}: it appears in
 * {@code getTagCompound()} and goes back into components when the tag is assigned to a stack.
 */
public final class ComponentCarrier {
    public static final String KEY = "mcc:components";

    private static final Set<DataComponentType<?>> VANILLA = Set.of(
            DataComponents.POTION_CONTENTS, DataComponents.CUSTOM_NAME, DataComponents.LORE, DataComponents.ENCHANTMENTS,
            DataComponents.STORED_ENCHANTMENTS, DataComponents.DYED_COLOR, DataComponents.WRITTEN_BOOK_CONTENT,
            DataComponents.WRITABLE_BOOK_CONTENT, DataComponents.BANNER_PATTERNS, DataComponents.BASE_COLOR, DataComponents.CONTAINER,
            DataComponents.BUNDLE_CONTENTS, DataComponents.FIREWORKS, DataComponents.FIREWORK_EXPLOSION, DataComponents.CHARGED_PROJECTILES,
            DataComponents.SUSPICIOUS_STEW_EFFECTS, DataComponents.TRIM, DataComponents.PROFILE, DataComponents.BLOCK_ENTITY_DATA,
            DataComponents.ENTITY_DATA, DataComponents.REPAIR_COST, DataComponents.UNBREAKABLE, DataComponents.ATTRIBUTE_MODIFIERS);
    private static final AtomicInteger FAILURES = new AtomicInteger();

    /** Whether a component holds what a 1.7.10 stack kept in its tag (the vanilla components carried or mirrored there, or the custom data). */
    static boolean fromLegacyTag(DataComponentType<?> type) {
        return type == DataComponents.CUSTOM_DATA || VANILLA.contains(type);
    }

    private ComponentCarrier() {}

    /** Whether the damage value, or the tag without {@link #KEY}, says a component outside {@link #VANILLA} (or it is made from them). */
    private static boolean said(ItemStack stack, DataComponentType<?> type) {
        if (type == DataComponents.CUSTOM_DATA) return true;
        // the damage of an item that wears only because this stack has a durability of its own is no damage value of the old item
        if (type == DataComponents.DAMAGE) return !stack.has(DataComponents.MAX_DAMAGE) || stack.getItem().components().has(DataComponents.MAX_DAMAGE);
        if (type == DataComponents.MAP_ID) return stack.is(net.minecraft.world.item.Items.FILLED_MAP)
                || stack.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder;
        return type == DataComponents.ITEM_NAME && stack.getItem() instanceof PotionItem; // Brewing1710 makes a potion's name
    }

    /**
     * Whether a component type outside {@link #VANILLA} is carried: another mod's, and everything of the game itself that 1.7.10 had no place for (a goat
     * horn's tune, a nest's bees, a lodestone compass' target, a stack size of its own). Built-in registry: the answer never changes.
     */
    private static final Map<DataComponentType<?>, Boolean> UNSAID = new java.util.concurrent.ConcurrentHashMap<>();

    /** The components of {@code stack} that its legacy damage and tag cannot express, or null when there are none. */
    public static DataComponentPatch extra(ItemStack stack) {
        DataComponentPatch patch = stack.getComponentsPatch();
        if (patch.isEmpty()) return null;
        DataComponentPatch.Builder out = null;
        for (Map.Entry<DataComponentType<?>, Optional<?>> e : patch.entrySet()) {
            // taken away from the stack: the tag says that of its own keys, by not having them
            boolean gone = e.getValue().isEmpty();
            if (gone ? VANILLA.contains(e.getKey()) || !carried(stack, e.getKey(), null) : !carried(stack, e.getKey(), e.getValue().get())) continue;
            if (out == null) out = DataComponentPatch.builder();
            if (gone) out.remove(e.getKey());
            else set(out, e.getKey(), e.getValue().get());
        }
        return out == null ? null : out.build();
    }

    private static boolean carried(ItemStack stack, DataComponentType<?> type, Object value) {
        if (type.isTransient()) return false;
        if (!VANILLA.contains(type)) {
            if (said(stack, type)) return false;
            Boolean known = UNSAID.get(type);
            if (known != null) return known;
            ResourceLocation id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
            boolean unsaid = id != null && !id.getNamespace().equals("legacyconnector");
            if (id != null) UNSAID.put(type, unsaid); // a type not registered yet is asked again
            return unsaid;
        }
        // the tag's own lists show the enchantments 1.7.10 can name (EnchantmentTags): only others have to be carried
        if (type == DataComponents.ENCHANTMENTS || type == DataComponents.STORED_ENCHANTMENTS)
            return EnchantmentTags.unnamed((net.minecraft.world.item.enchantment.ItemEnchantments) value);
        if (type == DataComponents.POTION_CONTENTS) return !expressed(stack, (PotionContents) value);
        // a key of the tag shows it (ItemTags1710): carried only when the old form does not say all of it (a styled name)
        var part = ItemTags1710.PARTS.of(stack, type);
        if (part != null) return !part.saysAll(stack);
        return true;
    }

    /** True when a potion's damage value, or that and its {@code CustomPotionEffects}, make these contents again. */
    private static boolean expressed(ItemStack stack, PotionContents contents) {
        if (expressedByDamage(stack, contents)) return true;
        if (contents.customEffects().isEmpty()) return false;
        var effects = ItemTags1710.PARTS.of(stack, DataComponents.POTION_CONTENTS);
        if (effects == null || !effects.saysAll(stack)) return false;
        // a potion the game or an older version of the layer gave effects beside its own is not what the two make: 1.7.10 had no such potion
        int value = Brewing1710.damageOf(stack);
        if (value < 0) return false;
        ItemStack again = Brewing1710.stackOf(value);
        Brewing1710.customEffects(again, contents.customEffects());
        return again.is(stack.getItem()) && Objects.equals(again.get(DataComponents.POTION_CONTENTS), contents);
    }

    /** True when a potion's legacy damage value alone makes these contents again (a water bottle, the potions 1.7.10 had). */
    static boolean expressedByDamage(ItemStack stack, PotionContents contents) {
        if (!(stack.getItem() instanceof PotionItem)) return false;
        int value = Brewing1710.valueOf(stack);
        if (value < 0) return false;
        ItemStack again = Brewing1710.stackOf(value);
        return again.is(stack.getItem()) && Objects.equals(again.get(DataComponents.POTION_CONTENTS), contents);
    }

    @SuppressWarnings("unchecked")
    static <T> void set(DataComponentPatch.Builder builder, DataComponentType<T> type, Object value) {
        builder.set(type, (T) value);
    }

    public static Tag encode(DataComponentPatch patch) {
        try {
            patch = EnchantmentTags.onlyUnnamed(patch);
            return org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.encode(DataComponentPatch.CODEC, patch).getOrThrow();
        } catch (RuntimeException e) {
            failed("write", e);
            return null;
        }
    }

    /** Puts carried components back on the stack. @return what was put there */
    public static DataComponentPatch apply(ItemStack stack, Tag encoded) {
        if (stack.isEmpty() || encoded == null) return DataComponentPatch.EMPTY;
        try {
            DataComponentPatch patch = DataComponentPatch.CODEC.parse(registries().createSerializationContext(NbtOps.INSTANCE), encoded).getOrThrow();
            stack.applyComponents(patch);
            return patch;
        } catch (RuntimeException e) {
            failed("read", e);
            return DataComponentPatch.EMPTY;
        }
    }

    private static void failed(String what, RuntimeException e) {
        if (FAILURES.incrementAndGet() <= 5) LoggerFactory.getLogger("LegacyConnector/Items").warn("Could not {} the components of a legacy stack: {}", what, e.toString());
    }

    /** The registries of the side this thread runs on, the same ones the enchantment lists use ({@code EnchantmentLists}). */
    private static HolderLookup.Provider registries() {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries();
    }
}
