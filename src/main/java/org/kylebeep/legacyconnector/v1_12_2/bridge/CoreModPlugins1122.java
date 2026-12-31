package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.DummyModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer;
import net.neoforged.fml.loading.FMLPaths;
import org.kylebeep.legacyconnector.compat.jdk.ResourceCompat;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Constructs 1.12.2 coremod plugins the way FML did before mods loaded: the plugin is instantiated, gets its injectData, and its
 * setup hook runs. FML then constructs and registers any mod containers declared by the plugins. The plugins are
 * driven by reflection, so they work with whatever the legacy plugin interface looks like after relocation.
 */
public final class CoreModPlugins1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/CoreMods");
    private static final String RESOURCE = "META-INF/legacyconnector-coremod.txt";
    private static boolean ran;

    private CoreModPlugins1122() {}

    public static synchronized void runAll(ClassLoader loader) {
        if (ran) return;
        ran = true;
        Set<String> classes = new LinkedHashSet<>();
        Map<String, URL> where = new HashMap<>(); // plugin class -> the resource URL that named it (the translated jar)
        try {
            var urls = loader.getResources(RESOURCE);
            while (urls.hasMoreElements()) {
                URL url = urls.nextElement();
                try (InputStream in = url.openStream()) {
                    // first line: the plugin class; optional second line: the Minecraft version of its jar (other versions' plugins are not ours)
                    String[] lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim().split("\\R");
                    String name = lines[0].trim();
                    boolean other = lines.length > 1 && !lines[1].isBlank() && !"1.12.2".equals(lines[1].trim());
                    if (!name.isEmpty() && !other) {
                        classes.add(name);
                        where.putIfAbsent(name, url);
                    }
                }
            }
        } catch (Exception e) {
            LOG.warn("Could not list legacy coremods: {}", e.toString());
        }
        File gameDir = FMLPaths.GAMEDIR.get().toFile();
        System.setProperty("java.awt.headless", "true");
        List<Object[]> constructed = new ArrayList<>();
        for (String name : classes) {
            try {
                Class<?> cls = load(name, loader, where.get(name));
                var ctor = cls.getDeclaredConstructor();
                ctor.setAccessible(true);
                Object plugin = ctor.newInstance();
                int index = 0;
                for (var a : cls.getAnnotations()) {
                    if (a.annotationType().getSimpleName().equals("SortingIndex")) index = (Integer) a.annotationType().getMethod("value").invoke(a);
                }
                constructed.add(new Object[] {name, plugin, index});
            } catch (Throwable e) {
                if (e instanceof VirtualMachineError vm) throw vm;
                LOG.warn("Legacy coremod {} could not be constructed: {}", name, why(e));
            }
        }
        constructed.sort(Comparator.comparingInt(o -> (Integer) o[2]));
        List<String> names = new ArrayList<>();
        for (Object[] o : constructed) names.add((String) o[0]);
        LOG.info("1.12.2 coremod plugins: {} announced, {} constructed: {}", classes.size(), constructed.size(), names);
        // FML collected the container classes during coremod setup and constructed them during mod discovery.
        Map<String, Class<?>> containers = new LinkedHashMap<>();
        for (Object[] o : constructed) {
            String container = setUp((String) o[0], o[1], loader, gameDir);
            if (container != null && !container.isBlank() && containers.putIfAbsent(container.trim(), o[1].getClass()) == null)
                legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.FMLInjectionData.containers.add(container.trim());
        }
        containers.forEach(CoreModPlugins1122::registerContainer);
        runQueuedTweakers(loader, gameDir);
        org.kylebeep.legacyconnector.core.CoremodStaticState.apply("1.12.2"::equals, name -> load(name, loader, null));
    }

    /**
     * LaunchWrapper ran the tweakers that coremod plugins queued in {@code Launch.blackboard["TweakClasses"]} once the plugins were loaded
     * (acceptOptions, then injectIntoClassLoader); a mod that sets itself up there (its tweaker calls its own init) is otherwise never initialized.
     * Mixin's and FML's own tweakers are left out: their work is done under NeoForge.
     */
    @SuppressWarnings("unchecked")
    private static void runQueuedTweakers(ClassLoader loader, File gameDir) {
        Object queued = legacyconnector.v1_12_2.net.minecraft.launchwrapper.Launch.blackboard.get("TweakClasses");
        if (!(queued instanceof List<?> list) || list.isEmpty()) return;
        List<String> ran = new ArrayList<>();
        for (Object o : List.copyOf(list)) {
            if (!(o instanceof String name) || name.startsWith("org.spongepowered.") || name.startsWith("net.minecraftforge.fml.")
                    || name.startsWith("legacyconnector.v1_12_2.net.minecraftforge.fml.") || name.startsWith("cpw.mods.")) continue;
            try {
                Class<?> cls = load(name, loader, null);
                if (!legacyconnector.v1_12_2.net.minecraft.launchwrapper.ITweaker.class.isAssignableFrom(cls)) continue;
                var ctor = cls.getDeclaredConstructor();
                ctor.setAccessible(true);
                var tweaker = (legacyconnector.v1_12_2.net.minecraft.launchwrapper.ITweaker) ctor.newInstance();
                tweaker.acceptOptions(new ArrayList<>(), gameDir, legacyconnector.v1_12_2.net.minecraft.launchwrapper.Launch.assetsDir, null);
                tweaker.injectIntoClassLoader(legacyconnector.v1_12_2.net.minecraft.launchwrapper.Launch.classLoader);
                ran.add(name);
            } catch (Throwable e) {
                if (e instanceof VirtualMachineError vm) throw vm;
                LOG.warn("Legacy tweaker {} could not run: {}", name, why(e));
            }
        }
        if (!ran.isEmpty()) LOG.info("1.12.2 tweakers queued by coremods run: {}", ran);
    }

    /**
     * The plugin class through the game's class loader; when that cannot see it (the coremod's package sits in a module the context loader does
     * not resolve: EnderCore's plugin lives in a nested jar of its own, Mekanism's in a split part), through the loaders of the legacy mods' own
     * classes, which are the ones that can reach every translated jar. A failure says which jar the plugin was announced from.
     */
    private static Class<?> load(String name, ClassLoader loader, URL announcedBy) throws ClassNotFoundException {
        try {
            return Class.forName(name, true, loader);
        } catch (ClassNotFoundException first) {
            Set<ClassLoader> tried = new LinkedHashSet<>();
            tried.add(loader);
            for (var mod : LegacyMods.all()) {
                for (Class<?> c : new Class<?>[] {mod.mainClass, mod.instance == null ? null : mod.instance.getClass()}) {
                    if (c == null || c.getClassLoader() == null || !tried.add(c.getClassLoader())) continue;
                    try {
                        return Class.forName(name, true, c.getClassLoader());
                    } catch (ClassNotFoundException next) {
                        // try the next loader
                    }
                }
            }
            LOG.warn("Legacy coremod {} is announced by {} but no class loader ({} tried) can load it", name, announcedBy, tried.size());
            throw first;
        }
    }

    private static String setUp(String name, Object plugin, ClassLoader loader, File gameDir) {
        var launchLoader = legacyconnector.v1_12_2.net.minecraft.launchwrapper.Launch.classLoader;
        try {
            File source = sourceOf(plugin.getClass());
            List<String> transformers = new ArrayList<>();
            Method declared = find(plugin.getClass(), "getASMTransformerClass");
            if (declared != null && declared.invoke(plugin) instanceof String[] names) {
                for (String transformer : names) {
                    if (transformer != null && !transformer.isBlank()) launchLoader.registerTransformer(transformer.trim());
                    if (transformer != null) transformers.add(transformer);
                }
            }
            legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.CoreModManager.getTransformers()
                    .put(shownName(plugin.getClass()) + " (" + (source == null ? "unknown" : source.getName()) + ")", transformers);
            Method inject = find(plugin.getClass(), "injectData", Map.class);
            if (inject != null) inject.invoke(plugin, pluginData(gameDir, source));
            Method setupClass = find(plugin.getClass(), "getSetupClass");
            String setup = setupClass == null ? null : (String) setupClass.invoke(plugin);
            if (setup != null && !setup.isBlank()) {
                Object hook = Class.forName(setup, true, loader).getDeclaredConstructor().newInstance();
                Method hookInject = find(hook.getClass(), "injectData", Map.class);
                if (hookInject != null) hookInject.invoke(hook, hookData(gameDir, source, launchLoader));
                Method call = find(hook.getClass(), "call");
                if (call != null) call.invoke(hook);
            }
            Method getContainer = find(plugin.getClass(), "getModContainerClass");
            return getContainer == null ? null : (String) getContainer.invoke(plugin);
        } catch (Throwable e) {
            if (e instanceof VirtualMachineError vm) throw vm;
            LOG.warn("Legacy coremod {} failed during setup: {}", name, why(e));
            return null;
        }
    }

    /**
     * What FML hands a coremod plugin ({@code CoreModManager.FMLPluginWrapper.injectIntoClassLoader}): these four keys and no others.
     *
     * <p>Production stance, as the loader's build-time coremod stage (LegacyCoreModTransformers) and Launch.blackboard["fml.deobfuscatedEnvironment"]
     * = false already say. A plugin told "development environment" reads ForgeGradle's fields.csv/methods.csv (GradleStartCommon.CSV_DIR),
     * which do not exist here; told "production" it uses SRG names, and reflection resolves both kinds (ReflectionCompat + SrgNames, the
     * shim ReflectionHelper's name lists).
     */
    static Map<String, Object> pluginData(File gameDir, File source) {
        Map<String, Object> data = new HashMap<>();
        data.put("mcLocation", gameDir);
        data.put("coremodList", new ArrayList<>());
        data.put("runtimeDeobfuscationEnabled", Boolean.TRUE);
        data.put("coremodLocation", source);
        return data;
    }

    /**
     * What FML hands a coremod's setup class ({@code IFMLCallHook}), a map of its own: these five keys. Library plugins load their own classes through the
     * class loader in it (language adapters).
     */
    static Map<String, Object> hookData(File gameDir, File source, Object launchLoader) {
        Map<String, Object> data = new HashMap<>();
        data.put("runtimeDeobfuscationEnabled", Boolean.TRUE);
        data.put("mcLocation", gameDir);
        data.put("classLoader", launchLoader);
        data.put("coremodLocation", source);
        data.put("deobfuscationFileName", legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.FMLInjectionData.debfuscationDataName());
        return data;
    }

    /** The coremod's name: its {@code @Name}, else the plugin's simple class name. */
    private static String shownName(Class<?> plugin) throws ReflectiveOperationException {
        for (var a : plugin.getAnnotations()) {
            if (a.annotationType().getSimpleName().equals("Name") && a.annotationType().getMethod("value").invoke(a) instanceof String name && !name.isEmpty()) return name;
        }
        return plugin.getName().substring(plugin.getName().lastIndexOf('.') + 1);
    }

    private static File sourceOf(Class<?> plugin) {
        var mod = LegacyMods.find(plugin.getModule().getName());
        if (mod != null) return mod.originalFile().toFile();
        var source = plugin.getProtectionDomain().getCodeSource();
        URL url = source == null ? null : ResourceCompat.fileLocation(source);
        try {
            return url != null && "file".equals(url.getProtocol()) ? new File(url.toURI()) : null;
        } catch (java.net.URISyntaxException | IllegalArgumentException e) {
            return null;
        }
    }

    private static void registerContainer(String name, Class<?> plugin) {
        try {
            var type = Class.forName(name, true, plugin.getClassLoader()).asSubclass(ModContainer.class);
            ModContainer container = type.getConstructor().newInstance();
            if (container instanceof DummyModContainer dummy && dummy.mcc$source == null) dummy.mcc$source = sourceOf(plugin);
            Loader.mcc$addCoreModContainer(container);
            if (container.getModId() != null) Loader.mcc$registerCoreModBus(container);
        } catch (Throwable e) {
            if (e instanceof VirtualMachineError vm) throw vm;
            LOG.warn("Legacy coremod {} could not create its container {}: {}", plugin.getName(), name, why(e));
        }
    }

    /** The reason behind a reflective call's wrapper (InvocationTargetException says nothing): the innermost cause and where it was thrown. */
    private static String why(Throwable e) {
        Throwable t = e;
        for (int i = 0; i < 10 && t.getCause() != null && t.getCause() != t; i++) t = t.getCause();
        StackTraceElement[] st = t.getStackTrace();
        return t + (st.length > 0 ? " at " + st[0] : "");
    }

    private static Method find(Class<?> cls, String name, Class<?>... params) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException e) {
                // look further up
            }
        }
        for (Class<?> i : cls.getInterfaces()) {
            Method m = find(i, name, params);
            if (m != null) return m;
        }
        return null;
    }
}
