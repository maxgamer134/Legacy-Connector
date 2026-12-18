package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableCommentedConfig;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;

/**
 * A mod's own config spec (a class implementing Forge's {@code IConfigSpec}, not a {@code ForgeConfigSpec}) on NeoForge 1.21.1's {@link IConfigSpec}.
 * Forge 1.20.1 handed the spec the loaded config itself ({@code acceptConfig(CommentedConfig)}), checked a {@code CommentedConfig} and answered the
 * number of corrections; NeoForge hands a loaded-config handle, checks an unmodifiable view and wants no count. The bridges of
 * {@code forward/1.20.1/mc-bridges.tsv} call the mod's 1.20.1 methods through these helpers; {@code validateSpec}, which 1.20.1 did not have, accepts
 * every config (mc-defaults.tsv), as Forge did.
 */
public final class ConfigSpecs1201 {
    private ConfigSpecs1201() {}

    /** {@code acceptConfig(ILoadedConfig)} to 1.20.1's {@code acceptConfig(CommentedConfig)}: the config behind the handle (null while it unloads). */
    public static CommentedConfig loadedConfig(IConfigSpec.ILoadedConfig loaded) {
        return loaded == null ? null : loaded.config();
    }

    /** {@code isCorrect(UnmodifiableCommentedConfig)} to 1.20.1's {@code isCorrect(CommentedConfig)}: the config itself when it is one, else a copy. */
    public static CommentedConfig commentedConfig(UnmodifiableCommentedConfig config) {
        if (config == null || config instanceof CommentedConfig c) return (CommentedConfig) config;
        return CommentedConfig.copy(config);
    }

    /** {@code validateSpec(ModConfig)}: Forge 1.20.1 never asked a spec to validate itself. */
    public static void validateSpec(Object spec, ModConfig modConfig) {
    }
}
