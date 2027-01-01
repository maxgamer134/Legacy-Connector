package net.minecraftforge.fml.relauncher;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.launchwrapper.ITweaker;
import net.minecraft.launchwrapper.LaunchClassLoader;
import org.apache.logging.log4j.Level;

/**
 * The parts of FML's coremod manager that plugins read or reach into by reflection: the lists of ignored and loaded coremods, and the
 * {@code loadPlugins} list a plugin adds another plugin's wrapper to. Legacy Connector loads the plugins itself (LegacyCoreModTransformers);
 * it takes the wrappers added to {@code loadPlugins} while a plugin was constructed.
 */
public class CoreModManager {
    /** FML's flag for a development (MCP-named) game; hook libraries read it by reflection to pick names. Production: false. */
    private static boolean deobfuscatedEnvironment = false;
    private static final List<String> ignoredModFiles = new ArrayList<>();
    private static final List<String> reparsedCoremods = new ArrayList<>();
    private static final List<String> accessTransformers = new ArrayList<>();
    /** The game folder; plugins read it by reflection to find their neighbours' jars. */
    private static File mcDir = net.minecraft.launchwrapper.Launch.minecraftHome;
    private static final List<String> loadedCoremods = new ArrayList<>();
    private static final Map<String, List<String>> transformers = new HashMap<>();
    private static List<FMLPluginWrapper> loadPlugins = new ArrayList<>();
    /** FML's order of the tweakers (class name to index): a plugin that queues a tweaker of its own puts its place in here by reflection. */
    private static Map<String, Integer> tweakSorting = new HashMap<>();

    static {
        // FML's list starts with its own plugins; plugins that add theirs reflectively count on those positions
        loadPlugins.add(new FMLPluginWrapper("FMLCorePlugin", new FMLCorePlugin(), null, Integer.MIN_VALUE));
        loadPlugins.add(new FMLPluginWrapper("FMLForgePlugin", new FMLCorePlugin(), null, Integer.MIN_VALUE));
    }

    public static List<String> getIgnoredMods() {
        return ignoredModFiles;
    }

    /** FML's live list; a String[] here made every plugin that asks for it fail (NoSuchMethodError), and its transformers were lost. */
    public static List<String> getReparseableCoremods() {
        return reparsedCoremods;
    }

    public static List<String> getAccessTransformers() {
        return accessTransformers;
    }

    public static List<String> getLoadedCoremods() {
        return loadedCoremods;
    }

    /** FML's live map of coremod display names to registered transformer class names. */
    public static Map<String, List<String>> getTransformers() {
        return transformers;
    }

    /** Called by the hosting loader after a plugin's transformer instances are created. */
    public static void mcc$recordTransformers(IFMLLoadingPlugin plugin, File location, List<String> names) {
        Class<?> cls = plugin.getClass();
        IFMLLoadingPlugin.Name annotation = cls.getAnnotation(IFMLLoadingPlugin.Name.class);
        String name = annotation == null || annotation.value().isEmpty() ? cls.getSimpleName() : annotation.value();
        transformers.put(name + " (" + (location == null ? "unknown" : location.getName()) + ")", new ArrayList<>(names));
    }

    /**
     * FML's private way to add one more plugin, reached by reflection: a plugin loads another one of its jar with it, one that runs later or only beside
     * certain mods. Steps and messages are FML's; the hosting loader takes the plugin from {@code loadPlugins}, as FML did.
     */
    @SuppressWarnings("unused")
    private static FMLPluginWrapper loadCoreMod(LaunchClassLoader classLoader, String coreModClass, File location) {
        String coreModName = coreModClass.substring(coreModClass.lastIndexOf('.') + 1);
        try {
            FMLRelaunchLog.fine("Instantiating coremod class %s", coreModName);
            classLoader.addTransformerExclusion(coreModClass);
            Class<?> plugin = Class.forName(coreModClass, true, classLoader);
            IFMLLoadingPlugin.Name name = plugin.getAnnotation(IFMLLoadingPlugin.Name.class);
            if (name != null && !name.value().isEmpty()) coreModName = name.value();
            IFMLLoadingPlugin.MCVersion wanted = plugin.getAnnotation(IFMLLoadingPlugin.MCVersion.class);
            if (wanted == null || wanted.value().isEmpty()) {
                FMLRelaunchLog.log(Level.WARN, "The coremod %s does not have a MCVersion annotation, it may cause issues with this version of Minecraft", coreModClass);
            } else if (!FMLInjectionData.mcVersion.equals(wanted.value())) {
                FMLRelaunchLog.log(Level.ERROR, "The coremod %s is requesting minecraft version %s and minecraft is %s. It will be ignored.", coreModClass, wanted.value(), FMLInjectionData.mcVersion);
                return null;
            }
            IFMLLoadingPlugin.TransformerExclusions exclusions = plugin.getAnnotation(IFMLLoadingPlugin.TransformerExclusions.class);
            if (exclusions != null) for (String excluded : exclusions.value()) if (!excluded.isEmpty()) classLoader.addTransformerExclusion(excluded);
            IFMLLoadingPlugin.DependsOn after = plugin.getAnnotation(IFMLLoadingPlugin.DependsOn.class);
            IFMLLoadingPlugin.SortingIndex index = plugin.getAnnotation(IFMLLoadingPlugin.SortingIndex.class);
            IFMLLoadingPlugin instance = (IFMLLoadingPlugin) plugin.getDeclaredConstructor().newInstance();
            String transformer = instance.getAccessTransformerClass();
            if (transformer != null) accessTransformers.add(transformer);
            FMLPluginWrapper wrapper = new FMLPluginWrapper(coreModName, instance, location, index == null ? 0 : index.value(), after == null ? new String[0] : after.value());
            loadPlugins.add(wrapper);
            FMLRelaunchLog.fine("Enqueued coremod %s", coreModName);
            return wrapper;
        } catch (ClassNotFoundException e) {
            FMLRelaunchLog.log(Level.ERROR, e, "Coremod %s: Unable to class load the plugin %s", coreModName, coreModClass);
        } catch (ClassCastException e) {
            FMLRelaunchLog.log(Level.ERROR, e, "Coremod %s: The plugin %s is not an implementor of IFMLLoadingPlugin", coreModName, coreModClass);
        } catch (ReflectiveOperationException e) {
            FMLRelaunchLog.log(Level.ERROR, e, "Coremod %s: The plugin class %s was not instantiable", coreModName, coreModClass);
        }
        return null;
    }

    public static class FMLPluginWrapper implements ITweaker {
        public final String name;
        public final IFMLLoadingPlugin coreModInstance;
        public final List<String> predepends;
        public final File location;
        public final int sortIndex;

        public FMLPluginWrapper(String name, IFMLLoadingPlugin coreModInstance, File location, int sortIndex, String... predepends) {
            super();
            this.name = name;
            this.coreModInstance = coreModInstance;
            this.location = location;
            this.sortIndex = sortIndex;
            this.predepends = java.util.Arrays.asList(predepends);
        }

        @Override
        public String toString() {
            return String.format("%s {%d} [%s]", this.name, this.sortIndex, this.coreModInstance.getClass().getName());
        }

        @Override
        public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) {
        }

        @Override
        public void injectIntoClassLoader(LaunchClassLoader classLoader) {
            Map<String, Object> data = new HashMap<>();
            data.put("mcLocation", net.minecraft.launchwrapper.Launch.minecraftHome);
            data.put("coremodList", new ArrayList<Object>(loadPlugins));
            data.put("runtimeDeobfuscationEnabled", Boolean.TRUE);
            data.put("coremodLocation", location);
            data.put("classLoader", classLoader);
            String[] transformers = coreModInstance.getASMTransformerClass();
            List<String> registered = new ArrayList<>();
            if (transformers != null) for (String t : transformers) {
                if (t != null && !t.isEmpty()) {
                    classLoader.registerTransformer(t);
                    registered.add(t);
                }
            }
            mcc$recordTransformers(coreModInstance, location, registered);
            String setup = coreModInstance.getSetupClass();
            if (setup != null && !setup.isEmpty()) {
                try {
                    IFMLCallHook call = (IFMLCallHook) Class.forName(setup, true, classLoader).getDeclaredConstructor().newInstance();
                    call.injectData(new HashMap<>(data));
                    call.call();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            coreModInstance.injectData(data);
        }

        @Override
        public String getLaunchTarget() {
            return "";
        }

        @Override
        public String[] getLaunchArguments() {
            return new String[0];
        }
    }
}
