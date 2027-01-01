package legacyconnector.v1_20_1.net.minecraftforge.fml.config;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;

/**
 * What a mod's own subclass of Forge 1.20.1's {@code ModConfig} extends (the class is final in NeoForge 1.21.1, so the loader moves the superclass here;
 * see {@code ModConfigSubclass1201}). It holds the arguments of the Forge constructor; {@link #addTo} (the loader's replacement for
 * {@code ModContainer.addConfig}) registers them with FML, which creates the real {@link ModConfig}. {@link #wrapperOf} maps that real config (what
 * {@code ModConfigEvent.getConfig()} returns) back to the mod's object, so {@code instanceof MyModConfig} and its methods keep working.
 * <p>
 * Not carried over: {@code getHandler()} overrides (Mekanism, Ars Nouveau moved their {@code serverconfig} files into the global config folder through
 * one); FML 4 always keeps server configs in the world's {@code serverconfig} folder.
 */
public class LegacyModConfig {
    private static final Map<ModConfig, LegacyModConfig> WRAPPERS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final ConfigFileTypeHandler HANDLER = new ConfigFileTypeHandler();

    private final ModConfig.Type type;
    private final IConfigSpec spec;
    private final ModContainer container;
    private final String fileName;
    private volatile ModConfig real;

    /** The mod's config object of a spec (a spec belongs to one config), for {@code spec.acceptConfig(data)} of a config the mod loads by hand. */
    private static final Map<IConfigSpec, LegacyModConfig> BY_SPEC = Collections.synchronizedMap(new WeakHashMap<>());
    private volatile ModConfig detached;

    /** Forge's {@code new ModConfig(type, spec, container)}: the default file name {@code <modid>-<type>.toml}. */
    public LegacyModConfig(ModConfig.Type type, IConfigSpec spec, ModContainer container) {
        this(type, spec, container, String.format(java.util.Locale.ROOT, "%s-%s.toml", container.getModId(), type.extension()));
    }

    public LegacyModConfig(ModConfig.Type type, IConfigSpec spec, ModContainer container, String fileName) {
        this.type = type;
        this.spec = spec;
        this.container = container;
        this.fileName = fileName;
        if (spec != null) BY_SPEC.put(spec, this);
    }

    public ModConfig.Type getType() {
        return type;
    }

    public String getFileName() {
        return fileName;
    }

    public IConfigSpec getSpec() {
        return spec;
    }

    public String getModId() {
        return container.getModId();
    }

    public ConfigFileTypeHandler getHandler() {
        return HANDLER;
    }

    public java.nio.file.Path getFullPath() {
        ModConfig r = backing();
        return r == null ? null : r.getFullPath();
    }

    /** The loaded data: of the registered FML config, or of the detached one a config loaded by hand gets ({@link #modConfigOf}). */
    public IConfigSpec.ILoadedConfig getLoadedConfig() {
        ModConfig r = backing();
        return r == null ? null : r.getLoadedConfig();
    }

    /**
     * Forge's {@code getConfigData()}: the loaded data, as the {@code CommentedFileConfig} Forge kept (null while nothing is loaded). A subclass may
     * override it; the layer asks the mod's object ({@code RoundCompat.getConfigData}).
     */
    public com.electronwill.nightconfig.core.CommentedConfig getConfigData() {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.ForgeConfigInternals1201.dataOf(backing());
    }

    /** Forge's {@code save()}: the loaded data is written to its file. */
    public void save() {
        org.kylebeep.legacyconnector.v1_20_1.migrate.ForgeConfigInternals1201.save(getLoadedConfig());
    }

    private ModConfig backing() {
        ModConfig r = real;
        return r != null ? r : detached;
    }

    /** The FML config behind this object once it was added to its container, else null. */
    public ModConfig real() {
        return real;
    }

    /** Replaces {@code ModContainer.addConfig(config)}. */
    public static void addTo(ModContainer container, Object config) {
        if (config instanceof LegacyModConfig l) {
            if (l.real != null) return;
            ModConfig created = ConfigTracker.INSTANCE.registerConfig(l.type, l.spec, container, legacyconnector.v1_20_1.ForgeApi1201.isolatedConfigName(container, l.fileName));
            l.real = created;
            WRAPPERS.put(created, l);
        }
        // a real ModConfig is tracked by FML when it is made: nothing to add
    }

    /**
     * The FML config of a config object: a real {@link ModConfig} as it is, the mod's object through its registered config, or (never added to its container:
     * a config the mod loads by hand, Forge's "preload" pattern) a DETACHED FML config with the same type, spec, container and file name that FML does not
     * track, made once. Null for anything else.
     */
    public static ModConfig modConfigOf(Object config) {
        if (config instanceof ModConfig c) return c;
        if (!(config instanceof LegacyModConfig l)) return null;
        ModConfig r = l.real;
        if (r != null) return r;
        synchronized (l) {
            if (l.detached == null) {
                l.detached = detachedModConfig(l.type, l.spec, l.container, l.fileName);
                WRAPPERS.put(l.detached, l);
            }
            return l.detached;
        }
    }

    /** The FML config a spec belongs to when the spec is a {@code LegacyModConfig}'s ({@link #modConfigOf}), else null. */
    public static ModConfig modConfigOfSpec(IConfigSpec spec) {
        LegacyModConfig l = spec == null ? null : BY_SPEC.get(spec);
        return l == null ? null : modConfigOf(l);
    }

    /**
     * An FML config that no tracker knows (FML 4's constructor is package-private; {@code ConfigTracker.registerConfig} would make FML load and sync it).
     * Its loaded config, saving and reloading events work like a tracked one's; FML itself never opens or closes it.
     */
    public static ModConfig detachedModConfig(ModConfig.Type type, IConfigSpec spec, ModContainer container, String fileName) {
        try {
            java.lang.reflect.Constructor<?> ctor = ModConfig.class.getDeclaredConstructor(ModConfig.Type.class, IConfigSpec.class, ModContainer.class, String.class,
                    java.util.concurrent.locks.ReentrantLock.class);
            org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setAccessible(ctor, true);
            return (ModConfig) ctor.newInstance(type, spec, container, fileName, new java.util.concurrent.locks.ReentrantLock());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot make a config object for " + fileName, e);
        }
    }

    /** The mod's object for a config FML hands out; anything else comes back unchanged. */
    public static Object wrapperOf(Object o) {
        if (o instanceof ModConfig c) {
            LegacyModConfig w = WRAPPERS.get(c);
            if (w != null) return w;
        }
        return o;
    }
}
