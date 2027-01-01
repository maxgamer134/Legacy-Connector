package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.com.gtnewhorizon.gtnhmixins.IEarlyMixinLoader;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.IFMLCallHook;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.IFMLLoadingPlugin;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Constructs legacy coremod plugins the way FML did before mods loaded: the plugin is instantiated, gets its
 * injectData, and its setup hook runs. Many mods check that their coremod was loaded (or are configured by it).
 * Their class transformers already ran over the legacy mod classes before translation (LegacyCoreModTransformers);
 * those aimed at 1.7.10 Minecraft classes have nothing to patch.
 */
public final class CoreModPlugins {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/CoreMods");
    private static final String RESOURCE = "META-INF/legacyconnector-coremod.txt";
    private static final String TWEAKERS = "META-INF/legacyconnector-tweaker.txt";
    private static boolean ran;

    private CoreModPlugins() {}

    public static synchronized void runAll(ClassLoader loader) {
        if (ran) return;
        ran = true;
        Set<String> classes = new LinkedHashSet<>();
        Map<String, String> versions = new HashMap<>(); // plugin class -> Minecraft version of its jar
        try {
            var urls = loader.getResources(RESOURCE);
            while (urls.hasMoreElements()) {
                URL url = urls.nextElement();
                try (InputStream in = url.openStream()) {
                    // first line: the plugin class; optional second line: the Minecraft version of its jar
                    String[] lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim().split("\\R");
                    String name = lines[0].trim();
                    // a plugin of a jar whose version runs on another platform (1.12.2) is constructed by that platform's runner: once, as FML did
                    boolean other = lines.length > 1 && !lines[1].isBlank()
                            && !"1.7.10".equals(org.kylebeep.legacyconnector.core.LegacyMods.family(lines[1].trim()));
                    if (!name.isEmpty() && !other) {
                        classes.add(name);
                        if (lines.length > 1 && !lines[1].isBlank()) versions.put(name, lines[1].trim());
                    }
                }
            }
        } catch (Exception e) {
            LOG.warn("Could not list legacy coremods: {}", e.toString());
        }
        List<Object> plugins = new ArrayList<>();
        File gameDir = FMLPaths.GAMEDIR.get().toFile();
        // Plugins may show download dialogs (CodeChickenCore's DepLoader); there is no one to answer them.
        System.setProperty("java.awt.headless", "true");
        // As FML: every plugin is constructed first; then, by sorting index, each is set up (plugins check each
        // other's state there, e.g. OpenBlocks requires OpenModsLib's plugin to have run).
        List<Object[]> constructed = new ArrayList<>();
        for (String name : classes) {
            timed(name, loader, () -> {
                legacyconnector.v1_7_10.cpw.mods.fml.relauncher.FMLInjectionData.mcc$setMcVersion(versions.getOrDefault(name, "1.7.10"));
                var launch = legacyconnector.v1_7_10.net.minecraft.launchwrapper.Launch.classLoader;
                launch.addTransformerExclusion(name); // as FML, before it loads the class
                Class<?> cls = Class.forName(name, true, loader);
                var excluded = cls.getAnnotation(IFMLLoadingPlugin.TransformerExclusions.class);
                if (excluded != null) for (String prefix : excluded.value()) launch.addTransformerExclusion(prefix);
                Object plugin = cls.getDeclaredConstructor().newInstance();
                var index = cls.getAnnotation(IFMLLoadingPlugin.SortingIndex.class);
                synchronized (plugins) {
                    plugins.add(plugin);
                    constructed.add(new Object[] {name, plugin, index == null ? 0 : index.value()});
                }
            });
        }
        List<Object[]> ordered;
        synchronized (plugins) {
            ordered = new ArrayList<>(constructed);
        }
        ordered.sort(java.util.Comparator.comparingInt(o -> (Integer) o[2]));
        Set<String> loaded = coreModNames(plugins, loader);
        for (Object[] o : ordered) {
            if (o[1] instanceof IEarlyMixinLoader early) timed((String) o[0], loader, () -> askForMixins(early, loaded));
        }
        runTweakers(loader, gameDir);
        for (Object[] o : ordered) {
            String name = (String) o[0];
            timed(name, loader, () -> {
                legacyconnector.v1_7_10.cpw.mods.fml.relauncher.FMLInjectionData.mcc$setMcVersion(versions.getOrDefault(name, "1.7.10"));
                setUp(name, o[1], loader, gameDir, plugins);
            });
        }
        org.kylebeep.legacyconnector.core.CoremodStaticState.apply(mc -> !mc.equals("1.12.2"), name -> Class.forName(name, true, loader));
    }

    /**
     * The tweakers the mods' manifests name, by their {@code TweakOrder}: made, given the launch options and the class loader as LaunchWrapper did. The transformers they
     * register ran over the mods' classes before the translation; what the mod's own code asks of its tweaker is set up here.
     */
    static void runTweakers(ClassLoader loader, File gameDir) {
        List<Map.Entry<Integer, String>> tweakers = new ArrayList<>();
        try {
            var urls = loader.getResources(TWEAKERS);
            while (urls.hasMoreElements()) {
                try (InputStream in = urls.nextElement().openStream()) {
                    String[] lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim().split("\\R");
                    tweakers.add(Map.entry(lines.length > 1 ? Integer.parseInt(lines[1].trim()) : 0, lines[0].trim()));
                }
            }
        } catch (java.io.IOException | RuntimeException e) {
            LOG.warn("Could not list the mods' tweakers: {}", e.toString());
        }
        tweakers.sort(Map.Entry.<Integer, String>comparingByKey().thenComparing(Map.Entry.comparingByValue()));
        for (var t : tweakers) {
            timed(t.getValue(), loader, () -> {
                Object made = Class.forName(t.getValue(), true, loader).getDeclaredConstructor().newInstance();
                if (!(made instanceof legacyconnector.v1_7_10.net.minecraft.launchwrapper.ITweaker tweaker)) return;
                tweaker.acceptOptions(new ArrayList<>(), gameDir, new File(gameDir, "assets"), null);
                tweaker.injectIntoClassLoader(legacyconnector.v1_7_10.net.minecraft.launchwrapper.Launch.classLoader);
                LOG.info("Legacy tweaker {} ran", t.getValue());
            });
        }
    }

    /** What the coremods listed: {@code <config> <mixin>}. */
    private static final Set<String> MIXINS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * GTNH Mixins asked each coremod for its mixins as the first thing after the coremods were made. Mods set themselves up in that call: one reads all its config
     * files there and nowhere else, and without it ran with every switch off. The answer decides which handlers of those mixins on Minecraft's classes the
     * places of {@link CoremodSites} call ({@link #listsMixin}): it depends on the side, the mod's config and the other coremods.
     */
    static void askForMixins(IEarlyMixinLoader plugin, Set<String> loadedCoreMods) {
        String config = plugin.getMixinConfig();
        List<String> mixins = plugin.getMixins(loadedCoreMods);
        if (config != null && mixins != null) for (String mixin : mixins) MIXINS.add(config + " " + mixin);
    }

    /** Whether a coremod's own list names the mixin ({@code <config> <mixin>}); not for a coremod that could not be asked. */
    static boolean listsMixin(String configAndMixin) {
        return MIXINS.contains(configAndMixin);
    }

    /** The names GTNH Mixins gave: what each plugin's toString has in front of "@" (its class name), and a library it knew by one of its classes. */
    static Set<String> coreModNames(List<Object> plugins, ClassLoader loader) {
        Set<String> out = new java.util.HashSet<>();
        if (loader.getResource("codechicken/lib/asm/ModularASMTransformer.class") != null) out.add("codechicken.lib");
        for (Object plugin : plugins) out.add(plugin.toString().split("@")[0]);
        return out;
    }

    private interface Step {
        void run() throws Throwable;
    }

    /** One step of a plugin, on its own thread with a time limit: a network wait must not block startup. */
    private static void timed(String name, ClassLoader loader, Step step) {
        Thread worker = new Thread(() -> {
            try {
                step.run();
            } catch (Throwable t) {
                Throwable root = t;
                while ((root instanceof java.lang.reflect.InvocationTargetException || root instanceof ExceptionInInitializerError)
                        && root.getCause() != null) root = root.getCause();
                LOG.warn("Legacy coremod {} could not be loaded: {}", name, root.toString(), root);
            }
        }, "Legacy Connector coremod " + name);
        worker.setDaemon(true);
        worker.setContextClassLoader(loader);
        worker.start();
        try {
            worker.join(30_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (worker.isAlive()) LOG.warn("Legacy coremod {} is still running after 30 s; continuing without waiting for it", name);
    }

    private static void setUp(String name, Object plugin, ClassLoader loader, File gameDir, List<Object> plugins) throws Throwable {
        if (!(plugin instanceof IFMLLoadingPlugin p)) return;
        Class<?> cls = plugin.getClass();
        // As FML: the transformers exist before injectData, which may configure them. They were already applied to
        // the legacy classes before translation; these instances only serve the plugin's own code.
        String[] transformers = p.getASMTransformerClass();
        if (transformers != null) for (String t : transformers) {
            if (t == null || t.isBlank()) continue;
            try {
                Object instance = Class.forName(t.trim(), true, loader).getDeclaredConstructor().newInstance();
                // Mods ask the launch class loader whether their transformer is installed (anti-tamper checks).
                if (instance instanceof legacyconnector.v1_7_10.net.minecraft.launchwrapper.IClassTransformer ct) {
                    legacyconnector.v1_7_10.net.minecraft.launchwrapper.Launch.classLoader.getTransformers().add(ct);
                }
            } catch (Throwable e) {
                LOG.debug("Legacy coremod {}: transformer {} could not be created: {}", name, t, e.toString());
            }
        }
        Map<String, Object> data = baseData(gameDir, cls);
        data.put("coremodList", plugins);
        p.injectData(data);
        // FML registered the plugin's mod container as a mod: mods check isModLoaded("<its id>").
        List<String> listed = legacyconnector.v1_7_10.cpw.mods.fml.relauncher.FMLInjectionData.containers;
        Set<String> containerClasses = new LinkedHashSet<>();
        String own = p.getModContainerClass();
        if (own != null) containerClasses.add(own);
        for (String c : List.copyOf(listed)) if (LISTED_CONTAINERS.add(c)) containerClasses.add(c); // those the plugin put on FML's own list
        for (String containerClass : containerClasses) {
            if (containerClass.isEmpty()) continue;
            Object container = containerClass.equals(cls.getName()) ? plugin
                    : Class.forName(containerClass, true, loader).getDeclaredConstructor().newInstance();
            if (container instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer mc) {
                if (mc instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.DummyModContainer d && d.mcc$source == null) d.mcc$source = location(cls);
                legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$addCoreModContainer(mc);
                legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$registerCoreModBus(mc);
            }
        }
        String setup = p.getSetupClass();
        if (setup != null && !setup.isEmpty()) {
            Object hook = Class.forName(setup, true, loader).getDeclaredConstructor().newInstance();
            if (hook instanceof IFMLCallHook h) {
                h.injectData(hookData(gameDir, cls, legacyconnector.v1_7_10.net.minecraft.launchwrapper.Launch.classLoader));
                h.call();
            }
        }
        LOG.info("Legacy coremod {} loaded", name);
    }

    /** What FML hands a coremod's setup class: the last key is {@code FMLInjectionData.debfuscationDataName()}, the resource with the SRG names. */
    static Map<String, Object> hookData(File gameDir, Class<?> plugin, Object launchLoader) {
        Map<String, Object> data = baseData(gameDir, plugin);
        data.put("classLoader", launchLoader);
        data.put("deobfuscationFileName", "/deobfuscation_data-1.7.10.lzma");
        return data;
    }

    /** The entries of FML's list of extra mod containers that are registered already. */
    private static final Set<String> LISTED_CONTAINERS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static Map<String, Object> baseData(File gameDir, Class<?> plugin) {
        Map<String, Object> data = new HashMap<>();
        data.put("mcLocation", gameDir);
        // A production environment (translated code uses MCP names; string SRG names are renamed at translation).
        data.put("runtimeDeobfuscationEnabled", Boolean.TRUE);
        data.put("coremodLocation", location(plugin));
        return data;
    }

    private static File location(Class<?> cls) {
        try {
            var src = cls.getProtectionDomain().getCodeSource();
            if (src == null || src.getLocation() == null) return null;
            var uri = org.kylebeep.legacyconnector.compat.jdk.ResourceCompat.fileLocation(src).toURI();
            return "file".equals(uri.getScheme()) ? new File(uri) : null;
        } catch (Exception e) {
            return null;
        }
    }
}
