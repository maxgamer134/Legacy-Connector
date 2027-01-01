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

    abstract static class Trees extends LegacyAbstractPackResources1192 implements PackResources1192.Listing1182 {
        Trees() {
            super(new java.io.File("dummy"));
        }

        public InputStream open(PackType type, ResourceLocation id) throws FileNotFoundException {
            if (!id.equals(A)) throw new FileNotFoundException(id.toString());
            return new ByteArrayInputStream("tree".getBytes(StandardCharsets.UTF_8));
        }

        @Override
        protected InputStream getResource(String path) throws FileNotFoundException {
            throw new FileNotFoundException(path);
        }

        @Override
        protected boolean hasResource(String path) {
            return false;
        }

        @Override
        public Collection<ResourceLocation> getResources(PackType type, String namespace, String path, Predicate<ResourceLocation> filter) {
            return List.of();
        }

        @Override
        public Collection<ResourceLocation> getResources(PackType type, String namespace, String path, int maxDepth, Predicate<String> filter) {
            return maxDepth == 3 ? List.of(A) : List.of();
        }

        @Override
        public java.util.Set<String> getNamespaces(PackType type) {
            return java.util.Set.of("m");
        }

        @Override
        public void close() {}
    }

    /** The pack as the loader leaves it: its old {@code getResource}, which answers a stream, beside the game's, which answers a supplier. */
    private static Trees trees() {
        var type = org.objectweb.asm.Type.getInternalName(Trees.class);
        var open = "(Lnet/minecraft/server/packs/PackType;Lnet/minecraft/resources/ResourceLocation;)Ljava/io/InputStream;";
        var w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        w.visit(org.objectweb.asm.Opcodes.V21, org.objectweb.asm.Opcodes.ACC_SUPER, type + "Loaded", null, type,
                new String[] {org.objectweb.asm.Type.getInternalName(PackResources1192.Open.class)});
        var init = w.visitMethod(0, "<init>", "()V", null, null);
        init.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        init.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, type, "<init>", "()V", false);
        init.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        init.visitMaxs(0, 0);
        var get = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "getResource", open, null, null);
        for (int i = 0; i < 3; i++) get.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, i);
        get.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, type, "open", open, false);
        get.visitInsn(org.objectweb.asm.Opcodes.ARETURN);
        get.visitMaxs(0, 0);
        try {
            var made = java.lang.invoke.MethodHandles.lookup().defineClass(w.toByteArray()).getDeclaredConstructor();
            made.setAccessible(true);
            return (Trees) made.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * A mod's pack of its own file kind: it is asked with no pack type and opens the files itself, while the game's base class, whose {@code hasResource}
     * it leaves alone, knows none of them (a tree pack).
     */
    @Test
    void aModsPackOpensItsFilesItselfWithoutAPackType() throws java.io.IOException {
        var trees = trees();
        try (InputStream in = PackResources1192.getResource(trees, null, A)) {
            assertEquals("tree", new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        assertEquals(List.of(A), List.copyOf(org.kylebeep.legacyconnector.v1_18_2.migrate.PackListing1182.getResources(trees, null, "m", "trees", 3, name -> true)),
                "its own listing, with the depth it was asked for");
        org.junit.jupiter.api.Assertions.assertThrows(FileNotFoundException.class,
                () -> PackResources1192.getResource(trees, null, ResourceLocation.fromNamespaceAndPath("m", "none")));
        // its super.getResource(type, id), marked by the loader, is not answered by the method that makes it
        String key = "getResource" + java.lang.invoke.MethodType.methodType(InputStream.class, PackType.class, ResourceLocation.class).toMethodDescriptorString();
        org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.enter(trees, key, trees.getClass().getName().replace('.', '/'));
        try {
            org.junit.jupiter.api.Assertions.assertThrows(FileNotFoundException.class, () -> PackResources1192.getResource(trees, PackType.SERVER_DATA, A));
        } finally {
            org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.exit();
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

    /** The base class of a 1.19.2 pack with files of its own, apart from data and assets, as Dynamic Trees' is: {@link #ownPack} adds its getResource. */
    public abstract static class OwnFiles extends LegacyAbstractPackResources1192 {
        protected OwnFiles() {
            super(new java.io.File("own-pack"));
        }

        public static InputStream open(PackType type, ResourceLocation id) throws FileNotFoundException {
            if (!id.getPath().equals("species/oak.json")) throw new FileNotFoundException(id.toString());
            return new ByteArrayInputStream((type + " " + id).getBytes(StandardCharsets.UTF_8));
        }

        @Override
        protected InputStream getResource(String path) throws java.io.IOException {
            throw new FileNotFoundException(path);
        }

        @Override
        protected boolean hasResource(String path) {
            return false;
        }

        @Override
        public Collection<ResourceLocation> getResources(PackType type, String namespace, String path, Predicate<ResourceLocation> filter) {
            return List.of(ResourceLocation.fromNamespaceAndPath(namespace, path + "/oak.json"));
        }

        @Override
        public java.util.Set<String> getNamespaces(PackType type) {
            return java.util.Set.of("m");
        }

        @Override
        public void close() {}
    }

    /** A translated pack class has 1.19.2's getResource beside 1.21.1's: they differ in the return type alone, which Java source cannot write. */
    private static net.minecraft.server.packs.PackResources ownPack() throws Exception {
        String base = OwnFiles.class.getName().replace('.', '/'), name = base + "Pack", open = PackResources1192.Open.class.getName().replace('.', '/');
        String desc = "(Lnet/minecraft/server/packs/PackType;Lnet/minecraft/resources/ResourceLocation;)Ljava/io/InputStream;";
        var w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        w.visit(org.objectweb.asm.Opcodes.V21, org.objectweb.asm.Opcodes.ACC_PUBLIC, name, null, base, new String[] {open});
        var init = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        init.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, base, "<init>", "()V", false);
        init.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        var get = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "getResource", desc, null, null);
        get.visitCode();
        get.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 1);
        get.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 2);
        get.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESTATIC, base, "open", desc, false);
        get.visitInsn(org.objectweb.asm.Opcodes.ARETURN);
        get.visitMaxs(0, 0);
        get.visitEnd();
        w.visitEnd();
        Class<?> c = java.lang.invoke.MethodHandles.lookup().defineClass(w.toByteArray());
        return (net.minecraft.server.packs.PackResources) c.getConstructor().newInstance();
    }

    /**
     * Such a pack lists and opens its files with no pack type. 1.19.2 opened what a pack listed, and what a mod asked its pack for, and never asked
     * {@code hasResource} first, which the base class answers from the type's folder.
     */
    @Test
    void aPackOpensItsOwnFilesWithoutAPackType() throws Exception {
        var pack = ownPack();
        ResourceLocation oak = ResourceLocation.fromNamespaceAndPath("m", "species/oak.json");
        assertEquals("null m:species/oak.json", new String(PackResources1192.getResource(pack, null, oak).readAllBytes(), StandardCharsets.UTF_8));
        org.junit.jupiter.api.Assertions.assertThrows(FileNotFoundException.class,
                () -> PackResources1192.getResource(pack, null, ResourceLocation.fromNamespaceAndPath("m", "species/gone.json")));
        assertEquals(false, PackResources1192.hasResource(pack, PackType.SERVER_DATA, oak));
        List<String> seen = new ArrayList<>();
        PackResources1192.list(pack, null, "m", "species", (id, s) -> {
            try {
                seen.add(id + " = " + new String(s.get().readAllBytes(), StandardCharsets.UTF_8));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        assertEquals(List.of("m:species/oak.json = null m:species/oak.json"), seen);
    }
}
