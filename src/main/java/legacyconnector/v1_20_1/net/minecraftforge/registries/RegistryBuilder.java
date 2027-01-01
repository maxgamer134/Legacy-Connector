package legacyconnector.v1_20_1.net.minecraftforge.registries;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.callback.AddCallback;
import net.neoforged.neoforge.registries.callback.BakeCallback;
import net.neoforged.neoforge.registries.callback.ClearCallback;

/**
 * Forge 1.20.1's {@code RegistryBuilder}. Collects the settings and applies them to NeoForge's builder
 * ({@code ForgeApi1201.newRegistryCreate} / {@code makeRegistry}); the Forge callbacks are adapted to NeoForge's.
 */
@SuppressWarnings({"unchecked", "rawtypes"})
public class RegistryBuilder<T> {
    private ResourceLocation registryName;
    private ResourceLocation defaultKey;
    private int maxId = -1;
    private boolean sync = true;
    private final List<IForgeRegistry.AddCallback<T>> add = new ArrayList<>();
    private final List<IForgeRegistry.ClearCallback<T>> clear = new ArrayList<>();
    private final List<IForgeRegistry.BakeCallback<T>> bake = new ArrayList<>();
    /** Forge's create callbacks: NeoForge has none, so they run once when the registry is declared ({@link #mcc$runCreate}). */
    private final List<IForgeRegistry.CreateCallback<T>> create = new ArrayList<>();
    private boolean created;

    /** {@code RegistryBuilder.of()}: a builder without a name yet (a {@code DeferredRegister.makeRegistry} supplies the key). */
    public static <T> RegistryBuilder<T> of() {
        return new RegistryBuilder<>();
    }

    /** {@code RegistryBuilder.of(name)}. */
    public static <T> RegistryBuilder<T> of(String name) {
        return of(ResourceLocation.parse(name));
    }

    /** {@code RegistryBuilder.of(name)}. */
    public static <T> RegistryBuilder<T> of(ResourceLocation name) {
        return new RegistryBuilder<T>().setName(name);
    }

    public RegistryBuilder<T> setName(ResourceLocation name) {
        this.registryName = name;
        return this;
    }

    public RegistryBuilder<T> setType(Class<T> type) {
        this.entryType = type;
        return this;
    }

    /** Forge 1.16-1.18's entry type ({@code setType}); 1.16 object holders without a registry name find the registry by it. */
    private Class<?> entryType;

    public Class<?> mcc$type() {
        return entryType;
    }

    public RegistryBuilder<T> setIDRange(int min, int max) {
        this.maxId = max;
        return this;
    }

    public RegistryBuilder<T> setMaxID(int max) {
        this.maxId = max;
        return this;
    }

    public RegistryBuilder<T> setDefaultKey(ResourceLocation key) {
        this.defaultKey = key;
        return this;
    }

    /** Whether Forge kept the names of its entries in the world ({@link #disableSaving}). */
    private boolean saved = true;

    public RegistryBuilder<T> disableSaving() {
        this.saved = false;
        return this;
    }

    public RegistryBuilder<T> disableSync() {
        this.sync = false;
        return this;
    }

    public RegistryBuilder<T> disableOverrides() {
        return this;
    }

    public RegistryBuilder<T> allowModification() {
        return this;
    }

    public RegistryBuilder<T> hasWrapper() {
        return this;
    }

    public RegistryBuilder<T> hasTags() {
        return this;
    }

    /** Forge 36's tag folder ({@link #tagFolder}), or null. */
    private String tagFolder;

    /**
     * Forge 36's {@code tagFolder(folder)}: tags of a mod's own registry read from {@code tags/<folder>}. A NeoForge registry reads tags under its own
     * name ({@code tags/<namespace>/<path>}); the folder is recorded when the registry is made ({@link #mcc$runCreate}) and its tag loader reads both
     * ({@link org.kylebeep.legacyconnector.v1_16_5.migrate.TagFolders1165}).
     */
    public RegistryBuilder<T> tagFolder(String folder) {
        this.tagFolder = folder;
        return this;
    }

    public RegistryBuilder<T> add(IForgeRegistry.AddCallback<T> cb) {
        add.add(cb);
        return this;
    }

    /** Forge 36-40's add callback (no ResourceKey; the loader renames it, AddCallback1182). */
    public RegistryBuilder<T> add(org.kylebeep.legacyconnector.v1_18_2.migrate.AddCallback1182<T> cb) {
        return add((IForgeRegistry.AddCallback<T>) (owner, stage, id, key, obj, oldObj) -> cb.onAdd(owner, stage, id, obj, oldObj));
    }

    public RegistryBuilder<T> onAdd(org.kylebeep.legacyconnector.v1_18_2.migrate.AddCallback1182<T> cb) {
        return add(cb);
    }

    /** Forge's {@code addCallback(Object)}: the object under each callback kind it implements. */
    public RegistryBuilder<T> addCallback(Object cb) {
        if (cb instanceof IForgeRegistry.AddCallback c) add(c);
        if (cb instanceof org.kylebeep.legacyconnector.v1_18_2.migrate.AddCallback1182 c) add(c);
        if (cb instanceof IForgeRegistry.ClearCallback c) add(c);
        if (cb instanceof IForgeRegistry.CreateCallback c) add(c);
        if (cb instanceof IForgeRegistry.ValidateCallback c) add(c);
        if (cb instanceof IForgeRegistry.BakeCallback c) add(c);
        if (cb instanceof IForgeRegistry.DummyFactory c) set(c);
        if (cb instanceof IForgeRegistry.MissingFactory c) add(c);
        return this;
    }

    public RegistryBuilder<T> add(IForgeRegistry.ClearCallback<T> cb) {
        clear.add(cb);
        return this;
    }

    public RegistryBuilder<T> add(IForgeRegistry.BakeCallback<T> cb) {
        bake.add(cb);
        return this;
    }

    public RegistryBuilder<T> add(IForgeRegistry.CreateCallback<T> cb) {
        create.add(cb);
        return this;
    }

    public RegistryBuilder<T> add(IForgeRegistry.ValidateCallback<T> cb) {
        return this;
    }

    // Forge's named forms of the callbacks (onAdd ... onBake; Moonlight)
    public RegistryBuilder<T> onAdd(IForgeRegistry.AddCallback<T> cb) {
        return add(cb);
    }

    public RegistryBuilder<T> onClear(IForgeRegistry.ClearCallback<T> cb) {
        return add(cb);
    }

    public RegistryBuilder<T> onCreate(IForgeRegistry.CreateCallback<T> cb) {
        return add(cb);
    }

    public RegistryBuilder<T> onValidate(IForgeRegistry.ValidateCallback<T> cb) {
        return add(cb);
    }

    public RegistryBuilder<T> onBake(IForgeRegistry.BakeCallback<T> cb) {
        return add(cb);
    }

    private IForgeRegistry.DummyFactory<T> dummyFactory;

    /** Up to Forge 40: the factory of the entries that hold a missing name's place (see {@link IForgeRegistry.DummyFactory}). */
    public RegistryBuilder<T> set(IForgeRegistry.DummyFactory<T> factory) {
        this.dummyFactory = factory;
        return this;
    }

    public RegistryBuilder<T> dummy(IForgeRegistry.DummyFactory<T> factory) {
        return set(factory);
    }

    public IForgeRegistry.DummyFactory<T> getDummyFactory() {
        return dummyFactory;
    }

    /** Forge 1.20.1: the factory of stand-ins for unknown ids (see {@link IForgeRegistry.MissingFactory}). */
    public RegistryBuilder<T> set(IForgeRegistry.MissingFactory<T> factory) {
        return this;
    }

    public RegistryBuilder<T> add(IForgeRegistry.MissingFactory<T> factory) {
        return set(factory);
    }

    public RegistryBuilder<T> missing(IForgeRegistry.MissingFactory<T> factory) {
        return set(factory);
    }
    private com.mojang.serialization.Codec<T> dataCodec;
    private com.mojang.serialization.Codec<T> networkCodec;

    /**
     * Forge 1.19.2: the registry's entries come from data packs ({@code data/<ns>/<registry ns>/<registry path>/}), decoded with {@code codec}; Forge 1.20
     * moved this to {@code DataPackRegistryEvent}. A builder marked so is declared as a NeoForge data pack registry ({@code ForgeApi1201.makeRegistry}).
     */
    public RegistryBuilder<T> dataPackRegistry(com.mojang.serialization.Codec<T> codec) {
        return dataPackRegistry(codec, null);
    }

    /** As {@link #dataPackRegistry(com.mojang.serialization.Codec)}, synced to clients with {@code networkCodec} (none: not synced). */
    public RegistryBuilder<T> dataPackRegistry(com.mojang.serialization.Codec<T> codec, com.mojang.serialization.Codec<T> networkCodec) {
        this.dataCodec = codec;
        this.networkCodec = networkCodec;
        return this;
    }

    /** The data pack codec, or null for a static registry. */
    public com.mojang.serialization.Codec<T> mcc$dataCodec() {
        return dataCodec;
    }

    public com.mojang.serialization.Codec<T> mcc$networkCodec() {
        return networkCodec;
    }

    public ResourceLocation mcc$name() {
        return registryName;
    }

    /**
     * Records the registry's old tag folder, if any, and runs the create callbacks once, on the registry's handle. Forge ran them when it made the registry. Mods use them to keep side maps
     * ({@link IForgeRegistryInternal#setSlaveMap}), which are stored by registry key, so the handle needs no live registry yet.
     * That covers data pack registries too, which have no static registry here.
     */
    public synchronized void mcc$runCreate(ResourceKey<? extends net.minecraft.core.Registry<T>> key) {
        if (created || key == null) return;
        created = true;
        if (saved && dataCodec == null) org.kylebeep.legacyconnector.v1_20_1.migrate.MissingMappings1201.made(key.location());
        org.kylebeep.legacyconnector.v1_16_5.migrate.TagFolders1165.register(key, tagFolder);
        ForgeRegistryWrapper<T> handle = new ForgeRegistryWrapper<>(key);
        for (var cb : create) cb.onCreate(handle, RegistryManager.ACTIVE);
    }

    /** The NeoForge builder with this builder's settings. */
    public net.neoforged.neoforge.registries.RegistryBuilder<T> mcc$toNeo(ResourceKey<? extends net.minecraft.core.Registry<T>> key) {
        org.kylebeep.legacyconnector.v1_16_5.migrate.TagFolders1165.register(key, tagFolder);
        var b = new net.neoforged.neoforge.registries.RegistryBuilder<T>(key);
        if (defaultKey != null) b.defaultKey(defaultKey);
        if (maxId >= 0) b.maxId(maxId);
        b.sync(sync);
        for (var cb : add) {
            b.onAdd((AddCallback<T>) (reg, id, k, value) -> cb.onAdd(new ForgeRegistryWrapper(reg), RegistryManager.ACTIVE, id, k, value, null));
        }
        for (var cb : clear) {
            b.onClear((ClearCallback<T>) (reg, full) -> cb.onClear(new ForgeRegistryWrapper(reg), RegistryManager.ACTIVE));
        }
        for (var cb : bake) {
            b.onBake((BakeCallback<T>) reg -> cb.onBake(new ForgeRegistryWrapper(reg), RegistryManager.ACTIVE));
        }
        return b;
    }
}
