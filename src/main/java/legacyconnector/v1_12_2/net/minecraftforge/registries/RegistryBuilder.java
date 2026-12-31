package legacyconnector.v1_12_2.net.minecraftforge.registries;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;

/** Mods create their own registries with this builder (in the NewRegistry event). Create, add and validate callbacks are called; nothing here is ever cleared. */
public class RegistryBuilder<T extends IForgeRegistryEntry<T>> {
    private ResourceLocation registryName;
    private Class<T> registryType;
    private IForgeRegistry.DummyFactory<T> dummyFactory;
    private final java.util.List<IForgeRegistry.AddCallback<T>> addCallbacks = new java.util.ArrayList<>();
    private final java.util.List<IForgeRegistry.CreateCallback<T>> createCallbacks = new java.util.ArrayList<>();
    private final java.util.List<IForgeRegistry.ValidateCallback<T>> validateCallbacks = new java.util.ArrayList<>();

    public RegistryBuilder<T> setName(ResourceLocation name) {
        this.registryName = name;
        return this;
    }

    public RegistryBuilder<T> setType(Class<T> type) {
        this.registryType = type;
        return this;
    }

    public RegistryBuilder<T> setIDRange(int min, int max) {
        return this;
    }

    public RegistryBuilder<T> setMaxID(int max) {
        return this;
    }

    private ResourceLocation optionalDefaultKey;

    /** Forge: the entry registered under this name answers for what the registry does not know. */
    public RegistryBuilder<T> setDefaultKey(ResourceLocation key) {
        this.optionalDefaultKey = key;
        return this;
    }

    private boolean mcc$overrides = true;

    /** Forge: a later registration under a taken name is refused instead of replacing the entry. */
    public RegistryBuilder<T> disableOverrides() {
        mcc$overrides = false;
        return this;
    }

    public RegistryBuilder<T> allowModification() {
        return this;
    }

    private boolean mcc$saved = true;

    /** Forge kept no names of such a registry in the world: nobody is asked about what is gone from it. */
    public RegistryBuilder<T> disableSaving() {
        mcc$saved = false;
        return this;
    }

    public RegistryBuilder<T> disableSync() {
        return this;
    }

    public RegistryBuilder<T> add(IForgeRegistry.AddCallback<T> callback) {
        if (callback != null) addCallbacks.add(callback);
        return this;
    }

    public RegistryBuilder<T> add(IForgeRegistry.ClearCallback<T> callback) {
        return this;
    }

    public RegistryBuilder<T> add(IForgeRegistry.CreateCallback<T> callback) {
        if (callback != null) createCallbacks.add(callback);
        return this;
    }

    public RegistryBuilder<T> add(IForgeRegistry.ValidateCallback<T> callback) {
        if (callback != null) validateCallbacks.add(callback);
        return this;
    }

    public RegistryBuilder<T> set(IForgeRegistry.DummyFactory<T> factory) {
        this.dummyFactory = factory;
        return this;
    }

    private IForgeRegistry.MissingFactory<T> mcc$missing;

    public RegistryBuilder<T> set(IForgeRegistry.MissingFactory<T> factory) {
        mcc$missing = factory;
        return this;
    }

    /** Registers whichever callback interfaces {@code inst} implements (accepted like the typed {@code add} methods). */
    @SuppressWarnings("unchecked")
    public RegistryBuilder<T> addCallback(Object inst) {
        if (inst instanceof IForgeRegistry.AddCallback<?> c) add((IForgeRegistry.AddCallback<T>) c);
        if (inst instanceof IForgeRegistry.CreateCallback<?> c) add((IForgeRegistry.CreateCallback<T>) c);
        if (inst instanceof IForgeRegistry.ValidateCallback<?> c) add((IForgeRegistry.ValidateCallback<T>) c);
        return this;
    }

    public IForgeRegistry<T> create() {
        var reg = Registries1122.custom(registryName, registryType, dummyFactory);
        if (!mcc$overrides) reg.mcc$disableOverrides();
        reg.mcc$saved = mcc$saved;
        reg.mcc$missing = mcc$missing;
        reg.mcc$defaultKey = optionalDefaultKey;
        for (var c : validateCallbacks) reg.mcc$addValidate(c);
        for (var c : addCallbacks) reg.mcc$addCallback(c);
        for (var c : createCallbacks) {
            try {
                c.onCreate(reg, RegistryManager.ACTIVE);
            } catch (AbstractMethodError e) {
                if (ForgeRegistry.mcc$implemented(c, "onCreate", IForgeRegistryInternal.class, RegistryManager.class)) throw e;
                ForgeRegistry.mcc$oldShape("create", c);
            }
        }
        return reg;
    }
}
