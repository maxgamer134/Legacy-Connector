package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The resource manager 1.19.2's atlas steps get for one texture ({@code TextureAtlasLegacy1192Mixin}). In 1.19.2 every sprite of an atlas was the file
 * {@code textures/<name>.png}, and mixins there read the texture's metadata again through {@code getResourceLocation(name)}; in 1.21.1 an atlas source
 * may name a sprite that is no such file (a directory lister's prefix, a generated palette permutation, an unstitched region). This answers that file with
 * the resource the 1.21.1 source found for the sprite, and asks the atlas load's resource manager for everything else (nothing when there is none).
 */
public final class TextureResources1192 implements ResourceManager {
    @Nullable
    private final ResourceManager base;
    private final Identifier file;
    private final Resource found;

    public TextureResources1192(@Nullable ResourceManager base, Identifier file, Resource found) {
        this.base = base;
        this.file = file;
        this.found = found;
    }

    @Override
    public Optional<Resource> getResource(Identifier location) {
        if (file.equals(location)) return Optional.of(found);
        return base == null ? Optional.empty() : base.getResource(location);
    }

    @Override
    public Set<String> getNamespaces() {
        return base == null ? Set.of(file.getNamespace()) : base.getNamespaces();
    }

    @Override
    public List<Resource> getResourceStack(Identifier location) {
        if (file.equals(location)) return List.of(found);
        return base == null ? List.of() : base.getResourceStack(location);
    }

    @Override
    public Map<Identifier, Resource> listResources(String path, Predicate<Identifier> filter) {
        return base == null ? Map.of() : base.listResources(path, filter);
    }

    @Override
    public Map<Identifier, List<Resource>> listResourceStacks(String path, Predicate<Identifier> filter) {
        return base == null ? Map.of() : base.listResourceStacks(path, filter);
    }

    @Override
    public Stream<PackResources> listPacks() {
        return base == null ? Stream.empty() : base.listPacks();
    }
}
