package legacyconnector.v1_20_1.net.minecraftforge.forgespi.locating;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.jar.Manifest;
import net.neoforged.neoforgespi.locating.IModFile;

/**
 * Forge's mod locator ({@code IModLocator}, Forge 36 to 47), which FML 4 replaced by a discovery pipeline. Mods asked their own file for it
 * ({@code ModFile.getLocator()}) to read resources of their jar: a resource pack over the mod file ({@code findPath}) or a walk of its classes
 * ({@code scanFile}). The layer hands out {@link #FILES}, which answers from the mod file itself, the jar as the layer opened it; it locates no mods.
 */
public interface IModLocator extends IModProvider {
    /** The locator {@code getLocator()} and {@code getProvider()} hand out. */
    IModLocator FILES = new IModLocator() {};

    default List<IModFile> scanMods() {
        return List.of();
    }

    /** Forge 36: the path of {@code path} inside the mod file (it need not exist). */
    default Path findPath(IModFile modFile, String... path) {
        return modFile.findResource(path);
    }

    /** Forge 36: the manifest of a candidate jar; the layer locates no candidates. */
    default Optional<Manifest> findManifest(Path file) {
        return Optional.empty();
    }
}
