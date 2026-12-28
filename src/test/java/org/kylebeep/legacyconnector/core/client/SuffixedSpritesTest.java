package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.Test;

/** An old mod's x_s.png beside x.png is a picture of its own; a resource pack's is a shader map. */
class SuffixedSpritesTest {
    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("example", path);
    }

    private static Resource from(String pack) {
        PackResources source = new PathPackResources(new PackLocationInfo(pack, Component.literal(pack), PackSource.DEFAULT, Optional.empty()), java.nio.file.Path.of("."));
        return new Resource(source, java.io.InputStream::nullInputStream);
    }

    private static ResourceManager manager(Map<Identifier, List<Resource>> files) {
        return new ResourceManager() {
            @Override public Set<String> getNamespaces() { return Set.of("example"); }
            @Override public List<Resource> getResourceStack(Identifier id) { return files.getOrDefault(id, List.of()); }
            @Override public Optional<Resource> getResource(Identifier id) { return getResourceStack(id).isEmpty() ? Optional.empty() : Optional.of(files.get(id).getLast()); }
            @Override public Map<Identifier, Resource> listResources(String folder, Predicate<Identifier> wanted) {
                Map<Identifier, Resource> found = new java.util.HashMap<>();
                files.forEach((id, all) -> { if (id.getPath().startsWith(folder + "/") && wanted.test(id)) found.put(id, all.getLast()); });
                return found;
            }
            @Override public Map<Identifier, List<Resource>> listResourceStacks(String folder, Predicate<Identifier> wanted) { return Map.of(); }
            @Override public Stream<PackResources> listPacks() { return Stream.empty(); }
        };
    }

    @Test
    void onlyAModsOwnPictureBesideThePlainOneIsAdded() {
        Resource mod = from("mod/example"), pack = from("file/shiny.zip");
        Set<Identifier> added = new HashSet<>();
        new SuffixedSprites("items").run(manager(Map.of(
                id("textures/items/axe.png"), List.of(mod), id("textures/items/axe_s.png"), List.of(mod),
                id("textures/items/bow.png"), List.of(mod), id("textures/items/bow_n.png"), List.of(mod, pack),
                id("textures/items/cup.png"), List.of(mod), id("textures/items/cup_s.png"), List.of(pack),
                id("textures/items/alone_n.png"), List.of(mod))), new SpriteSource.Output() {
                    @Override public void add(Identifier id, Resource resource) {
                        assertEquals("mod/example", resource.sourcePackId());
                        added.add(id);
                    }
                    @Override public void add(Identifier id, SpriteSource.SpriteSupplier supplier) { throw new AssertionError(); }
                    @Override public void removeAll(Predicate<Identifier> which) { throw new AssertionError(); }
                });
        assertEquals(Set.of(id("items/axe_s"), id("items/bow_n")), added);
    }

    @Test
    void otherNamesAreNoMaps() {
        assertEquals(id("textures/blocks/pipe.png"), SuffixedSprites.plain(id("textures/blocks/pipe_n.png")));
        assertNull(SuffixedSprites.plain(id("textures/blocks/pipes.png")));
        assertNull(SuffixedSprites.plain(id("textures/blocks/pipe_s.png.mcmeta")));
    }
}
