package legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry;

import java.util.Iterator;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;

/**
 * 1.11.2's registry view ({@code GameData.getItemRegistry()}, {@code getBlockRegistry()}), removed in 1.12: a read view over the 1.12
 * registry with the old lookup names. Registering through it is not kept (1.11 mods register through {@code GameRegistry.register}).
 */
public class FMLControlledNamespacedRegistry<I extends IForgeRegistryEntry<I>> implements IForgeRegistry<I> {
    private final IForgeRegistry<I> registry;

    /** The name of the object that answers for unknown names and numbers, or null. */
    private final ResourceLocation optionalDefaultKey;

    public FMLControlledNamespacedRegistry(IForgeRegistry<I> registry) {
        this(registry, null);
    }

    public FMLControlledNamespacedRegistry(IForgeRegistry<I> registry, ResourceLocation defaultKey) {
        this.registry = registry;
        this.optionalDefaultKey = defaultKey;
    }

    /** What an unknown name or number answers: null unless the registry has a default (air, for the blocks). */
    public Object getDefaultValue() {
        return optionalDefaultKey == null ? null : registry.getValue(optionalDefaultKey);
    }

    /** Name to number of every object. */
    @SuppressWarnings("unchecked")
    public void serializeIds(java.util.Map<ResourceLocation, Integer> ids) {
        for (Object value : getValues()) ids.put(getNameForObject(value), getIDForObject(value));
    }

    /** Old name to new one. */
    @SuppressWarnings("unchecked")
    public void serializeAliases(java.util.Map<ResourceLocation, ResourceLocation> map) {
        if (registry instanceof legacyconnector.v1_12_2.net.minecraftforge.registries.ForgeRegistry<I> f) map.putAll(f.mcc$aliases());
    }

    /** The vanilla names a mod's object stands under ({@link GameRegistry#addSubstitutionAlias}). */
    public void serializeSubstitutions(Set<ResourceLocation> set) {
        set.addAll(getActiveSubstitutions());
    }

    public Set<ResourceLocation> getActiveSubstitutions() {
        return mcc$substitutions.keySet();
    }

    /** Numbers 1.8 kept free for a world's lost entries and names it filled with dummies: neither exists here. */
    public void serializeBlockList(Set<Integer> set) {
    }

    public void serializeDummied(Set<ResourceLocation> set) {
    }

    public boolean isDummied(ResourceLocation name) {
        return false;
    }

    private final java.util.Map<ResourceLocation, Object> mcc$substitutions = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 1.8: {@code substitute} takes the place of the object of that name, with the checks of the original. It is a registry override of 1.12 from there on
     * (1.8 kept the first object's number too).
     */
    @SuppressWarnings("unchecked")
    void mcc$substitute(ResourceLocation name, Object substitute) throws ExistingSubstitutionException {
        if (mcc$substitutions.containsKey(name) || mcc$substitutions.containsValue(substitute)) throw new ExistingSubstitutionException(name, substitute);
        I original = registry.containsKey(name) ? registry.getValue(name) : null;
        if (original == null) throw new NullPointerException("The replacement target is not present. This won't work");
        if (!mcc$kind(original).isAssignableFrom(substitute.getClass())) throw new IncompatibleSubstitutionException(name, substitute, original);
        I entry = (I) substitute;
        if (registry.containsValue(entry)) throw new IllegalArgumentException("The object substitution is already registered. This won't work");
        if (entry.getRegistryName() == null) entry.setRegistryName(name);
        registry.register(entry);
        mcc$substitutions.put(name, substitute);
    }

    /** The class a substitute has to extend: the original's own, or the game's class below it where the layer's stand-in is a class of its own. */
    private static Class<?> mcc$kind(Object original) {
        Class<?> c = original.getClass();
        while (c.getSuperclass() != null && !c.getName().startsWith("legacyconnector.v1_12_2.net.minecraft") && c.getName().startsWith("org.kylebeep.")) c = c.getSuperclass();
        return c;
    }

    /** 1.8's callback, told every object with its id ({@link PersistentRegistryManager#createRegistry(ResourceLocation, Class, ResourceLocation, int, int, boolean, AddCallback)}). */
    public interface AddCallback<T> {
        void onAdd(T object, int id);
    }

    /** 1.8 gave the objects numbers here; a registry of 1.12 has its own ({@link ObjectRegistry189} keeps them). */
    public Object getObjectById(int id) {
        Object value = registry instanceof legacyconnector.v1_12_2.net.minecraftforge.registries.ForgeRegistry<I> f ? f.getValue(id) : null;
        return value != null ? value : getDefaultValue();
    }

    @SuppressWarnings("unchecked")
    public int getIDForObject(Object value) {
        return value != null && registry instanceof legacyconnector.v1_12_2.net.minecraftforge.registries.ForgeRegistry<I> f ? f.getID((I) value) : -1;
    }

    /** 1.8's names of the lookups by number. */
    public int getId(Object value) {
        return getIDForObject(value);
    }

    public int getId(ResourceLocation name) {
        return getIDForObject(getObject((Object) name));
    }

    /** {@link #getObjectById} without the default object. */
    public Object getRaw(int id) {
        return getObjectById(id);
    }

    /** {@code id} is a wish 1.8 also only granted when it was free: a registry of 1.12 gives its own. */
    @SuppressWarnings("unchecked")
    public void register(int id, ResourceLocation name, Object value) {
        I entry = (I) value;
        if (entry.getRegistryName() == null) entry.setRegistryName(name);
        registry.register(entry);
    }

    public ResourceLocation getNameForObject(I value) {
        if (value == null) return null;
        ResourceLocation key = registry instanceof org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.Reg<I> own ? own.mcc$name(value) : registry.getKey(value);
        return key != null ? key : value.getRegistryName();
    }

    /** The 1.8 registry's erased lookups ({@code RegistryNamespaced<K, V>}: Object in, Object out). */
    @SuppressWarnings("unchecked")
    public ResourceLocation getNameForObject(Object value) {
        return getNameForObject((I) value);
    }

    public Object getObject(Object name) {
        return name instanceof ResourceLocation r ? registry.getValue(r) : name instanceof String s ? registry.getValue(new ResourceLocation(s)) : null;
    }

    public boolean containsKey(Object name) {
        return name instanceof ResourceLocation r ? registry.containsKey(r) : name instanceof String s && registry.containsKey(new ResourceLocation(s));
    }

    public I getObject(ResourceLocation name) {
        return registry.getValue(name);
    }

    public I getValue(ResourceLocation name) {
        return registry.getValue(name);
    }

    public ResourceLocation getKey(I value) {
        return getNameForObject(value);
    }

    public boolean containsKey(ResourceLocation name) {
        return registry.containsKey(name);
    }

    public boolean containsValue(I value) {
        return registry.containsValue(value);
    }

    public Set<ResourceLocation> getKeys() {
        return registry.getKeys();
    }

    public Class<I> getRegistrySuperType() {
        return registry.getRegistrySuperType();
    }

    /** 1.9 and 1.10 registries were also the forge registry: the calls go to the wrapped one. */
    @Override
    public void register(I value) {
        registry.register(value);
    }

    @SafeVarargs
    @Override
    public final void registerAll(I... values) {
        registry.registerAll(values);
    }

    @Override
    public java.util.List<I> getValues() {
        return registry.getValues();
    }

    @Override
    public java.util.Collection<I> getValuesCollection() {
        return registry.getValuesCollection();
    }

    @Override
    public java.util.Set<java.util.Map.Entry<ResourceLocation, I>> getEntries() {
        return registry.getEntries();
    }

    @Override
    public Iterator<I> iterator() {
        return registry.getValues().iterator();
    }

    /** The maps an add callback keeps are the wrapped registry's. */
    @Override
    public <T> T getSlaveMap(ResourceLocation slaveMapName, Class<T> type) {
        return registry.getSlaveMap(slaveMapName, type);
    }
}
