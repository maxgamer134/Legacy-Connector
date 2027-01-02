package legacyconnector.v1_20_1.net.minecraftforge.common.capabilities;

import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;

/**
 * Forge 1.20.1's capability key. NeoForge 1.21.1 has one key class per target kind ({@code BlockCapability}, {@code EntityCapability},
 * {@code ItemCapability}); a Forge capability that NeoForge also knows (item handler, fluid handler, energy) carries its NeoForge counterparts, any
 * other (a mod's own, from {@code CapabilityManager.get}) is a plain name that only the mods exchange among themselves.
 */
public final class Capability<T> {
    private final String name;
    /** The NeoForge keys for the same interface, or null. */
    public final BlockCapability<T, ?> mcc$block;
    public final EntityCapability<T, ?> mcc$entity;
    public final ItemCapability<T, ?> mcc$item;
    /** What the mod sees of a handler those keys answered, or null: the handler itself. A view may answer null (this object has nothing of the kind). */
    public final java.util.function.Function<Object, ? extends T> mcc$view;

    public Capability(String name) {
        this(name, null, null, null);
    }

    public Capability(String name, BlockCapability<T, ?> block, EntityCapability<T, ?> entity, ItemCapability<T, ?> item) {
        this(name, block, entity, item, null);
    }

    /** One of several capability types a library merged into one ({@link BoundCapability}). */
    public Capability(String name, BlockCapability<T, ?> block, EntityCapability<T, ?> entity, ItemCapability<T, ?> item,
            java.util.function.Function<Object, ? extends T> view) {
        this.mcc$view = view;
        this.name = name;
        this.mcc$block = block;
        this.mcc$entity = entity;
        this.mcc$item = item;
    }

    /**
     * Whether the capability counts as registered. Forge registered a capability when the mod owning its interface did; here a capability is
     * registered once named, except one whose interface cannot be loaded (its mod, an optional dependency, is not installed): Forge never registered
     * that one, so its listeners never ran.
     */
    private volatile boolean registered = true;
    private java.util.List<java.util.function.Consumer<Capability<T>>> pending;

    /** Forge's "tell me when this capability is registered": at once for a registered capability, else when (if ever) it is registered. */
    public Capability<T> addListener(java.util.function.Consumer<Capability<T>> listener) {
        synchronized (this) {
            if (!registered) {
                if (pending == null) pending = new java.util.ArrayList<>();
                pending.add(listener);
                return this;
            }
        }
        listener.accept(this);
        return this;
    }

    /** The interface of this capability is not installed (see {@link #registered}). */
    synchronized void mcc$absent() {
        registered = false;
    }

    /** A mod registered the interface after all: the waiting listeners run. */
    void mcc$register() {
        java.util.List<java.util.function.Consumer<Capability<T>>> run;
        synchronized (this) {
            if (registered) return;
            registered = true;
            run = pending;
            pending = null;
        }
        if (run != null) for (var l : run) l.accept(this);
    }

    /** The interface the handlers implement, where the layer knows it (Forge's own, and one a mod registered by its class). */
    private volatile Class<?> type;

    void mcc$type(Class<?> type) {
        this.type = type;
    }

    /**
     * Whether a handler is one of this capability's. A provider that answers whatever it is asked for gave the caller the wrong class whenever it was
     * asked before the right one; it is passed over.
     */
    public boolean mcc$fits(Object handler) {
        return type == null || mcc$view != null || handler == null || type.isInstance(handler);
    }

    /** Whether {@code answer} is a provider's answer to {@code cap}; only a type the layer knows is looked at, which resolves the handle. */
    public static boolean mcc$answers(Capability<?> cap, LazyOptional<?> answer) {
        if (answer == null || !answer.isPresent()) return false;
        if (cap == null || cap.type == null) return true;
        Object handler = answer.resolve().orElse(null);
        return cap.mcc$fits(handler);
    }

    public String getName() {
        return name;
    }

    public boolean isRegistered() {
        return registered;
    }

    @SuppressWarnings("unchecked")
    public <R> LazyOptional<R> orEmpty(Capability<R> toCheck, LazyOptional<T> inst) {
        return this == toCheck ? inst.cast() : LazyOptional.empty();
    }

    // ---- Forge 36 (1.16.5): a capability carried a storage (its NBT form) and a factory of default instances, given to CapabilityManager.register

    private volatile Capability$IStorage<T> storage;
    private volatile java.util.concurrent.Callable<? extends T> factory;

    void mcc$registered(Capability$IStorage<T> storage, java.util.concurrent.Callable<? extends T> factory) {
        this.storage = storage;
        this.factory = factory;
    }

    public Capability$IStorage<T> getStorage() {
        return storage;
    }

    public void readNBT(T instance, net.minecraft.core.Direction side, net.minecraft.nbt.Tag nbt) {
        if (storage != null) storage.readNBT(this, instance, side, nbt);
    }

    public net.minecraft.nbt.Tag writeNBT(T instance, net.minecraft.core.Direction side) {
        return storage == null ? null : storage.writeNBT(this, instance, side);
    }

    public T getDefaultInstance() {
        try {
            return factory == null ? null : factory.call();
        } catch (Exception e) {
            throw new RuntimeException("Could not make the default instance of " + name, e);
        }
    }

    @Override
    public String toString() {
        return "Capability[" + name + "]";
    }
}
