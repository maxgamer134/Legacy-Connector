package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;
import org.kylebeep.legacyconnector.core.data.CompatComponents;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge's share tag ({@code IForgeItem.getShareTag} / {@code readShareTag}, 1.13.2 to 1.20.1): what a stack's NBT looks like on the client.
 * The server wrote {@code item.getShareTag(stack)} to the network instead of the stack's tag, and the client handed what arrived to
 * {@code item.readShareTag(stack, tag)}. Mods put capability data into it (Forge never sent {@code ForgeCaps}) or keep data off clients.
 * 1.21.1 has no such methods, so a hosted item's overrides are found by their signature and asked here, from the network form of a stack
 * ({@code ItemStackShareTag1122Mixin}). Only hosted items whose class declares one of the two are touched.
 */
public final class ShareTags1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Items");
    private static final AtomicInteger FAILURES = new AtomicInteger();

    /** Which classes are a translated mod's (replaced by unit tests, which have no mod list). */
    static Predicate<Class<?>> hosted = c -> LoadGuard1201.hostedModOf(c) != null;

    private record Overrides(Method get, Method read) {}

    private static final ClassValue<Overrides> OVERRIDES = new ClassValue<>() {
        @Override
        protected Overrides computeValue(Class<?> type) {
            if (!hosted.test(type)) return new Overrides(null, null);
            return new Overrides(find(type, CompoundTag.class, "getShareTag", ItemStack.class),
                    find(type, void.class, "readShareTag", ItemStack.class, CompoundTag.class));
        }
    };

    private ShareTags1201() {}

    private static Method find(Class<?> type, Class<?> result, String name, Class<?>... args) {
        try {
            Method m = Declared.publicMethod(type, name, args);
            if (m.getReturnType() != result) return null;
            ReflectionCompat.setAccessible(m, true);
            return m;
        } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** A translated mod's override of a Forge method that 1.21.1 lacks, by its signature; null for another class or without one. */
    static Method hosted(Class<?> type, Class<?> result, String name, Class<?>... args) {
        return hosted.test(type) ? find(type, result, name, args) : null;
    }

    // ------------------------------------------------------------------ the network

    /**
     * Whether this thread writes for the server side of a connection: always on a dedicated server; beside a client, the server's own threads
     * ({@code Server thread}, {@code Netty Server IO}).
     */
    public static boolean serverSide() {
        return FMLEnvironment.getDist() == Dist.DEDICATED_SERVER || Thread.currentThread().getName().contains("Server");
    }

    /** The component patch to send to a client for a stack: {@code original} unless its item writes its own share tag. */
    public static DataComponentPatch outgoing(ItemStack stack, DataComponentPatch original) {
        if (stack == null || stack.isEmpty()) return original;
        Method get = OVERRIDES.get(stack.getItem().getClass()).get();
        if (get == null || !serverSide()) return original;
        return shared(stack, original);
    }

    /** {@link #outgoing} without the side test. The stack itself is left alone: the mod is asked about a copy, and a copy takes its answer. */
    static DataComponentPatch shared(ItemStack stack, DataComponentPatch original) {
        Method get = OVERRIDES.get(stack.getItem().getClass()).get();
        if (get == null) return original;
        try {
            CompoundTag share = (CompoundTag) get.invoke(stack.getItem(), stack.copy());
            ItemStack out = stack.copy();
            ItemStackNbt.setTag(out, share == null ? null : share.copy());
            DataComponentPatch patch = out.getComponentsPatch();
            // Forge did not send capability data: what a client may see of it is in the share tag
            if (!CompatComponents.FORGE_CAPS.isBound()) return patch;
            var caps = CompatComponents.FORGE_CAPS.get();
            return patch.forget(t -> t == caps);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            warn("getShareTag", stack, e);
            return original;
        }
    }

    /** A stack a client received, after its item's {@code readShareTag} (the stack itself unless the item has its own). */
    public static ItemStack incoming(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return stack;
        if (OVERRIDES.get(stack.getItem().getClass()).read() == null || serverSide()) return stack;
        return read(stack);
    }

    /** {@link #incoming} without the side test: the item reads the received tag into a stack that has none yet, as on 1.20.1. */
    static ItemStack read(ItemStack stack) {
        Method read = OVERRIDES.get(stack.getItem().getClass()).read();
        if (read == null) return stack;
        try {
            CompoundTag received = ItemStackNbt.getTag(stack);
            CompoundTag copy = received == null ? null : received.copy();
            ItemStack kept = stack.copy();
            ItemStackNbt.setTag(kept, null);
            read.invoke(kept.getItem(), kept, copy);
            return kept;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            warn("readShareTag", stack, e);
            return stack;
        }
    }

    // ------------------------------------------------------------------ calls in mod code

    /** What Forge 1.20.1's {@code FriendlyByteBuf.writeItem} wrote of a stack: one with the tag its item shares, on either side. */
    static ItemStack written(ItemStack stack) {
        if (OVERRIDES.get(stack.getItem().getClass()).get() == null) return stack;
        return new ItemStack(stack.getItemHolder(), stack.getCount(), shared(stack, stack.getComponentsPatch()));
    }

    /** {@code item.getShareTag(stack)}. */
    public static CompoundTag getShareTag(Item item, ItemStack stack) {
        Method get = OVERRIDES.get(item.getClass()).get();
        if (get != null) {
            try {
                return (CompoundTag) get.invoke(item, stack);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                warn("getShareTag", stack, e);
            }
        }
        return ItemStackNbt.getTag(stack);
    }

    /** {@code item.readShareTag(stack, tag)}. */
    public static void readShareTag(Item item, ItemStack stack, CompoundTag tag) {
        Method read = OVERRIDES.get(item.getClass()).read();
        if (read != null) {
            try {
                read.invoke(item, stack, tag);
                return;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                warn("readShareTag", stack, e);
            }
        }
        ItemStackNbt.setTag(stack, tag);
    }

    private static void warn(String method, ItemStack stack, Throwable e) {
        Throwable cause = e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e;
        if (FAILURES.getAndIncrement() < 5) LOG.warn("{} of {} failed; the stack is sent as it is: {}", method, stack.getItem().getClass().getName(), cause.toString());
    }
}
