package legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.launchwrapper.ITweaker;
import legacyconnector.v1_12_2.net.minecraft.launchwrapper.LaunchClassLoader;

/**
 * FML's coremod bookkeeping, as mods read it: the jars of coremods. The layer loads coremod jars' mods itself, so every coremod jar is
 * "reparseable" (searched for mods as well) and none is ignored.
 */
public class CoreModManager {
    /** Mods run their production (obfuscated-environment) code paths here, as in a normal 1.12 game. */
    private static boolean deobfuscatedEnvironment = false;

    private CoreModManager() {
    }

    /** The class transformers of the coremods: {@code name (jar)} to the transformer class names. Filled as the plugins are set up. */
    private static final java.util.Map<String, List<String>> transformers = new java.util.concurrent.ConcurrentHashMap<>();

    public static java.util.Map<String, List<String>> getTransformers() {
        return transformers;
    }

    // FML handed out its own two lists: what a mod adds or takes out stays
    private static final List<String> ignoredModFiles = new ArrayList<>();
    private static final List<String> candidateModFiles = new ArrayList<>();
    /** The coremod jars already put into {@link #candidateModFiles}: one a mod took out stays out. */
    private static final java.util.Set<String> listed = new java.util.HashSet<>();

    /** The jars FML skipped while searching for mods (coremod-only jars): none here but what mods add. */
    public static List<String> getIgnoredMods() {
        return ignoredModFiles;
    }

    /** The coremod jars that were searched for mods too (file names). */
    public static synchronized List<String> getReparseableCoremods() {
        for (var c : legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.mcc$coreContainers()) {
            var source = c.getSource();
            if (source != null && listed.add(source.getName()) && !candidateModFiles.contains(source.getName())) candidateModFiles.add(source.getName());
        }
        return candidateModFiles;
    }

    /** FML's order of the tweakers (class name to index): a plugin that queues a tweaker of its own puts its place in here by reflection. */
    private static java.util.Map<String, Integer> tweakSorting = new java.util.HashMap<>();

    /** FML's list of plugins to load (private there); the layer loads coremod plugins in the loader, so it only holds what a plugin adds reflectively. */
    private static final List<FMLPluginWrapper> loadPlugins = new ArrayList<>();

    /**
     * FML's private way to add one more plugin, which a plugin calls by reflection for another one of its jar. In the loader, where the plugins run, it loads it;
     * here, where such a class is read again in the game, the plugin has run already: null, FML's answer for one it does not add.
     */
    @SuppressWarnings("unused")
    private static FMLPluginWrapper loadCoreMod(LaunchClassLoader classLoader, String coreModClass, File location) {
        return null;
    }

    /** FML's wrapper around a loading plugin: its shape (fields, constructor, tweaker methods) for plugins that inject further plugins reflectively. */
    public static class FMLPluginWrapper implements ITweaker {
        public final String name;
        public final legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.IFMLLoadingPlugin coreModInstance;
        public final List<String> predepends;
        public final File location;
        public final int sortIndex;

        public FMLPluginWrapper(String name, legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.IFMLLoadingPlugin coreModInstance, File location, int sortIndex, String... predepends) {
            this.name = name;
            this.coreModInstance = coreModInstance;
            this.location = location;
            this.sortIndex = sortIndex;
            this.predepends = java.util.Arrays.asList(predepends);
        }

        @Override
        public String toString() {
            return String.format("%s {%s}", name, predepends);
        }

        @Override
        public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) {
        }

        @Override
        public void injectIntoClassLoader(LaunchClassLoader classLoader) {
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
