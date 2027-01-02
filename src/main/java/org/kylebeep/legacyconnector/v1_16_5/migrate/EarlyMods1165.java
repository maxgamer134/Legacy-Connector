package org.kylebeep.legacyconnector.v1_16_5.migrate;

/**
 * The 1.16.5 rows on FML's mod list and mod files. Mods ask for other mods from their mixin config plugins, while Mixin prepares its configs, so this
 * class names no game class ({@code JavaRowHelpersNoGameClassesTest}); {@link Misc1165}, which held these, names many.
 */
public final class EarlyMods1165 {
    private EarlyMods1165() {}

    /**
     * {@code ModList.isLoaded(id)} for a 1.16.5 mod: an installed library whose 1.20.1 API lacks what the 1.16.5 one had reads as absent, so the mod takes its
     * own path without it ({@link org.kylebeep.legacyconnector.compat.optionalapi.OptionalApiProbe}).
     */
    public static boolean modListIsLoaded(net.neoforged.fml.ModList list, String modId) {
        return org.kylebeep.legacyconnector.compat.optionalapi.OptionalApiProbe.compatible(list, modId)
                && legacyconnector.v1_20_1.Early1201.modListIsLoaded(list, modId);
    }

    /** {@code ModList.getModFileById(id)}: Forge 36 typed the answer as the implementation class, which NeoForge's is. */
    public static net.neoforged.fml.loading.moddiscovery.ModFileInfo modFileById(net.neoforged.fml.ModList list, String modId) {
        return (net.neoforged.fml.loading.moddiscovery.ModFileInfo) legacyconnector.v1_20_1.Early1201.modListFileById(list, modId);
    }

    /** Forge 36's {@code ModFile.findResource(path)}: one slash-separated path; Forge 37 takes the path's segments ({@code findResource(String...)}). */
    public static java.nio.file.Path modFileFindResource(net.neoforged.fml.loading.moddiscovery.ModFile file, String path) {
        return file.findResource(path.split("/"));
    }

    /** The one loader a mod file named: the first of the language loaders it requires now. */
    public static String modLoader(net.neoforged.fml.loading.moddiscovery.ModFileInfo file) {
        var loaders = file.requiredLanguageLoaders();
        return loaders.isEmpty() ? "" : loaders.getFirst().languageName();
    }

    /** Forge's {@code ForgeConfigSpec.configFormat()}: its configs are TOML files. */
    public static com.electronwill.nightconfig.core.ConfigFormat<?> configFormat(net.neoforged.neoforge.common.ModConfigSpec spec) {
        return com.electronwill.nightconfig.toml.TomlFormat.instance();
    }
}
