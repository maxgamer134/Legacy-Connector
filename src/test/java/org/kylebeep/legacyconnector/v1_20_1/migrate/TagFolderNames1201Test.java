package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The folder of a registry's tags has one name for a mod of 1.18.2 to 1.20.1, whether it asks the tag manager or the tag loader. */
class TagFolderNames1201Test {
    private static final Map<ResourceKey<? extends Registry<?>>, String[]> TWO_NAMES = Map.of(
            Registries.ITEM, new String[] {"tags/items", "tags/item"}, Registries.BLOCK, new String[] {"tags/blocks", "tags/block"},
            Registries.FLUID, new String[] {"tags/fluids", "tags/fluid"}, Registries.ENTITY_TYPE, new String[] {"tags/entity_types", "tags/entity_type"});

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** A manager with an empty tag file at each of these places. */
    private static ResourceManager files(String... places) {
        PackResources pack = (PackResources) java.lang.reflect.Proxy.newProxyInstance(TagFolderNames1201Test.class.getClassLoader(), new Class<?>[] {PackResources.class},
                (p, m, a) -> m.getName().equals("packId") ? "test" : null);
        Map<ResourceLocation, Resource> all = new HashMap<>();
        for (String place : places) all.put(ResourceLocation.parse(place), new Resource(pack, () -> new ByteArrayInputStream("{\"values\":[]}".getBytes())));
        return (ResourceManager) java.lang.reflect.Proxy.newProxyInstance(TagFolderNames1201Test.class.getClassLoader(), new Class<?>[] {ResourceManager.class}, (p, m, a) -> {
            switch (m.getName()) {
                case "getResource": return Optional.ofNullable(all.get(a[0]));
                case "listResources", "listResourceStacks": {
                    @SuppressWarnings("unchecked") Predicate<ResourceLocation> wanted = (Predicate<ResourceLocation>) a[1];
                    Map<ResourceLocation, Object> out = new HashMap<>();
                    all.forEach((id, r) -> {
                        if (id.getPath().startsWith(a[0] + "/") && wanted.test(id)) out.put(id, m.getName().equals("listResources") ? r : List.of(r));
                    });
                    return out;
                }
                default: throw new UnsupportedOperationException(m.getName());
            }
        });
    }

    @Test
    void filesOpenedUnderTheAnswerAreTodaysAndTheModsOwn() {
        TWO_NAMES.forEach((key, names) -> {
            String dir = Round11Compat.tagDir(key);
            assertEquals(names[0], dir);
            ResourceManager m = files("mod:" + names[1] + "/today.json", "mod:" + names[0] + "/own.json");
            assertEquals(true, PackPaths1201.getResource(m, ResourceLocation.parse("mod:" + dir + "/today.json")).isPresent(), names[1]);
            assertEquals(true, PackPaths1201.getResource(m, ResourceLocation.parse("mod:" + dir + "/own.json")).isPresent(), names[0]);
            Set<ResourceLocation> both = Set.of(ResourceLocation.parse("mod:" + dir + "/today.json"), ResourceLocation.parse("mod:" + dir + "/own.json"));
            assertEquals(both, PackPaths1201.listResources(m, dir, id -> true).keySet());
            assertEquals(both, PackPaths1201.listMatchingResources(FileToIdConverter.json(dir), m).keySet());
            assertEquals(both, PackPaths1201.listMatchingResourceStacks(FileToIdConverter.json(dir), m).keySet());
        });
    }

    @Test
    void aLoaderMadeForTheAnswerFindsTodaysFiles() {
        TWO_NAMES.forEach((key, names) -> {
            TagLoader<Object> loader = new TagLoader<>(id -> Optional.empty(), PackPaths1201.modernFolder(Round11Compat.tagDir(key)));
            assertEquals(Set.of(ResourceLocation.parse("mod:today")), loader.load(files("mod:" + names[1] + "/today.json")).keySet(), names[1]);
        });
    }

    @Test
    void theManagerAndTheLoaderNameTheSameFolder() {
        for (var key : List.of(Registries.ITEM, Registries.BLOCK, Registries.FLUID, Registries.ENTITY_TYPE, Registries.GAME_EVENT, Registries.BIOME, Registries.POTION)) {
            TagLoader<Object> loader = new TagLoader<>(id -> Optional.empty(), Registries.tagsDirPath(key));
            assertEquals(Round11Compat.tagLoaderDirectory(loader), Round11Compat.tagDir(key));
            assertEquals(PackPaths1201.legacyTagDirectory(Registries.tagsDirPath(key)), Round11Compat.tagDir(key));
        }
    }

    @Test
    void theNamesAreTheOldOnes() {
        assertEquals("tags/items", Round11Compat.tagDir(Registries.ITEM));
        assertEquals("tags/entity_types", Round11Compat.tagDir(Registries.ENTITY_TYPE));
        assertEquals("tags/worldgen/biome", Round11Compat.tagDir(Registries.BIOME));
    }

    @Test
    void aLoaderOfTheModsOwnReadsTheFolderOfToday() {
        assertEquals("tags/item", PackPaths1201.modernFolder(Round11Compat.tagDir(Registries.ITEM)));
        assertEquals("tags/worldgen/biome", PackPaths1201.modernFolder("tags/worldgen/biome"));
        assertEquals("tags/my_registry", PackPaths1201.modernFolder("tags/my_registry"));
    }
}
