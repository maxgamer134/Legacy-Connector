package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import org.junit.jupiter.api.Test;

/** 1.21.1's pack methods answered from a 1.18.2 / 1.19.2 pack class's own old ones (the bridges' helpers). */
class PackResources1192Test {
    private static final ResourceLocation A = ResourceLocation.fromNamespaceAndPath("m", "tags/blocks/a.json");

    /** A 1.18.2 pack: getResource opens, hasResource asks, getResources has a depth and a file name filter. */
    private static final class Pack1182 implements PackResources1192.Open, PackResources1192.Has, PackResources1192.Root, PackResources1192.Listing1182 {
        final Map<ResourceLocation, String> files = Map.of(A, "a");

        public InputStream getResource(PackType type, ResourceLocation id) throws FileNotFoundException {
            String s = files.get(id);
            if (s == null) throw new FileNotFoundException(id.toString());
            return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
        }

        public boolean hasResource(PackType type, ResourceLocation id) {
            return files.containsKey(id);
        }

        public InputStream getRootResource(String name) throws FileNotFoundException {
            throw new FileNotFoundException(name);
        }

        public Collection<ResourceLocation> getResources(PackType type, String namespace, String path, int maxDepth, Predicate<String> filter) {
            return files.keySet().stream().filter(id -> id.getNamespace().equals(namespace) && id.getPath().startsWith(path) && filter.test(id.getPath())).toList();
        }
    }

    /**
     * A pack that matches by prefix and keeps a recipe under 1.18.2's {@code recipes/} (Selene's generated packs): 1.21.1 asks for {@code recipe}, the pack
     * is asked for {@code recipes}, and the recipe comes back as {@code recipe/a.json}, not as the id {@code /a} of a cut-off {@code recipes/a.json}.
     */
    @Test
    void aRecipeOfA1182PackIsListedUnderThe1211Folder() {
        ResourceLocation recipe = ResourceLocation.fromNamespaceAndPath("m", "recipes/a.json");
        List<String> asked = new ArrayList<>();
        PackResources1192.Listing1182 listing = (type, namespace, path, depth, filter) -> {
            asked.add(path);
            return recipe.getPath().startsWith(path) ? List.of(recipe) : List.of();
        };
        final class P implements PackResources1192.Listing1182, PackResources1192.Open {
            public Collection<ResourceLocation> getResources(PackType type, String namespace, String path, int maxDepth, Predicate<String> filter) {
                return listing.getResources(type, namespace, path, maxDepth, filter);
            }

            public InputStream getResource(PackType type, ResourceLocation id) {
                return new ByteArrayInputStream("{}".getBytes(StandardCharsets.UTF_8));
            }
        }
        List<ResourceLocation> seen = new ArrayList<>();
        PackResources1192.list1182(new P(), PackType.SERVER_DATA, "m", "recipe", (id, s) -> seen.add(id));
        assertEquals(List.of("recipes", "recipe"), asked); // today's folder too: a pack over the mod's translated jar
        assertEquals(List.of(ResourceLocation.fromNamespaceAndPath("m", "recipe/a.json")), seen);
        // a neighbouring folder a prefix match finds is not handed over as part of the one asked for
        seen.clear();
        PackResources1192.list1182(new P(), PackType.SERVER_DATA, "m", "recipes_extra", (id, s) -> seen.add(id));
        assertEquals(List.of(), seen);
    }

    /** A 1.19.2 pack on the game's base class: its files by path, made by its code under the old names, or found in its translated jar. */
    @Test
    void aPackOnTheGamesBaseClassIsAskedByBothNames() throws Exception {
        String recipe = "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"item\":\"minecraft:stick\"}],\"result\":{\"item\":\"minecraft:diamond\"}}";
        Map<String, String> files = Map.of("data/m/recipes/a.json", recipe, "data/m/tags/item/b.json", "{}");
        var pack = new LegacyAbstractPackResources1192(new java.io.File("made")) {
            protected InputStream getResource(String path) {
                return new ByteArrayInputStream(files.get(path).getBytes(StandardCharsets.UTF_8));
            }

            protected boolean hasResource(String path) {
                return files.containsKey(path);
            }

            public Collection<ResourceLocation> getResources(PackType type, String namespace, String path, Predicate<ResourceLocation> filter) {
                String start = "data/" + namespace + "/";
                return files.keySet().stream().filter(f -> f.startsWith(start + path)).map(f -> ResourceLocation.fromNamespaceAndPath("m", f.substring(start.length()))).toList();
            }

            public java.util.Set<String> getNamespaces(PackType type) {
                return java.util.Set.of("m");
            }

            public void close() {}
        };
        assertTrue(read(pack.getResource(PackType.SERVER_DATA, ResourceLocation.parse("m:recipe/a.json")).get()).contains("\"id\""));
        assertEquals("{}", read(pack.getResource(PackType.SERVER_DATA, ResourceLocation.parse("m:tags/item/b.json")).get()));
        List<String> seen = new ArrayList<>();
        pack.listResources(PackType.SERVER_DATA, "m", "recipe", (id, s) -> seen.add(id.toString()));
        PackResources1192.list(pack, PackType.SERVER_DATA, "m", "tags/item", (id, s) -> seen.add(id.toString()));
        assertEquals(List.of("m:recipe/a.json", "m:tags/item/b.json"), seen);
    }

    private static String read(InputStream in) throws Exception {
        try (in) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void a1182PackListsAndOpensThroughItsOldMethods() throws Exception {
        Pack1182 p = new Pack1182();
        List<ResourceLocation> seen = new ArrayList<>();
        List<String> read = new ArrayList<>();
        PackResources1192.list1182(p, PackType.SERVER_DATA, "m", "tags", (id, s) -> {
            seen.add(id);
            try {
                read.add(read(s.get()));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        // 1.21.1 asks for the singular folder names: the file comes back under them
        assertEquals(List.of(ResourceLocation.fromNamespaceAndPath("m", "tags/block/a.json")), seen);
        assertEquals(List.of("a"), read);
        assertNull(PackResources1192.supplier(p, PackType.SERVER_DATA, ResourceLocation.fromNamespaceAndPath("m", "none")));
        assertEquals("a", read(PackResources1192.supplier(p, PackType.SERVER_DATA, A).get()));
        assertNull(PackResources1192.root(p, new String[] {"pack.png"}));
    }

    /** A 1.15 to 1.18.2 pack on the game's base class opens files by path and has no {@code getResource(type, id)} of its own: it listed nothing. */
    @Test
    void a1182PackOnTheBaseClassHandsItsFilesOver() throws Exception {
        final class P extends LegacyAbstractPackResources1192 implements PackResources1192.Listing1182 {
            P() {
                super(new java.io.File("own-pack"));
            }

            protected InputStream getResource(String path) {
                return new ByteArrayInputStream(path.getBytes(StandardCharsets.UTF_8));
            }

            protected boolean hasResource(String path) {
                return path.equals("data/m/lang/a.json");
            }

            public Collection<ResourceLocation> getResources(PackType type, String namespace, String path, Predicate<ResourceLocation> filter) {
                return List.of();
            }

            public Collection<ResourceLocation> getResources(PackType type, String namespace, String path, int maxDepth, Predicate<String> filter) {
                return List.of(ResourceLocation.fromNamespaceAndPath("m", "lang/a.json"), ResourceLocation.fromNamespaceAndPath("m", "lang/gone.json"));
            }

            public java.util.Set<String> getNamespaces(PackType type) {
                return java.util.Set.of("m");
            }

            public void close() {}
        }
        List<ResourceLocation> seen = new ArrayList<>();
        PackResources1192.list1182(new P(), PackType.SERVER_DATA, "m", "lang", (id, s) -> seen.add(id));
        assertEquals(List.of(ResourceLocation.fromNamespaceAndPath("m", "lang/a.json")), seen);
    }
}
