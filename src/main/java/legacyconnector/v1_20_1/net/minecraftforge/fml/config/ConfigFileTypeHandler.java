package legacyconnector.v1_20_1.net.minecraftforge.fml.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.io.WritingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;

/**
 * Forge 1.20.1's {@code ConfigFileTypeHandler} (gone in NeoForge 1.21.1, FML reads and writes the files itself). Mods subclassed it to move the
 * {@code serverconfig} files into the global config folder (those subclasses link against this, see {@link LegacyModConfig}), and mods that load a config by
 * hand before FML does ({@code config.getHandler().reader(folder).apply(config)}, Forge's "preload" pattern) read the file through {@link #reader}.
 */
public class ConfigFileTypeHandler {
    /** Forge's one TOML handler ({@code ConfigFileTypeHandler.TOML.reader(folder).apply(config)}). */
    public static final ConfigFileTypeHandler TOML = new ConfigFileTypeHandler();

    public ConfigFileTypeHandler() {}

    /**
     * Forge's reader: the config's file in the folder as a synchronized, auto-saving file config; a missing file is created with the spec's defaults and a file
     * the spec does not accept is corrected and saved, as Forge did. The function takes the mod's config object ({@link LegacyModConfig}) or an FML config.
     */
    public Function<Object, CommentedFileConfig> reader(Path configBasePath) {
        return config -> {
            IConfigSpec spec;
            String fileName;
            if (config instanceof LegacyModConfig l) {
                spec = l.getSpec();
                fileName = l.getFileName();
            } else if (config instanceof ModConfig m) {
                spec = m.getSpec();
                fileName = m.getFileName();
            } else {
                throw new IllegalArgumentException("not a config: " + config);
            }
            return read(spec, configBasePath.resolve(fileName));
        };
    }

    /** Reads one config file the way Forge 1.20.1's reader did (the test seam of {@link #reader}). */
    public static CommentedFileConfig read(IConfigSpec spec, Path file) {
        CommentedFileConfig data = CommentedFileConfig.builder(file).sync().preserveInsertionOrder().autosave()
                .onFileNotFound((path, format) -> {
                    if (path.getParent() != null) Files.createDirectories(path.getParent());
                    CommentedConfig defaults = CommentedConfig.inMemory();
                    spec.correct(defaults);
                    format.createWriter().write(defaults, path, WritingMode.REPLACE);
                    return true;
                })
                .writingMode(WritingMode.REPLACE).build();
        data.load();
        if (!spec.isCorrect(data)) {
            spec.correct(data);
            data.save();
        }
        return data;
    }

    public void unload(Path configBasePath, ModConfig config) {}

    /**
     * Forge's {@code backUpConfig(config)}: a copy of the config file beside it ({@code <name>.bak}) before a mod replaces a broken file. Forge kept
     * five numbered zips; one copy keeps the last good state.
     */
    public static void backUpConfig(CommentedFileConfig config) {
        Path file = config.getNioPath();
        if (file == null || !Files.exists(file)) return;
        try {
            Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Could not back up config file {}", file, e);
        }
    }
}
