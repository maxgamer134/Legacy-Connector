package org.kylebeep.legacyconnector.loader.transform;

/**
 * {@code org.spongepowered.asm.mixin.Mixins} for a coremod plugin that asks for it by reflection while the translation runs the plugins: the configs of a jar
 * are found and registered by its translation, so a request is noted where they are collected and otherwise does nothing.
 */
public final class StagedMixins {
    private StagedMixins() {}

    public static void addConfiguration(String configuration) {
        if (StagedMixinRegistrations.collecting()) StagedMixinRegistrations.addConfiguration(configuration);
    }

    public static void addConfigurations(String... configurations) {
        for (String configuration : configurations) addConfiguration(configuration);
    }
}
