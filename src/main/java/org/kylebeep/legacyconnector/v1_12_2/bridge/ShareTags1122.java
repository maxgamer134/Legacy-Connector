package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.12's share tag: what a stack's NBT looks like on the other side of the network. {@code PacketBuffer.writeItemStack} wrote
 * {@code getNBTShareTag(stack)} (only when {@code isDamageable() || getShareTag()}), and {@code readItemStack} handed the received tag to
 * {@code readNBTShareTag(stack, nbt)}. Mods hide data from clients or reshape it this way. In 1.21.1 a stack crosses the network through
 * {@code ItemStack.OPTIONAL_STREAM_CODEC} as its component patch; for a hosted item whose class changes either side, the components that
 * come from the stack's NBT are written from the share tag, and the received ones are what the mod's {@code readNBTShareTag} makes of them.
 * The stack's other components (its subtype, damage, anything not from its NBT) cross unchanged. Like 1.12, nothing happens on an
 * in-memory (single-player) connection, which does not encode packets.
 */
public final class ShareTags1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Items");
    private static final Map<Class<?>, Boolean> WRITES = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Boolean> READS = new ConcurrentHashMap<>();
    private static int failures;

    private ShareTags1122() {}

    static Item legacy(net.minecraft.world.item.Item modern) {
        if (modern instanceof Legacy1122Item i) return i.legacy();
        if (modern instanceof Legacy1122BlockItem b) return b.legacy();
        return null;
    }

    /** The item changes what is sent (overrides getNBTShareTag or getShareTag). */
    static boolean writesOwnTag(Item item) {
        return item != null && WRITES.computeIfAbsent(item.getClass(), c -> Legacy1122BlockCore.overrides(item, "getNBTShareTag", legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class)
                || Legacy1122BlockCore.overrides(item, "getShareTag"));
    }

    /** The item changes what is kept of a received tag (overrides readNBTShareTag). */
    static boolean readsOwnTag(Item item) {
        return item != null && READS.computeIfAbsent(item.getClass(), c -> Legacy1122BlockCore.overrides(item, "readNBTShareTag",
                legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class, NBTTagCompound.class));
    }

    /** The tag a mod's own packet carries for a stack ({@code PacketBuffer.writeItemStack}), as Forge 1.12.2 wrote it. */
    public static NBTTagCompound sentTag(Item item, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return item.isDamageable() || item.getShareTag() ? item.getNBTShareTag(stack) : null;
    }

    /** The component patch to send for a stack (its own patch unless its item writes its own share tag). */
    public static DataComponentPatch outgoing(ItemStack stack, DataComponentPatch original) {
        Item item = stack == null || stack.isEmpty() ? null : legacy(stack.getItem());
        if (!writesOwnTag(item)) return original;
        try {
            var legacyStack = Stacks1122.fromModern(stack);
            NBTTagCompound share = sentTag(item, legacyStack);
            var shared = legacyStack.copy();
            shared.setTagCompound(share == null ? null : share.copy());
            return replaceTagComponents(stack, legacyStack, shared, original);
        } catch (RuntimeException | LinkageError e) {
            if (failures++ < 3) LOG.warn("The share tag of {} could not be made; the stack is sent whole: {}", item.getClass().getName(), e.toString());
            return original;
        }
    }

    /** A received stack, after its item's readNBTShareTag (the stack itself unless the item reads its own share tag). */
    public static ItemStack incoming(ItemStack stack) {
        Item item = stack == null || stack.isEmpty() ? null : legacy(stack.getItem());
        if (!readsOwnTag(item)) return stack;
        try {
            var legacyStack = Stacks1122.fromModern(stack);
            NBTTagCompound received = legacyStack.getTagCompound();
            var kept = legacyStack.copy();
            kept.setTagCompound(null);
            item.readNBTShareTag(kept, received == null ? null : received.copy());
            var patch = replaceTagComponents(stack, legacyStack, kept, stack.getComponentsPatch());
            return new ItemStack(stack.typeHolder(), stack.getCount(), patch);
        } catch (RuntimeException | LinkageError e) {
            if (failures++ < 3) LOG.warn("readNBTShareTag of {} failed; the stack is kept as received: {}", item.getClass().getName(), e.toString());
            return stack;
        }
    }

    /**
     * The patch of {@code modern} with the components that come from its legacy NBT taken from {@code replacement} (the same legacy stack
     * with other NBT). Which components come from the NBT: those that differ between the stack converted with its NBT, with the
     * replacement's, and with none.
     */
    static DataComponentPatch replaceTagComponents(ItemStack modern, legacyconnector.v1_12_2.net.minecraft.item.ItemStack legacyStack,
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack replacement, DataComponentPatch original) {
        var bareLegacy = legacyStack.copy();
        bareLegacy.setTagCompound(null);
        var bareModern = Stacks1122.toModern(bareLegacy);
        var fullModern = Stacks1122.toModern(legacyStack);
        var newModern = Stacks1122.toModern(replacement);
        if (bareModern.getItem() != modern.getItem() || newModern.getItem() != modern.getItem()) return original;
        var bare = bareModern.getComponentsPatch();
        var full = fullModern.getComponentsPatch();
        var next = newModern.getComponentsPatch();
        Set<DataComponentType<?>> fromTag = new HashSet<>();
        differing(full, bare, fromTag);
        differing(next, bare, fromTag);
        var out = DataComponentPatch.builder();
        for (var e : original.entrySet()) {
            if (!fromTag.contains(e.getKey())) put(out, e.getKey(), e.getValue());
        }
        for (var e : next.entrySet()) {
            if (fromTag.contains(e.getKey())) put(out, e.getKey(), e.getValue());
        }
        return out.build();
    }

    private static void differing(DataComponentPatch a, DataComponentPatch b, Set<DataComponentType<?>> out) {
        for (var e : a.entrySet()) if (!Objects.equals(e.getValue(), b.getPatch(e.getKey()))) out.add(e.getKey());
        for (var e : b.entrySet()) if (!Objects.equals(e.getValue(), a.getPatch(e.getKey()))) out.add(e.getKey());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void put(DataComponentPatch.Builder out, DataComponentType type, Optional<?> value) {
        if (value.isPresent()) out.set(type, value.get());
        else out.remove(type);
    }
}
