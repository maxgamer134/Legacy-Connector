package org.kylepitcock.legacyconnector.compat.mods.ports;

import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;

/** MOD-SPECIFIC: runtime side of the Thermal Dynamics fixes ({@code loader/.../compat/ports/ThermalDynamicsFixes}). */
public final class ThermalDynamicsHooks {
    private ThermalDynamicsHooks() {}

    /** EntityTransport: the position just read, or none when the save had no position. */
    public static Object transportPos(NBTTagCompound tag, Object read) {
        return tag.hasKey("posx") ? read : null;
    }

    // ------------------------------------------------------------------ ItemGrid.toTick, per grid

    /**
     * The servo sends each item grid runs after its nodes ticked, one list per grid (1.7.10's {@code ItemGrid.toTick} was static, shared by
     * every grid in every world). Weak keys: a grid that is dropped (destroyAndRecreate) takes its list along. MultiBlockGrid keeps
     * Object's identity equals.
     */
    private static final java.util.Map<Object, java.util.ArrayList<Object>> TO_TICK = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** Set once ItemGrid's patched class initialises, so servos queue on the per-grid lists only when the grids read them. */
    private static volatile boolean itemGridPatched;

    /** ItemGrid.&lt;clinit&gt; (patched): the grids read their own lists. */
    public static void itemGridPatched() {
        itemGridPatched = true;
    }

    /** ItemGrid.tickGrid: this grid's send list (in place of the static {@code toTick}). */
    public static java.util.ArrayList<Object> gridToTick(Object grid) {
        return TO_TICK.computeIfAbsent(grid, g -> new java.util.ArrayList<>());
    }

    /**
     * ServoItem.tick(0): the list its send is queued on, its own item grid's. A servo without a grid queues nowhere (1.7.10's static list
     * had some other grid run it); while ItemGrid is unpatched the static list stays.
     */
    @SuppressWarnings("unchecked")
    public static java.util.ArrayList<Object> servoToTick(Object servo) {
        Object duct = Reflect.get(servo, "itemDuct");
        Object grid = duct == null ? null : Reflect.get(duct, "internalGrid");
        if (grid == null) return new java.util.ArrayList<>();
        if (itemGridPatched) return gridToTick(grid);
        try {
            return (java.util.ArrayList<Object>) Reflect.field(grid.getClass(), "toTick").get(null);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** TileTransportDuctCrossover.openGui: the next direction of the link search, or -1 (give up) after 100000 steps. */
    public static byte crossoverStep(byte next, int steps) {
        return steps >= 100000 ? (byte) -1 : next;
    }

    /** FilterLogic: the saved flag byte, or the filter's current (default) flags when the save had none. */
    public static byte filterFlags(NBTTagCompound tag, String key, Object filter) {
        if (tag.hasKey(key)) return tag.getByte(key);
        boolean[] flags = (boolean[]) Reflect.get(filter, "flags");
        int b = 0;
        for (int i = 0; i < flags.length && i < 8; i++) if (flags[i]) b |= 1 << i;
        return (byte) b;
    }
}
