package org.kylebeep.legacyconnector.compat.fabric;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kylebeep.legacyconnector.core.NativeMods;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * PACK COMPAT (JEI, EMI, REI): the recipe pages of translated Fabric mods. On Fabric a mod names its plugin class as an entry point in fabric.mod.json; the
 * NeoForge builds of the three viewers look for annotated classes only, so the pages were missing. The entry points are added to what the viewer found.
 *
 * <p>Taken from Fabric Loader's own list, not marked in the jar: an entry point may be a field or a Kotlin object, which the viewers' annotations cannot
 * name. Connector Extras does the same for every Fabric mod; with its bridge for a viewer installed nothing is added here. All by reflection, as neither the
 * viewers' own classes nor Fabric Loader are there in every game.
 */
public final class RecipeViewerPlugins {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    private static final String REI = "me.shedaniel.rei.api.common.plugins.";

    private RecipeViewerPlugins() {}

    /** A plugin and the mod it is of. */
    record Found(Object plugin, String mod) {}

    /** JEI: {@code plugins} with those of translated Fabric mods. */
    public static List<Object> jei(List<Object> plugins) {
        List<Object> all = new ArrayList<>(plugins);
        for (Found f : found("JEI", "connectorextras_jei_bridge", List.of("jei_mod_plugin"), classes(plugins))) all.add(f.plugin);
        return all;
    }

    /** EMI: a list of its {@code EmiPluginContainer} (plugin, mod id). */
    public static List<Object> emi(List<Object> containers) {
        List<Object> all = new ArrayList<>(containers);
        try {
            List<Object> plugins = new ArrayList<>();
            for (Object c : containers) plugins.add(Declared.publicMethod(c.getClass(), "plugin").invoke(c));
            for (Found f : found("EMI", "connectorextras_emi_bridge", List.of("emi"), classes(plugins))) {
                all.add(viewerClass("dev.emi.emi.registry.EmiPluginContainer").getConstructor(viewerClass("dev.emi.emi.api.EmiPlugin"), String.class).newInstance(f.plugin, f.mod));
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            LOG.warn("Legacy Connector: this build of EMI takes no pages of Fabric mods", e);
        }
        return all;
    }

    /** REI, which has one list of plugins for each side and one for both: {@code Server}, {@code Client} or empty. */
    public static void rei(String side, boolean client) {
        try {
            Class<?> kind = viewerClass(side.equals("Client") ? "me.shedaniel.rei.api.client.plugins.REIClientPlugin" : REI + "REI" + side + "Plugin");
            Class<?> provider = viewerClass(REI + "REIPluginProvider"), view = viewerClass(REI + "PluginView");
            Method providerClass = provider.getMethod("getPluginProviderClass"), register = view.getMethod("registerPlugin", provider);
            Object into = view.getMethod("get" + side + "Instance").invoke(null);
            // as REI for Fabric reads them; "rei" is the name of REI 5 and older
            for (Found f : found("REI", "connectorextras_rei_bridge", List.of(client ? "rei_client" : "rei_server", "rei_common", "rei"), Set.of())) {
                if (provider.isInstance(f.plugin) && kind.isAssignableFrom((Class<?>) providerClass.invoke(f.plugin))) register.invoke(into, f.plugin);
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            LOG.warn("Legacy Connector: this build of REI takes no pages of Fabric mods", e);
        }
    }

    private static Class<?> viewerClass(String name) throws ClassNotFoundException {
        return Class.forName(name, true, RecipeViewerPlugins.class.getClassLoader());
    }

    private static Set<String> classes(List<Object> plugins) {
        Set<String> names = new HashSet<>();
        for (Object p : plugins) names.add(p.getClass().getName());
        return names;
    }

    /** The plugins translated Fabric mods name under {@code keys}, one of each class; none when {@code bridge} is installed. */
    private static List<Found> found(String viewer, String bridge, List<String> keys, Set<String> have) {
        Set<String> mods = Forge1201Runtime.fabricModIds();
        if (mods.isEmpty() || NativeMods.isLoaded(bridge)) return List.of();
        try {
            Class<?> loader = viewerClass("net.fabricmc.loader.api.FabricLoader");
            Class<?> container = viewerClass("net.fabricmc.loader.api.entrypoint.EntrypointContainer");
            Method containers = loader.getMethod("getEntrypointContainers", String.class, Class.class);
            Object instance = loader.getMethod("getInstance").invoke(null);
            List<Found> all = new ArrayList<>();
            for (String key : keys) {
                for (Object c : (List<?>) containers.invoke(instance, key, Object.class)) {
                    String mod = id(container.getMethod("getProvider").invoke(c));
                    if (!mods.contains(mod)) continue;
                    try {
                        all.add(new Found(container.getMethod("getEntrypoint").invoke(c), mod));
                    } catch (ReflectiveOperationException | LinkageError e) {
                        LOG.error("Legacy Connector: the {} plugin of {} could not be made", viewer, mod, e.getCause() == null ? e : e.getCause());
                    }
                }
            }
            List<Found> added = once(all, have);
            if (!added.isEmpty()) LOG.info("Legacy Connector: {} plugins of Fabric mods for {}: {}", added.size(), viewer, added.stream().map(Found::mod).distinct().toList());
            return added;
        } catch (ReflectiveOperationException | LinkageError e) {
            LOG.warn("Legacy Connector: the {} plugins of Fabric mods could not be read", viewer, e);
            return List.of();
        }
    }

    private static String id(Object mod) throws ReflectiveOperationException {
        Object meta = viewerClass("net.fabricmc.loader.api.ModContainer").getMethod("getMetadata").invoke(mod);
        return (String) viewerClass("net.fabricmc.loader.api.metadata.ModMetadata").getMethod("getId").invoke(meta);
    }

    /** One plugin of each class, without the classes the viewer has already (a class may be named under two keys, or carry the annotation too). */
    static List<Found> once(List<Found> all, Set<String> have) {
        Map<String, Found> byClass = new LinkedHashMap<>();
        for (Found f : all) if (!have.contains(f.plugin.getClass().getName())) byClass.putIfAbsent(f.plugin.getClass().getName(), f);
        return List.copyOf(byClass.values());
    }
}
