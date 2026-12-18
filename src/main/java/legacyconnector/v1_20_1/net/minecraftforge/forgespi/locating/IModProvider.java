package legacyconnector.v1_20_1.net.minecraftforge.forgespi.locating;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.neoforged.neoforgespi.locating.IModFile;

/**
 * Forge 1.19 / 1.20's mod provider, the parent of {@link IModLocator} that {@code ModFile.getProvider()} answered; FML 4 has neither. The layer's answers
 * come from the mod file itself (the jar as the layer opened it); it provides no mods.
 */
public interface IModProvider {
    default String name() {
        return "legacyconnector";
    }

    /** Every file of the mod file, as Forge's jar locator walked it. */
    default void scanFile(IModFile modFile, Consumer<Path> pathConsumer) {
        if (modFile instanceof net.neoforged.fml.loading.moddiscovery.ModFile file) {
            file.scanFile(pathConsumer);
            return;
        }
        try (Stream<Path> files = Files.walk(modFile.findResource("/"))) {
            files.filter(Files::isRegularFile).forEach(pathConsumer);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    default void initArguments(Map<String, ?> arguments) {}

    default boolean isValid(IModFile modFile) {
        return true;
    }
}
