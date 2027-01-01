package legacyconnector.v1_20_1;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.ConfigFormat;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfigBuilder;
import com.electronwill.nightconfig.core.file.FileConfig;
import com.electronwill.nightconfig.core.file.FileConfigBuilder;
import java.io.File;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Settings files a mod opens itself with NightConfig ({@code forge-call-rewrites.tsv}). Up to 3.6.4, the library of Forge 1.20.1, {@code save()} of a file
 * that is written in the background started the write at once; 3.8.3 waits a second for further saves. With {@code autoreload()} the new, still empty file
 * was read again in that second, and the save then wrote the emptied settings: Silent Gear's file ended with 0 bytes and its values were null. The write
 * starts at once here; {@code sync()}, or a time the mod sets itself, still counts.
 *
 * <p>Names no Minecraft class: mods open such files in their mixin plugins too.
 */
public final class FileConfigs1201 {
    private FileConfigs1201() {}

    public static FileConfigBuilder file(File at) {
        FileConfigBuilder builder = FileConfig.builder(at);
        builder.asyncWithDebouncing(Duration.ZERO);
        return builder;
    }

    public static FileConfig fileOf(File at) {
        return file(at).build();
    }

    public static FileConfigBuilder file(File at, ConfigFormat<?> format) {
        FileConfigBuilder builder = FileConfig.builder(at, format);
        builder.asyncWithDebouncing(Duration.ZERO);
        return builder;
    }

    public static FileConfig fileOf(File at, ConfigFormat<?> format) {
        return file(at, format).build();
    }

    public static FileConfigBuilder file(Path at) {
        FileConfigBuilder builder = FileConfig.builder(at);
        builder.asyncWithDebouncing(Duration.ZERO);
        return builder;
    }

    public static FileConfig fileOf(Path at) {
        return file(at).build();
    }

    public static FileConfigBuilder file(Path at, ConfigFormat<?> format) {
        FileConfigBuilder builder = FileConfig.builder(at, format);
        builder.asyncWithDebouncing(Duration.ZERO);
        return builder;
    }

    public static FileConfig fileOf(Path at, ConfigFormat<?> format) {
        return file(at, format).build();
    }

    public static FileConfigBuilder file(String at) {
        FileConfigBuilder builder = FileConfig.builder(at);
        builder.asyncWithDebouncing(Duration.ZERO);
        return builder;
    }

    public static FileConfig fileOf(String at) {
        return file(at).build();
    }

    public static FileConfigBuilder file(String at, ConfigFormat<?> format) {
        FileConfigBuilder builder = FileConfig.builder(at, format);
        builder.asyncWithDebouncing(Duration.ZERO);
        return builder;
    }

    public static FileConfig fileOf(String at, ConfigFormat<?> format) {
        return file(at, format).build();
    }

    public static CommentedFileConfigBuilder commented(File at) {
        CommentedFileConfigBuilder builder = CommentedFileConfig.builder(at);
        builder.asyncWithDebouncing(Duration.ZERO);
        return builder;
    }

    public static CommentedFileConfig commentedOf(File at) {
        return commented(at).build();
    }

    public static CommentedFileConfigBuilder commented(File at, ConfigFormat<? extends CommentedConfig> format) {
        CommentedFileConfigBuilder builder = CommentedFileConfig.builder(at, format);
        builder.asyncWithDebouncing(Duration.ZERO);
        return builder;
    }

    public static CommentedFileConfig commentedOf(File at, ConfigFormat<? extends CommentedConfig> format) {
        return commented(at, format).build();
    }

    public static CommentedFileConfigBuilder commented(Path at) {
        CommentedFileConfigBuilder builder = CommentedFileConfig.builder(at);
        builder.asyncWithDebouncing(Duration.ZERO);
        return builder;
    }

    public static CommentedFileConfig commentedOf(Path at) {
        return commented(at).build();
    }

    public static CommentedFileConfigBuilder commented(Path at, ConfigFormat<? extends CommentedConfig> format) {
        CommentedFileConfigBuilder builder = CommentedFileConfig.builder(at, format);
        builder.asyncWithDebouncing(Duration.ZERO);
        return builder;
    }

    public static CommentedFileConfig commentedOf(Path at, ConfigFormat<? extends CommentedConfig> format) {
        return commented(at, format).build();
    }

    public static CommentedFileConfigBuilder commented(String at) {
        CommentedFileConfigBuilder builder = CommentedFileConfig.builder(at);
        builder.asyncWithDebouncing(Duration.ZERO);
        return builder;
    }

    public static CommentedFileConfig commentedOf(String at) {
        return commented(at).build();
    }

    public static CommentedFileConfigBuilder commented(String at, ConfigFormat<? extends CommentedConfig> format) {
        CommentedFileConfigBuilder builder = CommentedFileConfig.builder(at, format);
        builder.asyncWithDebouncing(Duration.ZERO);
        return builder;
    }

    public static CommentedFileConfig commentedOf(String at, ConfigFormat<? extends CommentedConfig> format) {
        return commented(at, format).build();
    }
}
