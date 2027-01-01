package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.18.2 to 1.20.1 stairs could take their base block as a supplier, kept in the private field {@code stateSupplier} and read when first needed;
 * mods built a stair on air and set that field by reflection ({@code ObfuscationReflectionHelper.setPrivateValue}) when the base block was not made yet.
 * 1.21.1 stairs keep the base in two final fields. Such a supplier is held here and written into them once the block registry has had its event (the
 * next register event), when the base block exists; until then the stair behaves as on air, as Forge's did before its first read.
 */
public final class StairBases1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forge1201");
    private static final List<Object[]> PENDING = new ArrayList<>();

    private StairBases1201() {}

    /** {@code ObfuscationReflectionHelper.setPrivateValue(cls, instance, value, name)} of a translated mod (stage D row: 1.20.1 and older). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void setPrivateValue(Class cls, Object instance, Object value, String name) {
        instance = ReflectiveFields1201.receiver(instance);
        cls = ReflectiveFields1201.declaring(cls, instance, name);
        if (RecipeFields1201.set(instance, value, name)) return;   // RecipeManager.recipes / byName, fields 1.21.1 does not have
        if ("stateSupplier".equals(name) && instance instanceof StairBlock stair && value instanceof Supplier<?> supplier) {
            hold(stair, supplier);
            return;
        }
        if (ReflectiveFields1201.setVirtual(cls, instance, value, name)) return;
        if (cls != null && name != null && !ReflectiveFields1201.hasField(cls, name)) {
            // a removed game field with an access row: its setter at once (NeoForge's lookup would log the missing name as an error first)
            FieldAccessRows1201.Accessor accessor = FieldAccessRows1201.find(cls, name);
            if (accessor != null) {
                accessor.set(instance, value);
                return;
            }
        }
        try {
            net.neoforged.fml.util.ObfuscationReflectionHelper.setPrivateValue(cls, instance, value, name);
        } catch (net.neoforged.fml.util.ObfuscationReflectionHelper.UnableToFindFieldException e) {
            // a field 1.21.1 no longer has: the setter of its access row, as a direct write and the reflective read get (a 1.18.2 carver's
            // replaceableBlocks, widened with a mod's stone by reflection)
            FieldAccessRows1201.Accessor accessor = FieldAccessRows1201.find(cls, name);
            if (accessor == null) throw e;
            accessor.set(instance, value);
        }
    }

    /** A write of {@code stateSupplier} through a looked-up field (access row). */
    public static void hold(StairBlock stair, Supplier<?> supplier) {
        if (supplier == null) return;
        synchronized (PENDING) {
            PENDING.removeIf(p -> p[0] == stair);
            PENDING.add(new Object[] {stair, supplier});
        }
    }

    /** A read of {@code stateSupplier} (access row): the supplier waiting for its block, else the base the stair has. */
    @SuppressWarnings("unchecked")
    public static Supplier<BlockState> supplier(StairBlock stair) {
        synchronized (PENDING) {
            for (Object[] p : PENDING) if (p[0] == stair) return (Supplier<BlockState>) p[1];
        }
        return () -> stair.baseState;
    }

    /** Writes the base of every held stair whose supplier answers now; the others wait for the next call. */
    public static void resolvePending() {
        List<Object[]> todo;
        synchronized (PENDING) {
            if (PENDING.isEmpty()) return;
            todo = new ArrayList<>(PENDING);
        }
        List<Object[]> done = new ArrayList<>();
        for (Object[] p : todo) {
            try {
                Object state = ((Supplier<?>) p[1]).get();
                if (!(state instanceof BlockState base)) continue;
                setBase((StairBlock) p[0], base);
                done.add(p);
            } catch (RuntimeException | LinkageError e) {
                // the base block is not registered yet: the next register event tries again
            }
        }
        synchronized (PENDING) {
            for (Iterator<Object[]> it = PENDING.iterator(); it.hasNext(); ) if (done.contains(it.next())) it.remove();
        }
    }

    static void setBase(StairBlock stair, BlockState base) {
        try {
            Field state = StairBlock.class.getDeclaredField("baseState");
            Field block = StairBlock.class.getDeclaredField("base");
            state.setAccessible(true);
            block.setAccessible(true);
            state.set(stair, base);
            block.set(stair, base.getBlock());
            // whether a state ticks at random is kept in it since the stair was registered, on air then
            if (base.is(Blocks.MAGMA_BLOCK) || stair.defaultBlockState().isRandomlyTicking() != StairCalls1201.ticksRandomly(base.getBlock(), stair.defaultBlockState()))
                stair.getStateDefinition().getPossibleStates().forEach(BlockState::initCache);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Cannot set the base block of stair {}: {}", stair, e.toString());
        }
    }
}
