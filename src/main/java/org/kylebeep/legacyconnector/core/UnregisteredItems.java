package org.kylebeep.legacyconnector.core;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201;

/**
 * An item a hosted old mod built and never registered. Up to 1.20.1 a stack of it was saved as {@code minecraft:air}, so the slot was empty after the next
 * load and nothing else was lost. 1.21.1 throws instead, and the chest, the entity or the player's file that holds it is not saved at all. Such a stack is
 * saved as the old games did; an item of a present mod keeps the game's own rule.
 */
public final class UnregisteredItems {
    private static final Set<Class<?>> REPORTED = ConcurrentHashMap.newKeySet();

    private UnregisteredItems() {}

    /** Whether the stack's item has no name to be saved by and comes from a hosted old mod. Logged once per class. */
    public static boolean lost(ItemStack stack) {
        if (stack.isEmpty()) return false;
        Item item = stack.getItem();
        if (BuiltInRegistries.ITEM.getResourceKey(item).isPresent()) return false;
        String mod = LoadGuard1201.builderOf(item), version = LegacyCallers.builtBy(item);
        if (mod == null && version.isEmpty()) return false;
        if (REPORTED.add(item.getClass()))
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Items").warn("An item that was never registered ({}, of {}) is saved as air, as its own version of the game did; "
                    + "what lies beside it is kept", item.getClass().getName(), mod != null ? mod : "a " + version + " mod");
        return true;
    }

    /** What the old games wrote for it, beside what the caller has put into the tag (its slot). */
    public static Tag air(ItemStack stack, Tag into) {
        CompoundTag tag = into instanceof CompoundTag begun ? begun.copy() : new CompoundTag();
        tag.putString("id", "minecraft:air");
        tag.putInt("count", stack.getCount());
        return tag;
    }

    /** The codec of a list whose entries have no slot number: the game's reader refuses the whole list for one entry of air, so such a stack is left out. */
    public static Codec<List<ItemStack>> withoutThem(Codec<List<ItemStack>> stacks) {
        return stacks.xmap(read -> read, written -> written.stream().noneMatch(UnregisteredItems::lost) ? written : written.stream().filter(s -> !lost(s)).toList());
    }
}
