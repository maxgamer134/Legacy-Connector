package legacyconnector.v1_20_1.net.minecraftforge.common.capabilities;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Forge 1.20.1's capability registry: {@code CapabilityManager.get(new CapabilityToken<IFoo>(){})}. */
public final class CapabilityManager {
    private static final Map<String, Capability<?>> CAPABILITIES = new ConcurrentHashMap<>();
    /** Types a mod registered (Forge 36 {@link #register}, Forge 37 {@code RegisterCapabilitiesEvent}) or Forge itself provides. */
    private static final java.util.Set<String> REGISTERED = ConcurrentHashMap.newKeySet();
    /** Forge 36/37 {@code @CapabilityInject} targets waiting for their type's registration. */
    private static final Map<String, java.util.List<java.util.function.Consumer<Capability<?>>>> WAITING = new ConcurrentHashMap<>();

    /** Forge 36 (1.16.5): the registry was an object, {@code CapabilityManager.INSTANCE.register(...)}. */
    public static final CapabilityManager INSTANCE = new CapabilityManager();

    private CapabilityManager() {
    }

    /**
     * Forge 36 {@code register(Class, IStorage, Callable)}: the capability exists once named (as with {@link #get}); the storage and the default instance
     * factory are kept on it for {@code Capability.readNBT/writeNBT/getDefaultInstance}.
     */
    @SuppressWarnings("unchecked")
    public <T> void register(Class<T> type, Capability$IStorage<T> storage, java.util.concurrent.Callable<? extends T> factory) {
        ensureBuiltins();
        ((Capability<T>) CAPABILITIES.computeIfAbsent(internal(type.getName()), Capability::new)).mcc$registered(storage, factory);
        mcc$markRegistered(type.getName());
    }

    /** Forge 37 (1.17.1) {@code CapabilityManager.INSTANCE.register(Class)}: no storage and no factory any more; the event of Forge 38 came later. */
    public <T> void register(Class<T> type) {
        ensureBuiltins();
        CAPABILITIES.computeIfAbsent(internal(type.getName()), Capability::new);
        registered(type);
        mcc$markRegistered(type.getName());
    }

    /**
     * A type is registered: Forge 36 then filled every {@code @CapabilityInject} field (and called every annotated method) of that type, and only then
     * ({@code CapabilityInject1165}); targets that were waiting for it get it now.
     */
    public static void mcc$markRegistered(String type) {
        ensureBuiltins();
        String name = internal(type);
        REGISTERED.add(name);
        java.util.List<java.util.function.Consumer<Capability<?>>> waiting;
        synchronized (WAITING) {
            waiting = WAITING.remove(name);
        }
        if (waiting == null) return;
        Capability<?> cap = CAPABILITIES.computeIfAbsent(name, Capability::new);
        for (var action : waiting) action.accept(cap);
    }

    /** Runs {@code action} with the capability of {@code type} once that type is registered: at once when it already is. */
    public static void mcc$whenRegistered(String type, java.util.function.Consumer<Capability<?>> action) {
        ensureBuiltins();
        String name = internal(type);
        synchronized (WAITING) {
            if (!REGISTERED.contains(name)) {
                WAITING.computeIfAbsent(name, k -> new java.util.concurrent.CopyOnWriteArrayList<>()).add(action);
                return;
            }
        }
        action.accept(CAPABILITIES.computeIfAbsent(name, Capability::new));
    }

    /** Whether {@code type} was registered (or is one Forge provides). */
    public static boolean mcc$isRegistered(String type) {
        ensureBuiltins();
        return REGISTERED.contains(internal(type));
    }

    @SuppressWarnings("unchecked")
    public static <T> Capability<T> get(CapabilityToken<T> token) {
        ensureBuiltins();
        // Forge named a capability by the internal name of its type (a/b/IFoo$Bar, as Type.getInternalName gives it): mods key their own tables on getName()
        String type = internal(token.getType());
        return (Capability<T>) CAPABILITIES.computeIfAbsent(type, name -> {
            Capability<T> cap = new Capability<>(name);
            if (!present(name, token.getClass().getClassLoader())) cap.mcc$absent();
            return cap;
        });
    }

    /** Whether a capability interface can be loaded (a missing one belongs to an optional mod that is not installed). */
    private static boolean present(String internalName, ClassLoader loader) {
        try {
            Class.forName(internalName.replace('/', '.'), false, loader);
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    /** {@code RegisterCapabilitiesEvent.register(type)}: a capability waiting for its interface is registered now. */
    static void registered(Class<?> type) {
        ensureBuiltins();
        Capability<?> cap = CAPABILITIES.get(internal(type.getName()));
        if (cap != null) cap.mcc$register();
    }

    private static boolean builtins;

    private static void ensureBuiltins() {
        if (!builtins) {
            builtins = true;
            // touching the class registers the capabilities NeoForge has counterparts for
            ForgeCapabilities.ENERGY.getName();
        }
    }

    /** Capabilities that NeoForge has a counterpart for are put in by {@link ForgeCapabilities}. */
    static <T> Capability<T> builtin(String type, Capability<T> cap) {
        CAPABILITIES.put(internal(type), cap);
        REGISTERED.add(internal(type));
        return cap;
    }

    private static String internal(String type) {
        return type.replace('.', '/');
    }
}
