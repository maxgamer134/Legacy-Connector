package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server configs of legacy Forge mods while the first data packs load. Forge 1.18.2 and 1.20.1 fired the villager and wandering trader trade events at
 * server start, after the world's server configs had loaded; NeoForge 1.21.1 fires them while the data packs load (tag update), before that, so a mod
 * that reads one of its server config values in its trade handler (Thermal's "enable villager trades") throws and stops the data pack load.
 * {@code ConfigValueUnloadedMixin} answers such reads with the default, but it is skipped when another mod loads {@code ConfigValue} first (a legacy
 * mixin plugin that builds its config while Mixin selects configs).
 * <p>
 * When loading completes and legacy mods have server configs that are not loaded, NeoForge's own {@link ConfigTracker#loadDefaultServerConfigs()}
 * (what a client does before it has a world) gives every server config its defaults; the world's files replace them at server start as always. Values
 * whose spec needs a world restart keep the value they cached until the next world; those of legacy mods are cleared once the world's config is in, so
 * they read the world's value.
 */
public final class EarlyServerConfigs1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Configs");
    private static final List<ModConfigSpec> PRELOADED = new ArrayList<>();

    private EarlyServerConfigs1201() {
    }

    public static void install(IEventBus modBus, Set<String> legacyModIds) {
        modBus.addListener(EventPriority.LOWEST, (FMLLoadCompleteEvent e) -> preload(legacyModIds));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerAboutToStartEvent e) -> afterWorldConfigs());
    }

    static synchronized void preload(Set<String> legacyModIds) {
        Set<ModConfig> server = FacadeCompat.configSets(null).get(ModConfig.Type.SERVER);
        if (server == null || server.isEmpty()) return;
        List<ModConfigSpec> legacy = new ArrayList<>();
        for (ModConfig c : server) {
            // one that is loaded already (a client in a world, a mod that loaded its own): NeoForge's call would overwrite it
            if (c.getLoadedConfig() != null) return;
            if (c.getSpec() instanceof ModConfigSpec spec && legacyModIds.contains(c.getModId())) legacy.add(spec);
        }
        if (legacy.isEmpty()) return;
        try {
            ConfigTracker.INSTANCE.loadDefaultServerConfigs();
        } catch (RuntimeException ex) {
            LOG.warn("Could not give the server configs their defaults before the world loads; legacy mods that read one early may fail", ex);
            return;
        }
        DEFAULTS_LOADED = true;
        PRELOADED.clear();
        PRELOADED.addAll(legacy);
        LOG.info("Server configs hold their defaults until the world's files load ({} of legacy mods, read while the first data packs load)", legacy.size());
    }

    /** Set when {@link #preload} gave the server configs NeoForge's in-memory defaults; cleared when the first world's files replace them. */
    private static boolean DEFAULTS_LOADED;

    /**
     * Right before NeoForge opens the world's server config files ({@code ServerLifecycleHooks.handleServerAboutToStart}, through
     * {@code ServerConfigDefaultsDropMixin}): the in-memory defaults {@link #preload} gave are dropped, as NeoForge's own client never holds them, so
     * opening the files does not warn "Opening a config that was already loaded" once per server config. No event: the files' Loading event follows.
     */
    public static synchronized void beforeWorldConfigs() {
        if (!DEFAULTS_LOADED) return;
        DEFAULTS_LOADED = false;
        Set<ModConfig> server = FacadeCompat.configSets(null).get(ModConfig.Type.SERVER);
        if (server == null) return;
        java.lang.reflect.Field field;
        try {
            field = ModConfig.class.getDeclaredField("loadedConfig");
            field.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return;
        }
        for (ModConfig c : server) {
            if (c.getLoadedConfig() == null || !inMemory(c)) continue;
            try {
                field.set(c, null);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // the open below warns, as before
            }
        }
    }

    private static boolean inMemory(ModConfig c) {
        try {
            c.getFullPath();
            return false;
        } catch (IllegalStateException e) {
            return true;
        }
    }

    static synchronized void afterWorldConfigs() {
        for (ModConfigSpec spec : PRELOADED) {
            try {
                spec.resetCaches(ModConfigSpec.RestartType.WORLD);
            } catch (RuntimeException ignored) {
                // a spec without values yet: nothing cached
            }
        }
        PRELOADED.clear();
    }
}
