package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/** A mod's pack that extends the game's {@code AbstractPackResources}, translated and then asked as 1.21.1 asks it. */
class RunTimePacks1201Test {
    /** Filled by its map: what a mod's code put in under 1.20.1's names, or what stands in its translated jar. */
    public static class MapPack extends AbstractPackResources {
        private final Map<String, String> files;

        public MapPack(Map<String, String> files) {
            super(new PackLocationInfo("mod:made", Component.literal("made"), PackSource.BUILT_IN, Optional.empty()));
            this.files = new TreeMap<>(files);
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... path) {
            return null;
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
            String text = files.get(location.toString());
            return text == null ? null : () -> new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public void listResources(PackType type, String namespace, String path, PackResources.ResourceOutput out) {
            for (String name : files.keySet()) {
                ResourceLocation at = ResourceLocation.parse(name);
                if (at.getNamespace().equals(namespace) && at.getPath().startsWith(path)) out.accept(at, getResource(type, at));
            }
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            return Set.of("mod");
        }

        @Override
        public void close() {}
    }

    /** A mod's second pack class on its first one, passing every question on. */
    public static class SecondPack extends MapPack {
        public SecondPack(Map<String, String> files) {
            super(files);
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
            return super.getResource(type, location);
        }

        @Override
        public void listResources(PackType type, String namespace, String path, PackResources.ResourceOutput out) {
            super.listResources(type, namespace, path, out);
        }
    }

    private static PackResources translated(Class<? extends MapPack> which, Map<String, String> files) throws Exception {
        String base = MapPack.class.getName();
        Map<String, String[]> own = Map.of(base.replace('.', '/'), new String[] {"net/minecraft/server/packs/AbstractPackResources"});
        ClassLoader loader = new ClassLoader(RunTimePacks1201Test.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.equals(base) && !name.equals(SecondPack.class.getName())) return super.loadClass(name, resolve);
                Class<?> done = findLoadedClass(name);
                if (done != null) return done;
                try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                    ClassNode node = new ClassNode();
                    new ClassReader(in).accept(node, 0);
                    assertEquals(name.equals(base) ? 3 : 2, PackPaths1201.apply(node, own)); // the first also answers with its namespaces
                    ClassWriter w = new ClassWriter(0);
                    node.accept(w);
                    byte[] b = w.toByteArray();
                    return defineClass(name, b, 0, b.length);
                } catch (java.io.IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
        };
        return (PackResources) loader.loadClass(which.getName()).getConstructor(Map.class).newInstance(files);
    }

    private static String read(IoSupplier<InputStream> in) {
        if (in == null) return null;
        try (InputStream s = in.get()) {
            return new String(s.readAllBytes(), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static Map<String, String> list(PackResources pack, String path) {
        Map<String, String> out = new TreeMap<>();
        pack.listResources(PackType.SERVER_DATA, "mod", path, (at, in) -> assertNull(out.put(at.toString(), read(in)), "listed twice: " + at));
        return out;
    }

    private static final String RECIPE = """
            {"type":"minecraft:crafting_shapeless","ingredients":[{"item":"minecraft:stick"}],"result":{"item":"minecraft:diamond"}}""";

    @Test
    void whatTheModPutInUnderTheOldNamesIsFoundUnderTodays() throws Exception {
        for (Class<? extends MapPack> which : java.util.List.of(MapPack.class, SecondPack.class)) {
            PackResources pack = translated(which, Map.of("mod:recipes/gem.json", RECIPE, "mod:tags/items/gems.json", "{\"values\":[\"minecraft:diamond\"]}",
                    "mod:loot_tables/blocks/a.json", "{\"type\":\"minecraft:block\"}"));
            assertEquals(Map.of("mod:tags/item/gems.json", "{\"values\":[\"minecraft:diamond\"]}"), list(pack, "tags/item"));
            Map<String, String> recipes = list(pack, "recipe");
            assertEquals(Set.of("mod:recipe/gem.json"), recipes.keySet());
            assertTrue(recipes.get("mod:recipe/gem.json").contains("\"id\""), recipes.toString());
            assertTrue(read(pack.getResource(PackType.SERVER_DATA, ResourceLocation.parse("mod:recipe/gem.json"))).contains("\"id\""));
            assertEquals(Set.of("mod:loot_table/blocks/a.json"), list(pack, "loot_table").keySet());
            assertNotNull(pack.getResource(PackType.SERVER_DATA, ResourceLocation.parse("mod:tags/item/gems.json")));
            assertNull(pack.getResource(PackType.SERVER_DATA, ResourceLocation.parse("mod:tags/item/none.json")));
        }
    }

    @Test
    void whatStandsInTheTranslatedJarIsStillFoundAndNotConvertedAgain() throws Exception {
        String converted = "{\"type\":\"minecraft:crafting_shapeless\",\"result\":{\"id\":\"minecraft:diamond\",\"count\":1}}";
        for (Class<? extends MapPack> which : java.util.List.of(MapPack.class, SecondPack.class)) {
            PackResources pack = translated(which, Map.of("mod:recipe/gem.json", converted, "mod:tags/item/gems.json", "{}"));
            assertEquals(Map.of("mod:recipe/gem.json", converted), list(pack, "recipe"));
            assertEquals(Map.of("mod:tags/item/gems.json", "{}"), list(pack, "tags/item"));
            assertEquals(converted, read(pack.getResource(PackType.SERVER_DATA, ResourceLocation.parse("mod:recipe/gem.json"))));
        }
    }

    @Test
    void picturesAndOldQuestionsPassUnchanged() throws Exception {
        PackResources pack = translated(MapPack.class, Map.of("mod:recipes/gem.json", RECIPE, "mod:textures/a.png", "x"));
        assertEquals("x", read(pack.getResource(PackType.CLIENT_RESOURCES, ResourceLocation.parse("mod:textures/a.png"))));
        // the mod's own code asks its pack by the name it knows
        assertEquals(Map.of("mod:recipes/gem.json", RECIPE), list(pack, "recipes"));
        assertEquals(RECIPE, read(pack.getResource(PackType.SERVER_DATA, ResourceLocation.parse("mod:recipes/gem.json"))));
    }
}
