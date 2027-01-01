package legacyconnector.v1_20_1.net.minecraftforge.common.capabilities;

import java.util.function.Supplier;
import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

/**
 * Forge 1.16.5 to 1.20.1's base of everything that can hold capabilities (entities, block entities, stacks, levels). Mods extend it directly for objects of
 * their own: {@link #gatherCapabilities} asks the listeners of {@code AttachCapabilitiesEvent} for that object's providers, and the mod saves them with
 * {@link #serializeCaps} and {@link #deserializeCaps}. A lazy one gathers at the first question and keeps the data it was given until then.
 */
public abstract class CapabilityProvider<B extends CapabilityProvider<B>> implements ICapabilityProvider {
    private final Class<B> baseClass;
    private CapabilityDispatcher capabilities;
    private boolean valid = true;
    private final boolean isLazy;
    private Supplier<ICapabilityProvider> lazyParentSupplier;
    private CompoundTag lazyData;
    private boolean initialized;

    protected CapabilityProvider(Class<B> baseClass) {
        this(baseClass, false);
    }

    protected CapabilityProvider(Class<B> baseClass, boolean isLazy) {
        this.baseClass = baseClass;
        this.isLazy = isLazy;
    }

    /** What {@code AttachCapabilitiesEvent} is typed with for this object. */
    public final Class<?> mcc$baseClass() {
        return baseClass;
    }

    protected final void gatherCapabilities() {
        gatherCapabilities(() -> null);
    }

    protected final void gatherCapabilities(ICapabilityProvider parent) {
        gatherCapabilities(() -> parent);
    }

    protected final void gatherCapabilities(Supplier<ICapabilityProvider> parent) {
        if (isLazy && !initialized) {
            lazyParentSupplier = parent == null ? () -> null : parent;
            return;
        }
        doGatherCapabilities(parent == null ? null : parent.get());
    }

    private void doGatherCapabilities(ICapabilityProvider parent) {
        capabilities = Caps1201.gather(this, parent);
        initialized = true;
    }

    protected final CapabilityDispatcher getCapabilities() {
        if (isLazy && !initialized) {
            doGatherCapabilities(lazyParentSupplier == null ? null : lazyParentSupplier.get());
            if (lazyData != null) deserializeCaps(lazyData);
        }
        return capabilities;
    }

    public final boolean areCapsCompatible(CapabilityProvider<B> other) {
        return areCapsCompatible(other.getCapabilities());
    }

    public final boolean areCapsCompatible(CapabilityDispatcher other) {
        CapabilityDispatcher own = getCapabilities();
        if (own == null) return other == null || other.areCompatible(null);
        return own.areCompatible(other);
    }

    /** The data of the attached providers, null without any. */
    protected final CompoundTag serializeCaps() {
        if (isLazy && !initialized) return lazyData;
        CapabilityDispatcher own = getCapabilities();
        return own == null ? null : own.serializeNBT();
    }

    protected final void deserializeCaps(CompoundTag tag) {
        if (isLazy && !initialized) {
            lazyData = tag;
            return;
        }
        CapabilityDispatcher own = getCapabilities();
        if (own != null) own.deserializeNBT(tag);
    }

    public void invalidateCaps() {
        valid = false;
        CapabilityDispatcher own = getCapabilities();
        if (own != null) own.invalidate();
    }

    public void reviveCaps() {
        valid = true;
    }

    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        CapabilityDispatcher own = getCapabilities();
        return !valid || own == null ? LazyOptional.empty() : own.getCapability(cap, side);
    }
}
