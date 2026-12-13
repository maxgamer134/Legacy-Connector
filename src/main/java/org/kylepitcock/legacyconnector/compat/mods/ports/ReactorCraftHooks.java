package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** MOD-SPECIFIC: runtime side of the ReactorCraft fixes ({@code loader/.../compat/ports/ReactorCraftFixes}). */
public final class ReactorCraftHooks {
    private static final String CONTROL_ROD = "Reika.ReactorCraft.TileEntities.Fission.TileEntityControlRod";

    private ReactorCraftHooks() {}

    /** Tritium lamp: the age of a lit lamp; a lamp that was never lit (no creation time) does not age. */
    public static long lampAge(long now, long created) {
        return created == 0L ? 0L : now - created;
    }

    /**
     * Heat pipe to a RotaryCraft heat part (BUGS.md #2563): moves {@code heat} (energy, negative to take heat out) into the part as degrees on
     * top of its own temperature and returns the energy that really moved. 1.7.10 set the part to ambient + the moved degrees, wiping the heat
     * the part already had, so the pipe never warmed a machine past a few degrees.
     */
    public static double heatMove(Object part, double heat) {
        if (part == null) return 0;
        double perDegree = ((Number) Reflect.invoke(part, "heatEnergyPerDegree", new Class<?>[0])).doubleValue();
        if (!(perDegree > 0)) return 0;
        int degrees = (int) (heat / perDegree);
        if (degrees == 0) return 0;
        int now = ((Number) Reflect.invoke(part, "getTemperature", new Class<?>[0])).intValue();
        Reflect.invoke(part, "setTemperature", new Class<?>[] {int.class}, now + degrees);
        return degrees * perDegree;
    }

    private record Size(long time, int beds) {}

    private static final Map<Object, Size> PEBBLE_SIZES = new WeakHashMap<>();

    /**
     * Pebble bed reactor size (BUGS.md #2559): the number of beds linked to this one (a bed links every bed within 3 blocks of it, as 1.7.10
     * merged them; loaded positions only, at most 1024), counted fresh by flood fill. 1.7.10 kept the merged arrangement in a cache that was
     * never split again when a bed was removed, so a broken-up reactor kept the size (and the heat) of the old one. The count is shared by the
     * beds found and reused for 2 seconds, as in the hand port.
     */
    public static int pebbleSize(Object bed) {
        if (!(bed instanceof TileEntity te) || te.worldObj == null) return 1;
        World world = te.worldObj;
        long now = world.getTotalWorldTime();
        synchronized (PEBBLE_SIZES) {
            Size s = PEBBLE_SIZES.get(bed);
            if (s != null && now - s.time >= 0 && now - s.time < 40) return s.beds;
        }
        Class<?> type = bed.getClass();
        Set<Long> seen = new HashSet<>();
        ArrayDeque<int[]> open = new ArrayDeque<>();
        List<Object> found = new ArrayList<>();
        open.add(new int[] {te.xCoord, te.yCoord, te.zCoord});
        seen.add(key(te.xCoord, te.yCoord, te.zCoord));
        while (!open.isEmpty() && found.size() < 1024) {
            int[] p = open.poll();
            TileEntity at = p[0] == te.xCoord && p[1] == te.yCoord && p[2] == te.zCoord ? te : world.getTileEntity(p[0], p[1], p[2]);
            if (at == null || at.getClass() != type) continue;
            found.add(at);
            for (int dx = -3; dx <= 3; dx++) {
                for (int dy = -3; dy <= 3; dy++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        int x = p[0] + dx, y = p[1] + dy, z = p[2] + dz;
                        if (seen.add(key(x, y, z)) && world.blockExists(x, y, z)) open.add(new int[] {x, y, z});
                    }
                }
            }
        }
        int beds = Math.max(1, found.size());
        synchronized (PEBBLE_SIZES) {
            Size s = new Size(now, beds);
            for (Object b : found) PEBBLE_SIZES.put(b, s);
        }
        return beds;
    }

    private static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    /**
     * ReactorControlLayout (BUGS.md #3108, #1430): the control rod stored at {@code loc}, read live from the world. The layout's rod cache is
     * rebuilt from NBT on the client with server-side lookups, so the client's copy held nulls (the CPU screen showed no rods) and the
     * server's copy kept rods that had been broken or unloaded (SCRAM and the retract-all button crashed on them). Null when the layout has no
     * rod there or the rod is gone; when no world can be found (a client asking for a layout without a world) the cached value is kept.
     */
    public static Object liveRod(Object cache, Object loc, World world) {
        if (cache == null || loc == null) return null;
        if (!Boolean.TRUE.equals(Reflect.invoke(cache, "containsKey", new Class<?>[] {loc.getClass()}, loc))) return null;
        World w = world != null ? world : (World) Reflect.invoke(loc, "getWorld", new Class<?>[0]);
        if (w == null) return Reflect.invoke(cache, "get", new Class<?>[] {loc.getClass()}, loc);
        int x = (Integer) Reflect.get(loc, "xCoord"), y = (Integer) Reflect.get(loc, "yCoord"), z = (Integer) Reflect.get(loc, "zCoord");
        if (!w.blockExists(x, y, z)) return null;
        TileEntity te = w.getTileEntity(x, y, z);
        return isControlRod(te) ? te : null;
    }

    /** ReactorControlLayout.getAllRods: the live rods of the layout (see {@link #liveRod}). */
    public static Collection<?> liveRods(Object cache) {
        List<Object> out = new ArrayList<>();
        if (cache == null) return out;
        Collection<?> keys = (Collection<?>) Reflect.invoke(cache, "keySet", new Class<?>[0]);
        for (Object loc : new ArrayList<>(keys)) {
            Object rod = liveRod(cache, loc, null);
            if (rod != null) out.add(rod);
        }
        return out;
    }

    /** ReactorControlLayout.SCRAM: drops a rod that still exists. */
    public static void dropRod(Object rod, boolean drop) {
        if (rod != null) Reflect.invoke(rod, "drop", new Class<?>[] {boolean.class}, drop);
    }

    /** ReactorControlLayout.countLoweredRods: whether a rod that still exists is lowered. */
    public static boolean rodActive(Object rod) {
        return rod != null && Boolean.TRUE.equals(Reflect.invoke(rod, "isActive", new Class<?>[0]));
    }

    private static boolean isControlRod(Object te) {
        for (Class<?> c = te == null ? null : te.getClass(); c != null; c = c.getSuperclass()) {
            if (c.getName().equals(CONTROL_ROD)) return true;
        }
        return false;
    }

    /**
     * RadiationEffects.applyEffects (BUGS.md #2157): radiation dosing runs on the server only. 1.7.10 ran it on both sides for contact
     * radiation (radioactive items, contaminated blocks), so the client rolled its own random potion effects and damage that the server never
     * agreed with. The original method was renamed {@code mcc$applyEffects}.
     */
    public static boolean applyEffects(Object self, Object entity, Object intensity) {
        if (!(entity instanceof Entity e)) return false;
        World w = Entity.mcc$get$worldObj(e);
        if (w == null || w.isRemote) return false;
        return Boolean.TRUE.equals(Reflect.invoke(self, "mcc$applyEffects", params(self), entity, intensity));
    }

    private static final Map<Class<?>, Class<?>[]> APPLY_PARAMS = new java.util.concurrent.ConcurrentHashMap<>();

    private static Class<?>[] params(Object self) {
        return APPLY_PARAMS.computeIfAbsent(self.getClass(), c -> {
            for (Class<?> k = c; k != null; k = k.getSuperclass()) {
                for (java.lang.reflect.Method m : k.getDeclaredMethods()) {
                    if (m.getName().equals("mcc$applyEffects") && m.getParameterCount() == 2) return m.getParameterTypes();
                }
            }
            throw new IllegalStateException("no mcc$applyEffects in " + c.getName());
        });
    }

}
