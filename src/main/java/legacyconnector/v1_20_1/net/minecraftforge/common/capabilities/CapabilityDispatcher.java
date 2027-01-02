package legacyconnector.v1_20_1.net.minecraftforge.common.capabilities;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/** Forge 1.20.1's collection of the providers attached to one object: asks them in order, saves the serializable ones by name. */
public final class CapabilityDispatcher implements ICapabilityProvider, ICapabilitySerializable<CompoundTag> {
    private final List<ICapabilityProvider> caps = new ArrayList<>();
    private final List<legacyconnector.v1_20_1.net.minecraftforge.common.util.INBTSerializable<Tag>> writers = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private final List<Runnable> listeners = new ArrayList<>();

    @SuppressWarnings("unchecked")
    public CapabilityDispatcher(Map<ResourceLocation, ICapabilityProvider> list, List<Runnable> listeners, ICapabilityProvider parent) {
        if (parent != null) {
            caps.add(parent);
            // Forge saved a serializable parent (an item's initCapabilities provider) under "Parent"
            if (parent instanceof legacyconnector.v1_20_1.net.minecraftforge.common.util.INBTSerializable<?> s) {
                writers.add((legacyconnector.v1_20_1.net.minecraftforge.common.util.INBTSerializable<Tag>) s);
                names.add("Parent");
            }
        }
        list.forEach((key, value) -> {
            caps.add(value);
            if (value instanceof legacyconnector.v1_20_1.net.minecraftforge.common.util.INBTSerializable<?> s) {
                writers.add((legacyconnector.v1_20_1.net.minecraftforge.common.util.INBTSerializable<Tag>) s);
                names.add(key.toString());
            }
        });
        this.listeners.addAll(listeners);
    }

    private Object kept;

    /** Holds on to the layer's record of the object this dispatcher is for, which lasts as long as the object keeps the dispatcher. */
    public CapabilityDispatcher keeping(Object record) {
        kept = record;
        return this;
    }

    public CapabilityDispatcher(Map<ResourceLocation, ICapabilityProvider> list, List<Runnable> listeners) {
        this(list, listeners, null);
    }

    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        for (ICapabilityProvider c : caps) {
            LazyOptional<T> ret = c.getCapability(cap, side);
            if (Capability.mcc$answers(cap, ret)) return ret;
        }
        return LazyOptional.empty();
    }

    public CompoundTag serializeNBT() {
        CompoundTag nbt = new CompoundTag();
        for (int x = 0; x < writers.size(); x++) {
            Tag tag = write(x);
            if (tag != null) nbt.put(names.get(x), tag);
        }
        keepAbsent(nbt);
        return nbt;
    }

    private org.kylebeep.legacyconnector.core.UnreadData unread;
    /** What was read for a mod that is missing, written again as it was. */
    private CompoundTag absent;

    private boolean incomplete;

    /** A listener of the attach event threw: whose providers are missing here is not known, so the data of every missing one is kept. */
    public CapabilityDispatcher mcc$incomplete(boolean incomplete) {
        this.incomplete = incomplete;
        return this;
    }

    private void keepAbsent(CompoundTag into) {
        if (absent != null) for (String name : absent.getAllKeys()) into.put(name, absent.get(name).copy());
    }

    private Tag write(int x) {
        var writer = writers.get(x);
        // also keeps what was written last, for a provider that throws
        if (unread == null) unread = new org.kylebeep.legacyconnector.core.UnreadData();
        return unread.write(names.get(x), writer::serializeNBT);
    }

    /**
     * {@link #deserializeNBT} for an object that lives on when a provider throws (Forge let the exception out, and the object's data stayed in the file): the
     * other providers still get theirs, and what one could not read is saved again. Returns the first exception, or null.
     */
    public Throwable mcc$load(CompoundTag nbt) {
        Throwable first = null;
        CompoundTag others = org.kylebeep.legacyconnector.core.AbsentModData.unattached(nbt, names,
                incomplete ? id -> false : org.kylebeep.legacyconnector.core.AbsentModData::installed);
        absent = others.isEmpty() ? null : others;
        for (int x = 0; x < writers.size(); x++) {
            Tag saved = nbt.get(names.get(x));
            if (saved == null) continue;
            var writer = writers.get(x);
            if (unread == null) unread = new org.kylebeep.legacyconnector.core.UnreadData();
            Throwable failed = unread.read(names.get(x), saved, () -> writer.deserializeNBT(saved), writer::serializeNBT);
            if (first == null) first = failed;
        }
        return first;
    }

    /** {@link #serializeNBT} into {@code last}, the data saved before: a provider that throws keeps what it had there. Returns the first exception, or null. */
    public Throwable mcc$save(CompoundTag last) {
        Throwable first = null;
        for (int x = 0; x < writers.size(); x++) {
            try {
                Tag tag = write(x);
                if (tag != null) last.put(names.get(x), tag);
                else last.remove(names.get(x));
                Throwable kept = unread.takeFailure();
                if (first == null) first = kept;
            } catch (RuntimeException | LinkageError e) {
                if (first == null) first = e;
            }
        }
        keepAbsent(last);
        return first;
    }

    /** The names the serializable providers are saved under. */
    public java.util.Set<String> mcc$names() {
        return java.util.Set.copyOf(names);
    }

    /** True when at least one provider saves data. */
    public boolean hasWriters() {
        return !writers.isEmpty();
    }

    public void deserializeNBT(CompoundTag nbt) {
        for (int x = 0; x < writers.size(); x++) {
            String name = names.get(x);
            if (nbt.contains(name)) writers.get(x).deserializeNBT(nbt.get(name));
        }
    }

    /** Whether both would save the same (Forge 1.20.1). */
    public boolean areCompatible(CapabilityDispatcher other) {
        if (other == null) return writers.isEmpty();
        if (writers.isEmpty()) return other.writers.isEmpty();
        return serializeNBT().equals(other.serializeNBT());
    }

    public void invalidate() {
        listeners.forEach(Runnable::run);
    }
}
