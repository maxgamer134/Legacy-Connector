package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.slf4j.LoggerFactory;

/**
 * Data of the old item tag that sits in the custom data although 1.21.1 reads it elsewhere. Earlier builds of the layer turned {@code copy_nbt} of loot into
 * {@code copy_custom_data}, so a machine that was picked up holds its contents as {@code custom_data:{BlockEntityTag:{...}}}, which the placed block never
 * reads; a recipe result whose block entity the loader cannot name is written the same way. Such a stack is put right when it is read (from a save, a packet,
 * a recipe). Only items of translated mods of 1.13.2 to 1.20.1 are looked at, or data the loader marked: a native mod may use such a key for itself.
 */
public final class MisplacedTag1201 {
    private MisplacedTag1201() {}

    /** Set by the loader (DataConverter1201) beside old keys it could not convert in a recipe result. */
    static final String MARK = "legacyconnector:old_tag";
    private static final String BLOCK_ENTITY = "BlockEntityTag";
    /** Whether the mod of a registry namespace is a translated one that runs in place. */
    private static final Predicate<String> HOSTED = LegacyCallers::hostedInPlace;
    private static volatile boolean reported;

    /** A stack that was just read. */
    public static void read(ItemStack stack) {
        read(stack, HOSTED);
    }

    static void read(ItemStack stack, Predicate<String> hosted) {
        if (stack.isComponentsPatchEmpty() || stack.isEmpty()) return;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty()) return;
        CompoundTag custom = data.tag;
        if (!custom.contains(MARK) && !(misplaced(stack, custom) && hosted.test(namespace(stack)))) return;
        try {
            CompoundTag all = ItemStackNbt.getTagCopy(stack, MigrateContext.provider());
            if (all == null) all = new CompoundTag();
            all.remove(MARK);
            CompoundTag own = custom.copy();
            own.remove(MARK);
            for (String key : custom.keySet()) if (isOld(stack, key)) own.remove(key);
            if (own.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
            else stack.set(DataComponents.CUSTOM_DATA, CustomData.of(own));
            LiveItemTag.replace(stack, all);
        } catch (RuntimeException e) {
            stack.set(DataComponents.CUSTOM_DATA, data); // nothing is lost: a legacy mod still reads it through the old tag
            if (!reported) {
                reported = true;
                LoggerFactory.getLogger("LegacyConnector/Items").warn("The old item data of {} could not be converted", namespace(stack), e);
            }
        }
    }

    private static String namespace(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
    }

    private static boolean misplaced(ItemStack stack, CompoundTag custom) {
        for (String key : custom.keySet()) if (isOld(stack, key)) return true;
        return false;
    }

    private static boolean isOld(ItemStack stack, String name) {
        ItemTagKeys.Key key = ItemTagKeys.key(name);
        return key != null ? key.on(stack) : LiveItemTag.routes(stack, name);
    }

    /**
     * The data a block placed from this stack loads ({@code BlockItem.updateCustomBlockEntityTag}), {@code component} being the stack's block entity data.
     * An item that is no block item places a block too (it hands its own stack to that method): its {@code BlockEntityTag} names no block entity, so it
     * could not become the component, and 1.20.1 loaded it just the same.
     */
    public static CustomData placed(ItemStack stack, CustomData component) {
        return placed(stack, component, HOSTED);
    }

    static CustomData placed(ItemStack stack, CustomData component, Predicate<String> hosted) {
        if (!component.isEmpty()) return component;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !(data.tag.get(BLOCK_ENTITY) instanceof CompoundTag tag) || tag.isEmpty() || !hosted.test(namespace(stack))) return component;
        return CustomData.of(tag);
    }

    /** The {@code Items} a destroyed shulker box item held in its block entity data; null when there are none. */
    public static Iterable<ItemStack> destroyedContents(ItemStack stack) {
        CompoundTag tag = ItemStackNbt.blockEntityTag(stack);
        if (tag == null || !org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "Items", Tag.TAG_LIST)) return null;
        return ItemStackNbt.containerOf(org.kylebeep.legacyconnector.core.OldNbt.list(tag, "Items", Tag.TAG_COMPOUND)).nonEmptyItemsCopy();
    }
}
