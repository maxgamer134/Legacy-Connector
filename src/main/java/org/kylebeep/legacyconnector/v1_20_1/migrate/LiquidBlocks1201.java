package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.18.2 to 1.20.1 liquid blocks took their fluid as a supplier and read it when first needed; 1.21.1's {@code LiquidBlock} takes the fluid itself
 * and builds its fluid states in the constructor. A supplier that answers when the block is built gives its fluid at once (1.20.1 and 1.19.2: fluids
 * register before blocks). One that does not (Forge 40 fired the block event first, so a 1.18.2 mod's fluid does not exist yet) builds the block on a
 * placeholder fluid; the supplier is held and the real fluid and its states are written into the block once it answers (the next register event).
 * <p>
 * Buckets are the same: Forge 1.14.4 to 1.20.1's {@code BucketItem(Supplier, Properties)} kept the supplier and asked it when the bucket was used, so a mod
 * may build its bucket in its own constructor, long before any fluid is registered.
 */
public final class LiquidBlocks1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forge1201");
    /** The supplier whose fluid was not there, between {@link #fluidOf} or {@link #bucketFluid} and the end of the constructor it feeds. */
    private static final ThreadLocal<Supplier<?>> UNRESOLVED = new ThreadLocal<>();
    private static final List<Object[]> PENDING = new ArrayList<>();

    private LiquidBlocks1201() {}

    /** The argument of {@code new LiquidBlock(Supplier, Properties)} (stage D row, through {@code EntityCompat.fluidOf}). */
    public static FlowingFluid fluidOf(Supplier<? extends FlowingFluid> fluid) {
        // a fluid that is still being built (Immersive Engineering 1.16 builds its block inside the fluid's constructor, before the flowing fluid
        // exists): Forge 1.16 to 1.20.1 read the fluid's states when the block first needed them, 1.21.1's constructor reads them at once
        if (fluidsPending()) { // a 1.18.2 or older mod's fluid event comes after the blocks: not asked until then
            UNRESOLVED.set(fluid);
            return net.minecraft.world.level.material.Fluids.WATER;
        }
        return resolveReadyOr(fluid, LiquidBlocks1201::ready, () -> net.minecraft.world.level.material.Fluids.WATER);
    }

    /** The argument of {@code new BucketItem(Supplier, Properties)} (stage D row, through {@code EntityCompat.bucketFluid}) and of a mob bucket. */
    public static Fluid bucketFluid(Supplier<? extends Fluid> fluid) {
        if (fluidsPending()) { // as for a block: a supplier that remembers its first answer would keep the missing fluid
            UNRESOLVED.set(fluid);
            return net.minecraft.world.level.material.Fluids.WATER;
        }
        return LiquidBlocks1201.<Fluid>resolveOr(fluid, () -> net.minecraft.world.level.material.Fluids.WATER);
    }

    private static boolean fluidsPending() {
        return org.kylebeep.legacyconnector.v1_18_2.Registry1182.legacyEventPending(net.minecraft.core.registries.Registries.FLUID);
    }

    /** {@link #resolveOr} where a value that is not {@code ready} yet counts as not there: the block waits for it as for a missing one. */
    static <F> F resolveReadyOr(Supplier<? extends F> supplier, java.util.function.Predicate<? super F> ready, Supplier<? extends F> placeholder) {
        return resolveOr(() -> {
            F f = supplier.get();
            return f == null || ready.test(f) ? f : null;
        }, placeholder);
    }

    /** Whether the fluid answers its source and flowing forms, which the {@code LiquidBlock} constructor builds its states from. */
    static boolean ready(FlowingFluid fluid) {
        try {
            return fluid.getSource() != null && fluid.getFlowing() != null;
        } catch (RuntimeException e) {
            return false; // a fluid whose forms are registry objects not registered yet
        }
    }

    /** The supplier's value, or the placeholder (the supplier then waits for the constructor's end, {@link #takeUnresolved}). */
    static <F> F resolveOr(Supplier<? extends F> supplier, Supplier<? extends F> placeholder) {
        F value;
        try {
            value = supplier.get();
        } catch (RuntimeException e) {
            value = null; // a registry object of a fluid not registered yet
        }
        if (value != null) return value;
        UNRESOLVED.set(supplier);
        return placeholder.get();
    }

    /** The supplier {@link #resolveOr} put aside on this thread, once (the end of the {@code LiquidBlock} constructor takes it). */
    static Supplier<?> takeUnresolved() {
        Supplier<?> s = UNRESOLVED.get();
        if (s != null) UNRESOLVED.remove();
        return s;
    }

    /** End of a {@code LiquidBlock} or {@code BucketItem} constructor (mixins): one built on the placeholder waits for its fluid. */
    public static void constructed(Object made) {
        Supplier<?> supplier = takeUnresolved();
        if (supplier != null) await(made, supplier);
    }

    /**
     * A write of Forge's private {@code supplier} through a looked-up field (access row), and the end of {@link #constructed}: the block waits for its fluid.
     * A library builds its liquid blocks on water and writes the supplier afterwards.
     */
    public static void hold(LiquidBlock block, Supplier<?> supplier) {
        if (supplier != null) await(block, supplier);
    }

    private static void await(Object made, Supplier<?> supplier) {
        synchronized (PENDING) {
            PENDING.removeIf(p -> p[0] == made);
            PENDING.add(new Object[] {made, supplier});
        }
    }

    /** A read of {@code supplier} (access row): the supplier waiting for its fluid, else the fluid the block has. */
    public static Supplier<?> supplier(LiquidBlock block) {
        synchronized (PENDING) {
            for (Object[] p : PENDING) if (p[0] == block) return (Supplier<?>) p[1];
        }
        return () -> block.fluid;
    }

    /** {@code bucket.getFluid()}: Forge asked the supplier at each call, so a bucket that still waits asks its own; the fluid it has when that has no answer. */
    public static Fluid fluidOf(BucketItem bucket) {
        Supplier<?> waiting = null;
        synchronized (PENDING) {
            for (Object[] p : PENDING) if (p[0] == bucket) waiting = (Supplier<?>) p[1];
        }
        if (waiting == null) return bucket.content;
        try {
            return waiting.get() instanceof Fluid f ? f : bucket.content;
        } catch (RuntimeException e) {
            return bucket.content; // not registered yet
        }
    }

    /** Writes the fluid of every waiting block and bucket whose supplier answers now; the others wait for the next call. */
    public static void resolvePending() {
        if (fluidsPending()) return;
        List<Object[]> todo;
        synchronized (PENDING) {
            if (PENDING.isEmpty()) return;
            todo = new ArrayList<>(PENDING);
        }
        List<Object[]> done = new ArrayList<>();
        for (Object[] p : todo) {
            Object fluid;
            try {
                fluid = ((Supplier<?>) p[1]).get();
            } catch (RuntimeException | LinkageError e) {
                continue; // not registered yet
            }
            try {
                if (p[0] instanceof BucketItem bucket) {
                    if (!(fluid instanceof Fluid f)) continue;
                    setContent(bucket, f);
                } else {
                    if (!(fluid instanceof FlowingFluid flowing) || !ready(flowing)) continue;
                    setFluid((LiquidBlock) p[0], flowing);
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("{}: its fluid could not be set: {}", p[0], e.toString());
            }
            done.add(p);
        }
        synchronized (PENDING) {
            for (Iterator<Object[]> it = PENDING.iterator(); it.hasNext(); ) if (done.contains(it.next())) it.remove();
        }
    }

    /** The only thing the 1.21.1 constructor of a bucket does with its fluid. */
    static void setContent(BucketItem bucket, Fluid fluid) throws ReflectiveOperationException {
        Field f = BucketItem.class.getDeclaredField("content");
        f.setAccessible(true);
        f.set(bucket, fluid);
    }

    /** What the 1.21.1 constructor does with its fluid: the field and the source, flowing and falling states. */
    @SuppressWarnings("unchecked")
    static void setFluid(LiquidBlock block, FlowingFluid fluid) throws ReflectiveOperationException {
        Field f = LiquidBlock.class.getDeclaredField("fluid");
        f.setAccessible(true);
        f.set(block, fluid);
        Field c = LiquidBlock.class.getDeclaredField("stateCache");
        c.setAccessible(true);
        List<FluidState> cache = (List<FluidState>) c.get(block);
        cache.clear();
        cache.add(fluid.getSource(false));
        for (int i = 1; i < 8; i++) cache.add(fluid.getFlowing(8 - i, false));
        cache.add(fluid.getFlowing(8, true));
    }
}
