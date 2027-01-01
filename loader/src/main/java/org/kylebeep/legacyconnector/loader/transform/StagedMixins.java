package org.kylebeep.legacyconnector.loader.transform;

/**
 * {@code org.spongepowered.asm.mixin.Mixins} for a coremod plugin that asks for it by reflection while the translation runs the plugins: the configs of a jar
 * are found and registered by its translation, so a request does nothing but be noted. A config named here is one the mod's own code has decided for, under
 * whatever condition ({@link LegacyCoreModTransformers#registeredConfigs}).
 */
public final class StagedMixins {
    private static volatile java.util.Set<String> noted = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private StagedMixins() {}

    /** A new set that takes the names from now on. */
    static java.util.Set<String> note() {
        return noted = java.util.concurrent.ConcurrentHashMap.newKeySet();
    }

    static void note(String configuration) {
        if (configuration != null) noted.add(configuration);
    }

    public static void addConfiguration(String configuration) {
        note(configuration);
        if (StagedMixinRegistrations.collecting()) StagedMixinRegistrations.addConfiguration(configuration);
    }

    public static void addConfigurations(String... configurations) {
        for (String configuration : configurations) addConfiguration(configuration);
    }
}
