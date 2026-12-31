package legacyconnector.v1_20_1;

/**
 * Forge 1.20.1's config spec methods that NeoForge's {@code ModConfigSpec} lacks ({@code forge-call-rewrites.tsv}). Mods build and load their config
 * specs early, some in mixin config plugins ({@code onLoad}), which run before the mixin configs are prepared: a Minecraft class loaded there makes
 * every mixin targeting it fail "loaded too early". These lived in {@code ForgeApi1201}, whose loading and verification resolve Minecraft classes
 * ({@code LevelAccessor} and with it {@code SignalGetter}: the whole ATM7 1.18.2 pack stopped at startup); this class names config classes only
 * ({@code ConfigSpecs1201NoMinecraftClassesTest}).
 */
public final class ConfigSpecs1201 {
    private ConfigSpecs1201() {}

    /** {@code IConfigSpec.self()}: the spec itself (Forge's generic self-type accessor). */
    public static net.neoforged.fml.config.IConfigSpec configSelf(net.neoforged.fml.config.IConfigSpec spec) {
        return spec;
    }

    /**
     * NightConfig's {@code FileNotFoundAction.CREATE_EMPTY} (the default of every file config builder) creates a missing file through
     * {@code ConfigFormat.initEmptyFile(f)}, which opens a {@code BufferedWriter} and never closes it. On Windows the leaked handle stays until the
     * garbage collector reaps it, and until then FML's own atomic write of the same file (REPLACE_ATOMIC move, run when the registered config needs
     * correcting) is denied: a first start without the config file crashed CoFH Core ("Failed to atomically write the config", issue 271). Probes the
     * file with a replace and collects garbage until it is free.
     */
    public static void releaseLeakedConfigFile(java.nio.file.Path file) {
        if (file == null) return;
        java.nio.file.Path probe = file.resolveSibling(file.getFileName() + ".lc-probe");
        for (int i = 0; i < 40; i++) {
            try {
                if (!java.nio.file.Files.exists(file)) return;
                // an open handle (shared for delete) still lets the file be renamed, but not replaced: probe with a replace of the same content
                java.nio.file.Files.write(probe, java.nio.file.Files.readAllBytes(file));
                java.nio.file.Files.move(probe, file, java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (java.io.IOException | RuntimeException e) {
                System.gc();
                try { Thread.sleep(25); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); return; }
            }
        }
        try { java.nio.file.Files.deleteIfExists(probe); } catch (java.io.IOException ignored) { }
    }

    /**
     * Forge's {@code Builder.define(path, defaultValue)} with an enum constant as the default (SilentGear's {@code gear.dummyToolTier = Tiers.WOOD}). Its
     * validator only accepts an object of the default's class, but the file stores the constant by name: read back it is a String, so every load
     * found the config incorrect, corrected and saved it, and the file watcher reloaded the save (a correction every half second for as long as the
     * game ran). Forge did the same; a value read back from the file was also a String where the mod expects the constant. An enum default is
     * defined as {@code defineEnum} here, which accepts the name and answers the constant. A list default ({@code List.of()}) loops the same way: the
     * file reads back another list class than the default's ({@code ArrayList}), so it is defined to accept any list. Any other default is defined as
     * it was.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.neoforged.neoforge.common.ModConfigSpec.ConfigValue builderDefine(net.neoforged.neoforge.common.ModConfigSpec.Builder builder, String path,
            Object defaultValue) {
        if (defaultValue instanceof Enum e) return builder.defineEnum(path, e);
        if (defaultValue instanceof java.util.List) return builder.define(path, defaultValue, o -> o instanceof java.util.List);
        return builder.define(path, defaultValue);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.neoforged.neoforge.common.ModConfigSpec.ConfigValue builderDefine(net.neoforged.neoforge.common.ModConfigSpec.Builder builder,
            java.util.List<String> path, Object defaultValue) {
        if (defaultValue instanceof Enum e) return builder.defineEnum(path, e);
        if (defaultValue instanceof java.util.List) return builder.define(path, defaultValue, o -> o instanceof java.util.List);
        return builder.define(path, defaultValue);
    }

    /** Forge 1.20.1 {@code ForgeConfigSpec.getRaw(path)}: the spec was a config wrapper over its value specs, so this is the spec entry at the path. */
    public static Object specGetRaw(net.neoforged.neoforge.common.ModConfigSpec spec, String path) {
        return spec.getSpec().getRaw(path);
    }

    public static Object specGetRaw(net.neoforged.neoforge.common.ModConfigSpec spec, java.util.List<String> path) {
        return spec.getSpec().getRaw(path);
    }

    /** Forge 1.20.1 {@code IConfigSpec.get(path)} (the spec was an UnmodifiableConfig): the spec entry of a NeoForge config spec, null otherwise. */
    public static Object configSpecGet(net.neoforged.fml.config.IConfigSpec spec, java.util.List<String> path) {
        return spec instanceof net.neoforged.neoforge.common.ModConfigSpec m ? m.getSpec().get(path) : null;
    }

    /** Forge 1.20.1 {@code ForgeConfigSpec.correct(config)}: the number of corrected entries. */
    public static int specCorrect(net.neoforged.neoforge.common.ModConfigSpec spec, com.electronwill.nightconfig.core.CommentedConfig config) {
        return spec.correct(config, (action, path, incorrect, corrected) -> { });
    }

    /** Forge {@code IConfigSpec.correct(config)} through the interface: the number of corrected entries (0 for a spec that does not count them). */
    public static int configCorrect(net.neoforged.fml.config.IConfigSpec spec, com.electronwill.nightconfig.core.CommentedConfig config) {
        if (spec instanceof net.neoforged.neoforge.common.ModConfigSpec m) return specCorrect(m, config);
        spec.correct(config);
        return 0;
    }

    /** Forge {@code IConfigSpec.isCorrect(config)}: NeoForge reads an unmodifiable view, which a commented config already is. */
    public static boolean configIsCorrect(net.neoforged.fml.config.IConfigSpec spec, com.electronwill.nightconfig.core.CommentedConfig config) {
        return spec.isCorrect(config);
    }

    /**
     * Forge {@code IConfigSpec.isCorrecting()}: whether the spec is saving its own corrections (a file watcher skips that change). NeoForge's spec
     * keeps no such flag and its own watcher reloads the file, so no correction of the spec is in progress for the caller.
     */
    public static boolean configIsCorrecting(net.neoforged.fml.config.IConfigSpec spec) {
        return false;
    }

    /** Forge {@code IConfigSpec.afterReload()}: a NeoForge config spec drops its cached values; another spec has none. */
    public static void configAfterReload(net.neoforged.fml.config.IConfigSpec spec) {
        if (spec instanceof net.neoforged.neoforge.common.ModConfigSpec m) m.afterReload();
    }

    /** Forge 1.20.1 {@code ModConfig.acceptSyncedConfig(bytes)}: the server's copy of a config, applied as NeoForge's own config sync does. */
    public static void modConfigAcceptSynced(net.neoforged.fml.config.ModConfig config, byte[] bytes) {
        net.neoforged.fml.config.ConfigTracker.acceptSyncedConfig(config, bytes);
    }

    /**
     * {@code spec.setConfig(config)}: a mod loading its own config file by hand; NeoForge hands the spec a loaded config instead. {@code LoadedConfig} is a
     * package-private record of FML (the interface is sealed), built reflectively with a detached ModConfig and no path, so saving through it is not supported.
     */
    public static void specSetConfig(net.neoforged.neoforge.common.ModConfigSpec spec, com.electronwill.nightconfig.core.CommentedConfig config) {
        try {
            Class<?> type = Class.forName("net.neoforged.fml.config.LoadedConfig", true, net.neoforged.fml.config.IConfigSpec.class.getClassLoader());
            java.lang.reflect.Constructor<?> ctor = type.getDeclaredConstructors()[0];
            org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setAccessible(ctor, true);
            // the spec locks through the config's ModConfig: a detached one (the active mod's container, no file) serves. A mixin config plugin runs before
            // FML lists the mods (no ModList yet, Supplementaries' registry config): the ModConfig has no container then, which it only needs to post a
            // reload event on save, and nothing is saved here (the config is corrected below)
            java.lang.reflect.Constructor<?> modConfigCtor = net.neoforged.fml.config.ModConfig.class.getDeclaredConstructors()[0];
            org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setAccessible(modConfigCtor, true);
            net.neoforged.fml.ModContainer container = net.neoforged.fml.ModList.get() == null ? null
                    : legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(net.neoforged.fml.ModLoadingContext.get());
            Object modConfig = modConfigCtor.newInstance(net.neoforged.fml.config.ModConfig.Type.COMMON, spec, container,
                    "legacy-" + System.identityHashCode(spec) + ".toml", new java.util.concurrent.locks.ReentrantLock());
            // a file config the mod built itself (autosave on) would write the corrected values to the same file FML writes for the registered
            // ModConfig: the two writers collide (REPLACE_ATOMIC move denied on Windows, CoFH Core, issue 271). The spec reads a detached copy; FML's own
            // load of the registered config replaces it.
            com.electronwill.nightconfig.core.CommentedConfig used = config instanceof com.electronwill.nightconfig.core.file.FileConfig ? com.electronwill.nightconfig.core.CommentedConfig.copy(config) : config;
            if (config instanceof com.electronwill.nightconfig.core.file.FileConfig fc) releaseLeakedConfigFile(fc.getNioPath());
            // Forge's setConfig corrected the config itself (missing entries get the spec's defaults). NeoForge's acceptConfig corrects an incorrect
            // config and then saves it through the loaded config, which posts a reload event to the ModConfig's container: called from a mixin config
            // plugin (Supplementaries loads its registry config there) no mod is active, the container is null and the values were never applied. So
            // the config is corrected here, and acceptConfig finds nothing to correct or save. The mod's own file keeps what the mod wrote to it.
            if (!spec.isCorrect(used)) spec.correct(used, (action, path, incorrect, corrected) -> { });
            spec.acceptConfig((net.neoforged.fml.config.IConfigSpec.ILoadedConfig) ctor.newInstance(used, null, modConfig));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not hand a config to " + spec, e);
        }
    }

    /** {@code Builder.build()}: the comments of the spec's ranges are the ones Forge wrote ({@link #forgeRangeComment}). */
    public static net.neoforged.neoforge.common.ModConfigSpec builderBuild(net.neoforged.neoforge.common.ModConfigSpec.Builder builder) {
        net.neoforged.neoforge.common.ModConfigSpec spec = builder.build();
        forgeComments(spec.getSpec());
        return spec;
    }

    /** {@code Builder.configure(consumer)}, which builds the spec itself. */
    public static <T> org.apache.commons.lang3.tuple.Pair<T, net.neoforged.neoforge.common.ModConfigSpec> builderConfigure(
            net.neoforged.neoforge.common.ModConfigSpec.Builder builder,
            java.util.function.Function<net.neoforged.neoforge.common.ModConfigSpec.Builder, T> consumer) {
        T made = consumer.apply(builder);
        return org.apache.commons.lang3.tuple.Pair.of(made, builderBuild(builder));
    }

    private static void forgeComments(com.electronwill.nightconfig.core.UnmodifiableConfig entries) {
        for (Object entry : entries.valueMap().values()) {
            if (entry instanceof com.electronwill.nightconfig.core.UnmodifiableConfig inner) forgeComments(inner);
            else if (entry instanceof net.neoforged.neoforge.common.ModConfigSpec.ValueSpec value && value.getRange() != null) {
                String forge = forgeRangeComment(value.getComment(), String.valueOf(value.getDefault()), value.getRange().toString());
                if (forge.equals(value.getComment())) continue;
                try {
                    java.lang.reflect.Field f = net.neoforged.neoforge.common.ModConfigSpec.ValueSpec.class.getDeclaredField("comment");
                    org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setAccessible(f, true);
                    f.set(value, forge);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector").debug("The comments of a config spec keep NeoForge's form", e);
                    return;
                }
            }
        }
    }

    /**
     * Forge (36 to 47) ended the comment of a value with a range by {@code "Range: 1 ~ 20"}; NeoForge ends it by {@code " Default: 7"} and
     * {@code " Range: 1 ~ 20"}. Any other comment stays as it is.
     */
    static String forgeRangeComment(String comment, String defaultValue, String range) {
        String tail = " Default: " + defaultValue + "\n Range: " + range;
        return comment == null || !comment.endsWith(tail) ? String.valueOf(comment) : comment.substring(0, comment.length() - tail.length()) + "Range: " + range;
    }
}
