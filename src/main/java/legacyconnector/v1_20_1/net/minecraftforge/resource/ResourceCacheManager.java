package legacyconnector.v1_20_1.net.minecraftforge.resource;

import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;

/**
 * Forge 1.19.2-1.20.1's {@code ResourceCacheManager}: an index of a pack's files per pack type and namespace, which Forge's path packs asked when
 * {@link #shouldUseCache()} said so. NeoForge 1.21.1 dropped it and its packs read the disk on every request, so this one never caches:
 * {@link #shouldUseCache()} is false, and code that follows Forge's pattern ({@code if (shouldUseCache() && cacheManager.hasCached(...))}) reads the
 * disk as the 1.21.1 packs do. Mods' mixins into {@code PathPackResources} shadow its {@code cacheManager} field of this type.
 */
public class ResourceCacheManager {
    private final boolean supportsReloading;
    private final String indexOnThreadConfigurationKey;
    private final BiFunction<PackType, String, Path> pathBuilder;

    public ResourceCacheManager(boolean supportsReloading, String indexOnThreadConfigurationKey, BiFunction<PackType, String, Path> pathBuilder) {
        this.supportsReloading = supportsReloading;
        this.indexOnThreadConfigurationKey = indexOnThreadConfigurationKey;
        this.pathBuilder = pathBuilder;
    }

    /** Forge asked its config; there is no cache in 1.21.1. */
    public static boolean shouldUseCache() {
        return false;
    }

    public boolean hasCached(PackType packType, String namespace) {
        return false;
    }

    /** Nothing is cached: an empty answer (Forge's own callers only ask after {@link #hasCached}). */
    public Collection<Identifier> getResources(PackType type, String resourceNamespace, Path inputPath, Predicate<Identifier> filter) {
        return List.of();
    }

    public void index(String nameSpace) {
    }

    public boolean supportsReloading() {
        return supportsReloading;
    }

    public String indexOnThreadConfigurationKey() {
        return indexOnThreadConfigurationKey;
    }

    public BiFunction<PackType, String, Path> pathBuilder() {
        return pathBuilder;
    }
}
