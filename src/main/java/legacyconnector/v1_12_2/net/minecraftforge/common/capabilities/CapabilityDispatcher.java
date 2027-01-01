package legacyconnector.v1_12_2.net.minecraftforge.common.capabilities;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.INBTSerializable;

/**
 * Forge: the capabilities attached to an object (AttachCapabilitiesEvent's providers, and a parent provider), asked in order; the
 * serializable ones are saved under their names.
 */
public final class CapabilityDispatcher implements INBTSerializable<NBTTagCompound>, ICapabilityProvider {
    private final ICapabilityProvider[] caps;
    private final INBTSerializable<NBTBase>[] writers;
    private final String[] names;

    public CapabilityDispatcher(Map<ResourceLocation, ICapabilityProvider> list) {
        this(list, null);
    }

    @SuppressWarnings("unchecked")
    public CapabilityDispatcher(Map<ResourceLocation, ICapabilityProvider> list, ICapabilityProvider parent) {
        List<ICapabilityProvider> lstCaps = new ArrayList<>();
        List<INBTSerializable<NBTBase>> lstWriters = new ArrayList<>();
        List<String> lstNames = new ArrayList<>();
        if (parent != null) {
            lstCaps.add(parent);
            if (parent instanceof INBTSerializable<?> s) {
                lstWriters.add((INBTSerializable<NBTBase>) s);
                lstNames.add("Parent");
            }
        }
        for (Map.Entry<ResourceLocation, ICapabilityProvider> entry : list.entrySet()) {
            ICapabilityProvider prov = entry.getValue();
            lstCaps.add(prov);
            if (prov instanceof INBTSerializable<?> s) {
                lstWriters.add((INBTSerializable<NBTBase>) s);
                lstNames.add(entry.getKey().toString());
            }
        }
        caps = lstCaps.toArray(new ICapabilityProvider[0]);
        writers = lstWriters.toArray(new INBTSerializable[0]);
        names = lstNames.toArray(new String[0]);
    }

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        for (ICapabilityProvider cap : caps) if (cap.hasCapability(capability, facing)) return true;
        return false;
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        for (ICapabilityProvider cap : caps) {
            T ret = cap.getCapability(capability, facing);
            if (ret != null) return ret;
        }
        return null;
    }

    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound nbt = new NBTTagCompound();
        for (int x = 0; x < writers.length; x++) {
            NBTBase tag = mcc$write(x);
            if (tag != null) nbt.setTag(names[x], tag);
        }
        if (mcc$absent != null) for (String name : mcc$absent.getAllKeys()) nbt.setTag(name, NBTBase.mcc$wrap(mcc$absent.get(name).copy(), null));
        return nbt;
    }

    @Override
    public void deserializeNBT(NBTTagCompound nbt) {
        for (int x = 0; x < writers.length; x++) {
            if (nbt.hasKey(names[x])) writers[x].deserializeNBT(nbt.getTag(names[x]));
        }
    }

    private CapabilityDispatcher(CapabilityDispatcher of, net.minecraft.nbt.CompoundTag absent) {
        caps = of.caps;
        writers = of.writers;
        names = of.names;
        mcc$unread = of.mcc$unread;
        mcc$absent = absent;
    }

    /** The same providers, saving {@code more} beside their own data. */
    public CapabilityDispatcher mcc$with(net.minecraft.nbt.CompoundTag more) {
        var all = mcc$absent == null ? new net.minecraft.nbt.CompoundTag() : mcc$absent.copy();
        return new CapabilityDispatcher(this, all.merge(more));
    }

    private org.kylebeep.legacyconnector.core.UnreadData mcc$unread;
    /** What was read for a mod that is missing, written again as it was. */
    private net.minecraft.nbt.CompoundTag mcc$absent;

    private static net.minecraft.nbt.Tag mcc$tag(NBTBase tag) {
        return tag == null ? null : tag.mcc$modern();
    }

    /**
     * {@link #deserializeNBT} for a stack that is there already: a provider that throws does not stop the others, and what it could not read is saved
     * again ({@link org.kylebeep.legacyconnector.core.UnreadData}). Returns the first exception, or null.
     */
    public Throwable mcc$load(NBTTagCompound nbt) {
        Throwable first = null;
        var attached = java.util.Arrays.stream(names).map(n -> org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.stored(nbt.mcc$modern(), n, org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.API_1122)).toList();
        var others = org.kylebeep.legacyconnector.core.AbsentModData.unattached(nbt.mcc$modern(), attached);
        mcc$absent = others.isEmpty() ? null : others;
        for (int x = 0; x < writers.length; x++) {
            if (!nbt.hasKey(names[x])) {
                if (mcc$unread != null) mcc$unread.forget(names[x]);
                continue;
            }
            var writer = writers[x];
            var saved = nbt.getTag(names[x]);
            if (mcc$unread == null) mcc$unread = new org.kylebeep.legacyconnector.core.UnreadData();
            Throwable failed = mcc$unread.read(names[x], saved.mcc$modern(), () -> writer.deserializeNBT(saved), () -> mcc$tag(writer.serializeNBT()));
            if (first == null) first = failed;
        }
        return first;
    }

    /** Whether anything of it is saved. */
    public boolean mcc$saves() {
        return writers.length > 0 || mcc$absent != null;
    }

    /** The capabilities that save themselves: the name each is saved under, and what it saves now. */
    public void mcc$forEachSaved(java.util.function.BiConsumer<String, java.util.function.Supplier<NBTBase>> action) {
        for (int x = 0; x < writers.length; x++) {
            int at = x;
            action.accept(names[x], () -> mcc$write(at));
        }
    }

    private NBTBase mcc$write(int x) {
        var writer = writers[x];
        return mcc$unread == null ? writer.serializeNBT() : NBTBase.mcc$wrap(mcc$unread.write(names[x], () -> mcc$tag(writer.serializeNBT())), null);
    }

    public boolean areCompatible(CapabilityDispatcher other) {
        if (other == null) return !mcc$saves();
        if (!mcc$saves()) return !other.mcc$saves();
        return serializeNBT().equals(other.serializeNBT());
    }
}
