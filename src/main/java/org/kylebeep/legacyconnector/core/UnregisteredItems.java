package org.kylebeep.legacyconnector.core;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201;

/**
 * An item a hosted old mod built and never registered. Up to 1.20.1 a stack of it was saved as {@code minecraft:air}, so the slot was empty after the next
 * load and nothing else was lost. 1.21.1 throws instead, and the chest, the entity or the player's file that holds it is not saved at all. Such a stack is
 * saved as the old games did; an item of a present mod keeps the game's own rule.
 *
 * <p>A player is sent air in its place, as in the old games (1.12.2: a number below 0, 1.20.1: the registry's air). That is an empty slot, but 1.21.1 refuses
 * air where a packet must have an item (a recipe's result, a trade, a bundle, a message) and the connection closes, again at each new try: there a barrier is
 * sent, or the list goes without it. Compared with another item it stops the server, see {@link #comparedAs}. The server's own stack stays what it is.
 */
public final class UnregisteredItems {
    private static final Set<Class<?>> REPORTED = ConcurrentHashMap.newKeySet();
    private static final AtomicInteger NUMBER = new AtomicInteger();
    private static final Map<Item, ResourceKey<Item>> COMPARED_AS = Collections.synchronizedMap(new WeakHashMap<>());

    private UnregisteredItems() {}

    /** Whether the stack's item has no name to be saved by and comes from a hosted old mod. Logged once per class. */
    public static boolean lost(ItemStack stack) {
        return !stack.isEmpty() && lost(stack.getItem());
    }

    /** The same for an item without a stack. */
    public static boolean lost(Item item) {
        if (BuiltInRegistries.ITEM.getResourceKey(item).isPresent()) return false;
        String mod = LoadGuard1201.builderOf(item), version = LegacyCallers.builtBy(item);
        if (mod == null && version.isEmpty()) return false;
        if (REPORTED.add(item.getClass()))
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Items").warn("An item that was never registered ({}, of {}) is saved as air and shown to players as an empty slot, as its own version of the "
                    + "game did; what lies beside it is kept", item.getClass().getName(), mod != null ? mod : "a " + version + " mod");
        return true;
    }

    /** What the old games wrote for it, beside what the caller has put into the tag (its slot). */
    public static Tag air(ItemStack stack, Tag into) {
        CompoundTag tag = into instanceof CompoundTag begun ? begun.copy() : new CompoundTag();
        tag.putString("id", "minecraft:air");
        tag.putInt("count", stack.getCount());
        return tag;
    }

    /** What a packet that must have an item is written with. */
    public static ItemStack shown(ItemStack stack) {
        return lost(stack) ? new ItemStack(Items.BARRIER) : stack;
    }

    /** Whether {@code entry} is such an item, or the holder of one. */
    public static boolean lostEntry(Object entry) {
        if (entry instanceof Holder<?> holder) {
            try {
                entry = holder.value(); // the holder of an item never registered has its value, only no key
            } catch (IllegalStateException e) {
                return false;
            }
        }
        return entry instanceof Item item && lost(item);
    }

    /**
     * The key an item without one is compared by: its own, equal to no other. Only for comparing, it is never written. While items are still registered the
     * game's own refusal stays: the item may get its real key yet, and what was sorted by this one would not be found again.
     */
    public static ResourceKey<?> comparedAs(Holder.Reference<?> holder) {
        if (BuiltInRegistries.ITEM instanceof MappedRegistry<?> items && items.frozen && lostEntry(holder)) {
            return COMPARED_AS.computeIfAbsent((Item) holder.value(), item -> ResourceKey.create(Registries.ITEM,
                    ResourceLocation.fromNamespaceAndPath("legacyconnector", "unregistered/" + NUMBER.incrementAndGet())));
        }
        return holder.key();
    }

    /** The codec of a list whose entries have no slot number: the game's reader refuses the whole list for one entry of air, so such a stack is left out. */
    public static Codec<List<ItemStack>> withoutThem(Codec<List<ItemStack>> stacks) {
        return stacks.xmap(read -> read, UnregisteredItems::others);
    }

    /** The same for a packet. */
    public static <B extends ByteBuf> StreamCodec<B, List<ItemStack>> withoutThem(StreamCodec<B, List<ItemStack>> stacks) {
        return stacks.map(read -> read, UnregisteredItems::others);
    }

    private static List<ItemStack> others(List<ItemStack> stacks) {
        return stacks.stream().noneMatch(UnregisteredItems::lost) ? stacks : stacks.stream().filter(s -> !lost(s)).toList();
    }
}
