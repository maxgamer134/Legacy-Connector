package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.concurrent.ConcurrentCommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.io.ParsingMode;
import com.electronwill.nightconfig.core.utils.CommentedConfigWrapper;
import com.electronwill.nightconfig.toml.TomlFormat;
import java.io.File;
import java.lang.invoke.MethodHandle;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import legacyconnector.v1_20_1.net.minecraftforge.fml.config.LegacyModConfig;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The private state of Forge 1.20.1's {@code ForgeConfigSpec} that mods reach into. Forge kept the loaded file as {@code Config childConfig}, a
 * {@code CommentedFileConfig} once the file was open; mods reflect it for the file's path, to save it, or to read values and comments. NeoForge 1.21.1's
 * spec (the loader renames {@code ForgeConfigSpec} to it) holds an {@code ILoadedConfig}: the data in memory and the path it is written to. The field is
 * answered with a {@code CommentedFileConfig} over that loaded config ({@link #childConfig}): its values and comments are the loaded data itself,
 * {@code getNioPath()} is the file, {@code save()} writes it (NeoForge then fires the reloading event, which Forge's file watcher did after a save), and
 * {@code load()} reads the file into the data again.
 * <p>
 * Reached through {@code getDeclaredField("childConfig")} / {@code ObfuscationReflectionHelper.findField} (a stand-in field the rewritten
 * {@code Field.get} answers, see {@code Early1201}), and through a field read or {@code @Accessor} in mod code ({@code mc-calls.tsv}).
 */
public final class ForgeConfigInternals1201 {
    /** The field {@code Class.getDeclaredField(spec, "childConfig")} answers; {@code Field.get} on it is {@link #childConfig}. */
    public static Config childConfig;

    /**
     * The field {@code Class.getDeclaredField(ModConfig.class, "configData")} answers: Forge's private data of a {@code ModConfig}, which FML 4 keeps as
     * its loaded config. A library that opens a config file itself writes it there before handing it to the spec; {@code Field.get} is
     * {@code getConfigData()}, {@code Field.set} stores the data ({@code ReflectiveAdapters1201.storeConfigData}).
     */
    public static CommentedConfig configData;

    private static final Map<Object, FileView> VIEWS = new WeakHashMap<>();
    private static volatile MethodHandle loadedConfigGetter;

    private ForgeConfigInternals1201() {
    }

    /** Whether {@code name} on {@code owner} is Forge's {@code ForgeConfigSpec.childConfig}. */
    public static boolean isChildConfig(Class<?> owner, String name) {
        return "childConfig".equals(name) && owner != null && ModConfigSpec.class.isAssignableFrom(owner);
    }

    /** Whether {@code name} on {@code owner} is Forge's {@code ModConfig.configData}. */
    public static boolean isConfigData(Class<?> owner, String name) {
        return "configData".equals(name) && owner != null && net.neoforged.fml.config.ModConfig.class.isAssignableFrom(owner);
    }

    /** The stand-in field of {@code configData}. */
    public static java.lang.reflect.Field configDataField() {
        try {
            return ForgeConfigInternals1201.class.getField("configData");
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code Field.get} on a stand-in field of this class. */
    public static Object get(java.lang.reflect.Field field, Object target) {
        if ("configData".equals(field.getName())) return dataOf(LegacyModConfig.modConfigOf(target)); // the field, not a subclass's getConfigData()
        return childConfig(target);
    }

    /** {@code Field.set} on a stand-in field of this class: {@code configData} stores the data; {@code childConfig} is not written (Forge's own loader did). */
    public static void set(java.lang.reflect.Field field, Object target, Object value) {
        if ("configData".equals(field.getName()) && target instanceof net.neoforged.fml.config.ModConfig config && value instanceof CommentedConfig data) {
            ReflectiveAdapters1201.storeConfigData(config, data);
        }
    }

    private static final Map<Object, FileView> DATA = new WeakHashMap<>();

    /**
     * Forge's {@code ModConfig.configData}: null while nothing is loaded, a {@code CommentedFileConfig} for a config with a file (mods cast it for the
     * path or to save it), the plain data for one a server sent. One object per loaded config.
     */
    public static CommentedConfig dataOf(net.neoforged.fml.config.ModConfig config) {
        IConfigSpec.ILoadedConfig loaded = config == null ? null : config.getLoadedConfig();
        if (loaded == null) return null;
        if (loaded.config() instanceof CommentedFileConfig file) return file;
        Path path = pathOf(loaded);
        if (path == null) return loaded.config();
        synchronized (DATA) {
            FileView view = DATA.get(config);
            if (view == null || view.loaded != loaded) DATA.put(config, view = new FileView(loaded, path, config.getSpec() instanceof ModConfigSpec s ? s : null));
            return view;
        }
    }

    /** The stand-in field of {@code childConfig}. */
    public static java.lang.reflect.Field childConfigField() {
        try {
            return ForgeConfigInternals1201.class.getField("childConfig");
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean isStandIn(java.lang.reflect.Field field) {
        return field.getDeclaringClass() == ForgeConfigInternals1201.class && (field.getName().equals("childConfig") || field.getName().equals("configData"));
    }

    /** {@code spec.childConfig}: the loaded config of the spec as a file config, or null while it is not loaded (as in Forge). */
    public static Config childConfig(Object spec) {
        IConfigSpec.ILoadedConfig loaded = loadedConfig(spec);
        if (loaded == null) return null;
        synchronized (VIEWS) {
            FileView view = VIEWS.get(spec);
            if (view == null || view.loaded != loaded) {
                view = new FileView(loaded, pathOf(loaded), spec instanceof ModConfigSpec s ? s : null);
                VIEWS.put(spec, view);
            }
            return view;
        }
    }

    /** {@code spec.childConfig} read in mod code (a field read the loader rewrote, or an {@code @Accessor}). */
    public static Config childConfig(ModConfigSpec spec) {
        return childConfig((Object) spec);
    }

    /** NeoForge's {@code ModConfigSpec.loadedConfig} (private). */
    static IConfigSpec.ILoadedConfig loadedConfig(Object spec) {
        if (!(spec instanceof ModConfigSpec s) || !s.isLoaded()) return null;
        try {
            MethodHandle getter = loadedConfigGetter;
            if (getter == null) {
                java.lang.reflect.Field f = ModConfigSpec.class.getDeclaredField("loadedConfig");
                f.setAccessible(true);
                loadedConfigGetter = getter = java.lang.invoke.MethodHandles.lookup().unreflectGetter(f);
            }
            return (IConfigSpec.ILoadedConfig) getter.invoke(s);
        } catch (Throwable e) {
            return null;
        }
    }

    /** Loaded configs whose {@code save()} is running on this thread (the Reloading event it dispatches included). */
    private static final ThreadLocal<java.util.Set<Object>> SAVING = ThreadLocal.withInitial(() -> java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    /**
     * A legacy {@code config.save()}. Forge 1.19.2 / 1.20.1 wrote the file and told the mod nothing; NeoForge's {@code save()} also dispatches
     * {@code ModConfigEvent.Reloading} at once, and a mod that saves from its own Reloading handler (to write back corrected values) looped until the stack
     * ran out. A save of the same config inside that dispatch writes the file only.
     */
    public static void save(IConfigSpec.ILoadedConfig loaded) {
        if (loaded == null) return;
        java.util.Set<Object> saving = SAVING.get();
        if (!saving.add(loaded)) {
            Path path = pathOf(loaded);
            if (path != null) {
                try {
                    TomlFormat.instance().createWriter().write(loaded.config(), path, com.electronwill.nightconfig.core.io.WritingMode.REPLACE);
                } catch (RuntimeException e) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/Config").warn("Legacy Connector: config {} could not be written: {}", path, e.toString());
                }
            }
            return;
        }
        try {
            loaded.save();
        } finally {
            saving.remove(loaded);
        }
    }

    /** The path of a loaded config ({@code LoadedConfig} is a package-private record of FML: read through its accessor). */
    static Path pathOf(IConfigSpec.ILoadedConfig loaded) {
        try {
            java.lang.reflect.Method m = loaded.getClass().getDeclaredMethod("path");
            m.setAccessible(true);
            return (Path) m.invoke(loaded);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Forge's {@code childConfig} as a {@code CommentedFileConfig} over NeoForge's loaded config. */
    static final class FileView extends CommentedConfigWrapper<CommentedConfig> implements CommentedFileConfig {
        final IConfigSpec.ILoadedConfig loaded;
        private final Path path;
        private final ModConfigSpec spec;

        FileView(IConfigSpec.ILoadedConfig loaded, Path path, ModConfigSpec spec) {
            super(loaded.config());
            this.loaded = loaded;
            this.path = path;
            this.spec = spec;
        }

        @Override
        public File getFile() {
            return path == null ? null : path.toFile();
        }

        @Override
        public Path getNioPath() {
            return path;
        }

        @Override
        public void save() {
            ForgeConfigInternals1201.save(loaded);
        }

        @Override
        public void load() {
            if (path == null || !Files.exists(path)) return;
            TomlFormat.instance().createParser().parse(path, config, ParsingMode.REPLACE, com.electronwill.nightconfig.core.file.FileNotFoundAction.READ_NOTHING);
            // the spec's values cache what they read: they answer the file's values again, as after Forge's reload of a changed file
            if (spec != null) spec.afterReload();
        }

        @Override
        public void close() {
            // the file belongs to FML, which closes it
        }

        @Override
        public <R> R bulkCommentedUpdate(Function<? super CommentedConfig, R> action) {
            if (config instanceof ConcurrentCommentedConfig concurrent) return concurrent.bulkCommentedUpdate(action);
            synchronized (this) {
                return action.apply(config);
            }
        }

        @Override
        public <R> R bulkCommentedRead(Function<? super com.electronwill.nightconfig.core.UnmodifiableCommentedConfig, R> action) {
            if (config instanceof ConcurrentCommentedConfig concurrent) return concurrent.bulkCommentedRead(action);
            synchronized (this) {
                return action.apply(config);
            }
        }

        @Override
        public <R> R bulkRead(Function<? super com.electronwill.nightconfig.core.UnmodifiableConfig, R> action) {
            return bulkCommentedRead(action::apply);
        }

        @Override
        public <R> R bulkUpdate(Function<? super Config, R> action) {
            return bulkCommentedUpdate(action::apply);
        }

        @Override
        public ConcurrentCommentedConfig createSubConfig() {
            return config instanceof ConcurrentCommentedConfig concurrent ? concurrent.createSubConfig() : null;
        }
    }
    // --- ATM8 client gaps
    // Forge's ForgeConfigSpec (1.19.2 and 1.20.1) was an UnmodifiableConfig wrapping its tree of value specs; NeoForge's ModConfigSpec is not one any more
    // (getSpec() answers that tree). A mod handing its spec on as an UnmodifiableConfig and reading it through the interface (a config screen walking specs
    // and values side by side) failed with IncompatibleClassChangeError: these helpers (forge-call-rewrites.tsv) read a spec's tree, any other config as before.

    /** The config a call on {@code config} reads: a NeoForge config spec's tree of value specs, else {@code config}. */
    public static com.electronwill.nightconfig.core.UnmodifiableConfig configOf(Object config) {
        return config instanceof net.neoforged.neoforge.common.ModConfigSpec spec ? spec.getSpec() : (com.electronwill.nightconfig.core.UnmodifiableConfig) config;
    }

    public static <T> T configGet(com.electronwill.nightconfig.core.UnmodifiableConfig config, String path) {
        return configOf(config).get(path);
    }

    public static <T> T configGet(com.electronwill.nightconfig.core.UnmodifiableConfig config, java.util.List<String> path) {
        return configOf(config).get(path);
    }

    public static <T> T configGetRaw(com.electronwill.nightconfig.core.UnmodifiableConfig config, String path) {
        return configOf(config).getRaw(path);
    }

    public static <T> T configGetRaw(com.electronwill.nightconfig.core.UnmodifiableConfig config, java.util.List<String> path) {
        return configOf(config).getRaw(path);
    }

    public static <T> java.util.Optional<T> configGetOptional(com.electronwill.nightconfig.core.UnmodifiableConfig config, String path) {
        return configOf(config).getOptional(path);
    }

    public static <T> java.util.Optional<T> configGetOptional(com.electronwill.nightconfig.core.UnmodifiableConfig config, java.util.List<String> path) {
        return configOf(config).getOptional(path);
    }

    public static boolean configContains(com.electronwill.nightconfig.core.UnmodifiableConfig config, String path) {
        return configOf(config).contains(path);
    }

    public static boolean configContains(com.electronwill.nightconfig.core.UnmodifiableConfig config, java.util.List<String> path) {
        return configOf(config).contains(path);
    }

    public static java.util.Map<String, Object> configValueMap(com.electronwill.nightconfig.core.UnmodifiableConfig config) {
        return configOf(config).valueMap();
    }

    public static java.util.Set<? extends com.electronwill.nightconfig.core.UnmodifiableConfig.Entry> configEntrySet(com.electronwill.nightconfig.core.UnmodifiableConfig config) {
        return configOf(config).entrySet();
    }

    public static int configSize(com.electronwill.nightconfig.core.UnmodifiableConfig config) {
        return configOf(config).size();
    }

    public static boolean configIsEmpty(com.electronwill.nightconfig.core.UnmodifiableConfig config) {
        return configOf(config).isEmpty();
    }
    // --- END ATM8 client gaps
}
