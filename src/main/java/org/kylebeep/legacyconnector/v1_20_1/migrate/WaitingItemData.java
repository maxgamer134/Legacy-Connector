package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.MapMaker;
import java.lang.ref.WeakReference;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Item data that names entries of a world's registries (enchantments, armor trims, banner patterns), written while there was no world: static registries in
 * 1.20.1, so a mod gave its recipe results and tab icons such data while it loaded. {@link ItemTagKeys} keeps it in its old form; here it moves to the
 * components once a world is there, when a mod reads the stack or the game copies it (a recipe hands out copies of its result).
 */
final class WaitingItemData {
    private WaitingItemData() {}

    private static final String BLOCK_ENTITY = "BlockEntityTag", PATTERNS = "Patterns";
    private static final String[] KEYS = {ItemTagKeys.UNSAID.name, "Enchantments", "StoredEnchantments", "Trim", BLOCK_ENTITY};

    /** Data written without a world (weak keys compare by identity): only such stacks are converted by a copy, never those of a modern mod. */
    private static final Map<CustomData, Boolean> WRITTEN = new MapMaker().weakKeys().makeMap();
    /** The registries an instance was tried with: what they do not have is not looked up again on every read. */
    private static final Map<CustomData, WeakReference<RegistryAccess>> TRIED = new MapMaker().weakKeys().makeMap();

    static boolean concerns(String key) {
        for (String k : KEYS) if (k.equals(key)) return true;
        return false;
    }

    private static boolean inCustom(ItemStack stack, CustomData data) {
        if (data == null) return false;
        CompoundTag tag = data.getUnsafe();
        if (tag.isEmpty()) return false;
        return tag.contains(ItemTagKeys.UNSAID.name) || tag.contains("Enchantments") || tag.contains("StoredEnchantments") || tag.contains("Trim")
                || tag.get(BLOCK_ENTITY) instanceof CompoundTag be && be.contains(PATTERNS) && ItemTagKeys.isBanner(stack);
    }

    private static boolean inBlockEntity(ItemStack stack, CustomData data) {
        return data != null && data.contains(PATTERNS) && ItemTagKeys.isBanner(stack);
    }

    /** After a legacy write: what it had to leave in the old form for want of a world is remembered. */
    static void written(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA), entity = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        boolean custom = inCustom(stack, data), block = inBlockEntity(stack, entity);
        if (!custom && !block || !MigrateContext.worldless(MigrateContext.registries())) return;
        if (custom) WRITTEN.put(data, true);
        if (block) WRITTEN.put(entity, true);
    }

    /** The stack's custom data got an instance of its own with the same content. */
    static void replaced(CustomData old, CustomData fresh) {
        if (!WRITTEN.isEmpty() && WRITTEN.containsKey(old)) WRITTEN.put(fresh, true);
        WeakReference<RegistryAccess> with = TRIED.get(old);
        if (with != null) TRIED.put(fresh, with);
    }

    /** After {@code ItemStack.copy()}; {@code source}'s data is the copy's, or the copy already has its own instance of it. */
    static void copied(ItemStack source, ItemStack copy) {
        if (WRITTEN.isEmpty()) return;
        CustomData data = source.get(DataComponents.CUSTOM_DATA), entity = source.get(DataComponents.BLOCK_ENTITY_DATA);
        if (!(data != null && WRITTEN.containsKey(data)) && !(entity != null && WRITTEN.containsKey(entity))) return;
        adopt(copy);
        written(copy); // still no world: the copy waits as well
    }

    /** Moves what waits on the stack to its components, as far as the current world has the entries. */
    static void adopt(ItemStack stack) {
        if (!stack.isComponentsPatchEmpty()) adopt(stack, stack.get(DataComponents.CUSTOM_DATA));
    }

    /** With the stack's custom data at hand (the tag is asked for very often). @return the custom data afterwards */
    static CustomData adopt(ItemStack stack, CustomData data) {
        if (stack.isComponentsPatchEmpty()) return data;
        CustomData entity = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        boolean custom = inCustom(stack, data), block = inBlockEntity(stack, entity);
        if (!custom && !block) return data;
        RegistryAccess world = MigrateContext.registries();
        if ((!custom || tried(data, world)) && (!block || tried(entity, world)) || MigrateContext.worldless(world)) return data;
        boolean held = ItemStackNbt.isLive(stack, data);
        LiveItemTag view = ItemStackNbt.view(stack);
        for (String name : KEYS) {
            ItemTagKeys.Key key = ItemTagKeys.key(name);
            Tag value = key.on(stack) ? key.value(stack, view.tags(), MigrateContext.provider()) : null;
            if (value == null) continue;
            if (name.equals(BLOCK_ENTITY)) {
                if (!(value instanceof CompoundTag be) || !be.contains(PATTERNS)) continue;
                // only a changed part is written: taken out and put back
                CompoundTag without = be.copy();
                without.remove(PATTERNS);
                view.writeKey(key, without);
            } else if (!view.tags().containsKey(name)) {
                continue;
            }
            view.writeKey(key, value);
        }
        CustomData now = stack.get(DataComponents.CUSTOM_DATA);
        // nothing left: no data, so the stack equals one the game enchanted (unless a mod still holds the tag and may write into it)
        if (now != null && now.isEmpty() && !held) stack.remove(DataComponents.CUSTOM_DATA);
        else if (now != null) TRIED.put(now, new WeakReference<>(world));
        CustomData block2 = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        if (block2 != null) TRIED.put(block2, new WeakReference<>(world));
        return stack.get(DataComponents.CUSTOM_DATA);
    }

    private static boolean tried(CustomData data, RegistryAccess world) {
        WeakReference<RegistryAccess> with = TRIED.get(data);
        return with != null && with.get() == world;
    }
}
