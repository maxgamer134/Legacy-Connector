package org.kylebeep.legacyconnector.compat.forestry.machines;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The hosted 1.7.10 IndustrialCraft 2's own energy classes; Forestry 4's two EU machines exist only with that mod. */
final class Ic2Energy implements EuStore {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forestry");
    private static Class<?> sink, source;
    private static Object itemManager;
    private static Method itemCharge;

    private final TileEntity part;

    private Ic2Energy(TileEntity part) {
        this.part = part;
    }

    /** Finds the classes; false without them. */
    static boolean present() {
        if (sink != null) return true;
        var mod = LegacyMods.byLegacyId("IC2", "1.7.10");
        if (mod == null || mod.instance == null) return false;
        try {
            ClassLoader loader = mod.instance.getClass().getClassLoader();
            Class<?> in = Class.forName("ic2.api.energy.prefab.BasicSink", true, loader), out = Class.forName("ic2.api.energy.prefab.BasicSource", true, loader);
            constructor(in);
            constructor(out);
            source = out;
            sink = in;
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            LOG.warn("IndustrialCraft 2 is there, but not the energy classes Forestry's electrical engine and bio generator use", e);
            return false;
        }
    }

    static EuStore sink(TileEntity owner, double capacity, int tier) {
        return present() ? of(sink, owner, capacity, tier) : null;
    }

    static EuStore source(TileEntity owner, double capacity, int tier) {
        return present() ? of(source, owner, capacity, tier) : null;
    }

    /** Machine, capacity and tier; the sink's capacity is a whole number in some releases of IC2. */
    private static Constructor<?> constructor(Class<?> kind) throws NoSuchMethodException {
        for (Constructor<?> c : kind.getConstructors()) {
            Class<?>[] takes = c.getParameterTypes();
            if (takes.length == 3 && takes[0] == TileEntity.class && (takes[1] == int.class || takes[1] == double.class) && takes[2] == int.class) return c;
        }
        throw new NoSuchMethodException(kind.getName() + "(TileEntity, capacity, tier)");
    }

    private static EuStore of(Class<?> kind, TileEntity owner, double capacity, int tier) {
        try {
            var made = constructor(kind);
            return new Ic2Energy((TileEntity) (made.getParameterTypes()[1] == int.class ? made.newInstance(owner, (int) capacity, tier) : made.newInstance(owner, capacity, tier)));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("IndustrialCraft 2's energy buffer", e);
        }
    }

    /** Whether the item holds EU, as IC2 itself says. */
    static boolean charged(ItemStack stack) {
        if (stack == null || !present()) return false;
        try {
            if (itemManager == null) {
                Class<?> electric = Class.forName("ic2.api.item.ElectricItem", true, sink.getClassLoader());
                itemManager = electric.getField("manager").get(null);
                if (itemManager == null) return false;
                itemCharge = Class.forName("ic2.api.item.IElectricItemManager", true, sink.getClassLoader()).getMethod("getCharge", ItemStack.class);
            }
            return ((Number) itemCharge.invoke(itemManager, stack)).doubleValue() > 0;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private Object call(String name, Object... args) {
        for (Method m : Declared.publicMethods(part.getClass())) {
            if (!m.getName().equals(name) || m.getParameterCount() != args.length || !fits(m.getParameterTypes(), args)) continue;
            try {
                return m.invoke(part, args);
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException r) throw r;
                throw new IllegalStateException(name, e.getCause());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(name, e);
            }
        }
        throw new IllegalStateException(part.getClass().getName() + " has no " + name + " for " + Arrays.toString(args));
    }

    private static boolean fits(Class<?>[] wanted, Object[] args) {
        for (int i = 0; i < args.length; i++) {
            if (wanted[i] == double.class ? !(args[i] instanceof Double || args[i] instanceof Integer) : wanted[i] == int.class ? !(args[i] instanceof Integer) : !wanted[i].isInstance(args[i])) return false;
        }
        return true;
    }

    @Override
    public double stored() {
        return ((Number) call("getEnergyStored")).doubleValue();
    }

    @Override
    public double free() {
        return ((Number) call("getFreeCapacity")).doubleValue();
    }

    /** A whole number in some releases of IC2, as in the constructor; an int fits both. */
    @Override
    public void capacity(int eu) {
        call("setCapacity", eu);
    }

    @Override
    public boolean canUse(double eu) {
        return (Boolean) call("canUseEnergy", eu);
    }

    @Override
    public boolean use(double eu) {
        return (Boolean) call("useEnergy", eu);
    }

    @Override
    public void add(double eu) {
        call("addEnergy", eu);
    }

    @Override
    public void discharge(ItemStack stack, int most) {
        call("discharge", stack, most);
    }

    @Override
    public void show(double eu) {
        call("setEnergyStored", eu);
    }

    @Override
    public void tick() {
        part.updateEntity();
    }

    @Override
    public void invalidate() {
        part.invalidate();
    }

    @Override
    public void unload() {
        part.onChunkUnload();
    }

    @Override
    public void read(NBTTagCompound tag) {
        part.readFromNBT(tag);
    }

    /** IC2's part is a tile entity of its own here: its id and place are not the machine's. */
    @Override
    public void write(NBTTagCompound tag) {
        NBTTagCompound own = new NBTTagCompound();
        part.writeToNBT(own);
        Parts.copy(own, tag);
    }
}
