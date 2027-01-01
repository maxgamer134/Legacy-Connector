package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.module.Configuration;
import java.lang.module.ModuleFinder;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * Two jars with main classes in one package: both main classes are in the second jar's module. The rest of the first jar is still known as its mod's, so
 * its code reads its own version's block numbers when it draws (RedPower 2.0pr6 beside mods of other versions drew the missing texture everywhere).
 */
class ModsInSplitPackagesTest {
    @TempDir
    Path dir;
    private static final String SHIM = "legacyconnector/v1_7_10/net/minecraft/world/";
    private Class<?> firstMain, firstCode, secondMain, secondCode;
    private ClassLoader loader;

    private static final class Host extends ModContainer {
        Host(IModInfo info) {
            super(info);
        }

        @Override
        public net.neoforged.bus.api.IEventBus getEventBus() {
            return null;
        }
    }

    private static <T> T answering(Class<T> type, String method, Object answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, m, args) -> {
            if (m.getName().equals(method)) return answer;
            if (m.getName().equals("getModId") || m.getName().equals("getNamespace")) return "splitmod";
            return m.getReturnType() == boolean.class ? (Object) false : m.getReturnType() == int.class ? (Object) 0 : null;
        }));
    }

    private static IModFileInfo file(String module) {
        var file = answering(net.neoforged.neoforgespi.locating.IModFile.class, "getFileName", module + ".jar");
        return IModFileInfo.class.cast(Proxy.newProxyInstance(IModFileInfo.class.getClassLoader(), new Class<?>[] {IModFileInfo.class},
                (proxy, m, args) -> m.getName().equals("moduleName") ? module : m.getName().equals("getFile") ? file : null));
    }

    private static IModInfo info(String module) {
        return IModInfo.class.cast(Proxy.newProxyInstance(IModInfo.class.getClassLoader(), new Class<?>[] {IModInfo.class}, (proxy, m, args) -> switch (m.getName()) {
            case "getOwningFile" -> file(module);
            case "getModId", "getNamespace" -> module;
            default -> m.getReturnType() == boolean.class ? (Object) false : m.getReturnType() == int.class ? (Object) 0 : null;
        }));
    }

    private static LegacyModRecord mod(String version, String id, Class<?> main, String module) {
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("version", "1.0");
        var mod = new LegacyModRecord(version, id, main.getName(), new Host(info(module)), null, meta);
        mod.mainClass = main;
        return mod;
    }

    private void jar(String module, String... classes) throws Exception {
        var manifest = new java.util.jar.Manifest();
        manifest.getMainAttributes().putValue("Manifest-Version", "1.0");
        manifest.getMainAttributes().putValue("Automatic-Module-Name", module);
        try (var out = new JarOutputStream(Files.newOutputStream(dir.resolve(module + ".jar")), manifest)) {
            for (String name : classes) {
                var w = new ClassWriter(0);
                String parent = name.contains("WorldProvider") ? SHIM + "WorldProvider" : name.contains("BiomeGen") ? SHIM + "biome/BiomeGenBase" : "java/lang/Object";
                w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, parent, null);
                var init = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
                init.visitCode();
                init.visitVarInsn(Opcodes.ALOAD, 0);
                boolean biome = parent.endsWith("BiomeGenBase");
                if (biome) {
                    init.visitIntInsn(Opcodes.SIPUSH, 201);
                    init.visitInsn(Opcodes.ICONST_0);
                }
                init.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", biome ? "(IZ)V" : "()V", false);
                init.visitInsn(Opcodes.RETURN);
                init.visitMaxs(3, 1);
                init.visitEnd();
                if (name.contains("BiomeGenOwn")) { // makes its biome when the class is first touched
                    w.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "made", "L" + name + ";", null, null).visitEnd();
                    var first = w.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
                    first.visitCode();
                    first.visitTypeInsn(Opcodes.NEW, name);
                    first.visitInsn(Opcodes.DUP);
                    first.visitMethodInsn(Opcodes.INVOKESPECIAL, name, "<init>", "()V", false);
                    first.visitFieldInsn(Opcodes.PUTSTATIC, name, "made", "L" + name + ";");
                    first.visitInsn(Opcodes.RETURN);
                    first.visitMaxs(2, 0);
                    first.visitEnd();
                }
                if (name.endsWith("Villagers")) {
                    var register = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "register", "()Lnet/minecraft/resources/ResourceLocation;", null, null);
                    register.visitCode();
                    register.visitIntInsn(Opcodes.SIPUSH, 2435);
                    register.visitMethodInsn(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/core/entity/OldVillagerNames", "id",
                            "(I)Lnet/minecraft/resources/ResourceLocation;", false);
                    register.visitInsn(Opcodes.ARETURN);
                    register.visitMaxs(1, 0);
                    register.visitEnd();
                }
                w.visitEnd();
                out.putNextEntry(new JarEntry(name + ".class"));
                out.write(w.toByteArray());
                out.closeEntry();
            }
            String moved = switch (module) {
                case "secondjar" -> "splitmods/FirstMod\tfirstjar.jar\nsplitmods/ThirdMod\tthirdjar.jar\nsplitmods/moved/WorldProviderMoon\tthirdjar.jar\n"
                        + "splitmods/moved/BiomeGenOwnMoved\tthirdjar.jar\n";
                case "sharedlibrary" -> "splitmods/shared/BiomeGenOwnShared\tsecondjar.jar\n";
                default -> null;
            };
            if (moved != null) {
                out.putNextEntry(new JarEntry(MovedClasses.LIST));
                out.write(moved.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
    }

    @BeforeEach
    void twoJarsAsFmlLoadsThem() throws Exception {
        jar("firstjar", "splitmods/first/Code");
        jar("secondjar", "splitmods/FirstMod", "splitmods/SecondMod", "splitmods/second/Code", "splitmods/second/WorldProviderMoon",
                "splitmods/second/BiomeGenMoon", "splitmods/second/BiomeGenOwnSecond", "splitmods/ThirdMod", "splitmods/moved/WorldProviderMoon",
                "splitmods/moved/BiomeGenOwnMoved", "splitmods/second/Villagers");
        jar("thirdjar", "splitmods/third/Code");
        jar("sharedlibrary", "splitmods/shared/BiomeGenOwnShared");
        var parent = ModuleLayer.boot();
        var found = Configuration.resolve(ModuleFinder.of(dir), List.of(parent.configuration()), ModuleFinder.of(), Set.of("firstjar", "secondjar", "thirdjar", "sharedlibrary"));
        var layer = ModuleLayer.defineModulesWithOneLoader(found, List.of(parent), getClass().getClassLoader()).layer();
        loader = layer.findLoader("firstjar");
        firstMain = loader.loadClass("splitmods.FirstMod");
        firstCode = loader.loadClass("splitmods.first.Code");
        secondMain = loader.loadClass("splitmods.SecondMod");
        secondCode = loader.loadClass("splitmods.second.Code");
        assertSame(firstMain.getModule(), secondMain.getModule());
        assertNotSame(firstMain.getModule(), firstCode.getModule());
    }

    @Test
    void theCodeOfBothJarsHasItsModsVersion() {
        assertNull(Ids.versionOf(firstCode));
        // the first mod's step comes first, and its main class is in the second jar's module: that module stays the second mod's
        LegacyLifecycle.phase(List.of(mod("1.4.7", "First", firstMain, "firstjar"), mod("1.6.4", "Second", secondMain, "secondjar")), "construction", m -> {});
        assertEquals("1.4.7", Ids.versionOf(firstCode));
        assertEquals("1.6.4", Ids.versionOf(secondCode));
        assertEquals("1.4.7", Ids.versionOf(firstMain));
        assertEquals("1.6.4", Ids.versionOf(secondMain));
    }

    @Test
    void aClassBelongsToTheModOfItsJar() {
        var first = mod("1.4.7", "First", firstMain, "firstjar");
        var second = mod("1.4.7", "Second", secondMain, "secondjar");
        assertTrue(first.holds(firstCode) && second.holds(secondCode));
        assertFalse(first.holds(secondCode) || second.holds(firstCode));
        assertTrue(first.holds(firstMain) && second.holds(secondMain));
        assertFalse(first.holds(secondMain) || second.holds(firstMain));
    }

    private interface Body {
        void run() throws Exception;
    }

    @SuppressWarnings("unchecked")
    private static void with(List<LegacyModRecord> present, Body body) throws Exception {
        var field = LegacyMods.class.getDeclaredField("MODS");
        field.setAccessible(true);
        var mods = (List<LegacyModRecord>) field.get(null);
        var names = LegacyMods.class.getDeclaredField("BY_LEGACY_ID");
        names.setAccessible(true);
        var byId = (java.util.Map<String, LegacyModRecord>) names.get(null);
        var before = List.copyOf(mods);
        mods.clear();
        mods.addAll(present);
        for (var mod : present) byId.put(mod.legacyId.toLowerCase(java.util.Locale.ROOT), mod);
        try {
            body.run();
        } finally {
            mods.clear();
            mods.addAll(before);
            for (var mod : present) byId.remove(mod.legacyId.toLowerCase(java.util.Locale.ROOT), mod);
        }
    }

    private static ResourceLocation key(String s) {
        return ResourceLocation.parse(s);
    }

    /** Where the game keeps a dimension's chunks, as DimensionStorageFolderMixin answers it. */
    private static Path chunks(Path world, ResourceLocation now) {
        Path own = FormerDimensionKeys.folder(world, now);
        if (Files.isDirectory(own)) return own;
        var saved = FormerDimensionKeys.saved(world, now, LegacyDimensions.otherKeys(now));
        return saved == null ? own : FormerDimensionKeys.folder(world, saved);
    }

    private static List<String> dimensions(Path world) throws Exception {
        try (var all = Files.walk(world)) {
            return all.filter(p -> p.endsWith("region")).map(p -> world.resolve("dimensions").relativize(p.getParent()).toString().replace('\\', '/')).sorted().toList();
        }
    }

    /**
     * 0.6.3 and the builds after it named a dimension of the second jar after the first mod, whose main class is in the same module, or by its number when no
     * mod's main class was there. Such a world is opened and saved twice: its chunks are found and there is one folder.
     */
    @ParameterizedTest
    @CsvSource({"firstjar/moon", "legacyconnector/dim/8713", "legacyconnector/dim_8713", "secondjar/moon"})
    void aDimensionSavedUnderAnEarlierNameKeepsItsFolder(String saved, @TempDir Path world) throws Exception {
        GameForTests.boot();
        with(List.of(mod("1.7.10", "First", firstMain, "firstjar"), mod("1.7.10", "Second", secondMain, "secondjar")), () -> {
            DimensionManager.registerProviderType(8713, loader.loadClass("splitmods.second.WorldProviderMoon"), false);
            try {
                DimensionManager.registerDimension(8713, 8713);
                var now = LegacyDimensions.id(8713);
                assertEquals(key("secondjar:moon"), now);
                Path before = world.resolve("dimensions").resolve(saved).resolve("region");
                Files.createDirectories(before);
                Files.writeString(before.resolve("r.0.0.mca"), "chunks");
                for (int save = 0; save < 2; save++) {
                    Path region = chunks(world, now).resolve("region");
                    assertEquals(save == 0 ? "chunks" : "saved again", Files.readString(region.resolve("r.0.0.mca")));
                    Files.createDirectories(region);
                    Files.writeString(region.resolve("r.0.0.mca"), "saved again");
                    assertEquals(List.of(saved), dimensions(world));
                }
                // a player saved in there
                var old = ResourceKey.create(Registries.DIMENSION, key("firstjar:moon"));
                assertEquals(now, LegacyDimensions.alias(old).location());
            } finally {
                DimensionManager.unregisterDimension(8713);
                DimensionManager.unregisterProviderType(8713);
            }
        });
    }

    /** The former names never lead to the folder of another dimension of the mod, and the number a name had beside the other mod's own is known. */
    @Test
    void aFormerNameIsNeverAnotherDimensionsFolder() throws Exception {
        var provider = loader.loadClass("splitmods.second.WorldProviderMoon");
        with(List.of(mod("1.7.10", "First", firstMain, "firstjar"), mod("1.7.10", "Second", secondMain, "secondjar")), () -> {
            var two = Set.of(key("secondjar:moon"), key("secondjar:moon_6"));
            assertEquals(List.of(key("firstjar:moon"), key("firstjar:moon_5")), FormerDimensionKeys.of(provider, 5, key("secondjar:moon"), two::contains, "moon"));
            assertEquals(List.of(key("firstjar:moon_6")), FormerDimensionKeys.of(provider, 6, key("secondjar:moon_6"), two::contains, "moon"));
            var firstsOwn = Set.of(key("secondjar:moon"), key("firstjar:moon"));
            assertEquals(List.of(key("firstjar:moon_5")), FormerDimensionKeys.of(provider, 5, key("secondjar:moon"), firstsOwn::contains, "moon"));
        });
    }

    /** What the layer says about dimensions while it is open. */
    private static final class Log extends org.apache.logging.log4j.core.appender.AbstractAppender implements AutoCloseable {
        final List<String> lines = new java.util.concurrent.CopyOnWriteArrayList<>();
        private final org.apache.logging.log4j.core.Logger of =
                (org.apache.logging.log4j.core.Logger) org.apache.logging.log4j.LogManager.getLogger("LegacyConnector/Dimensions");

        Log() {
            super("SplitDimensions", null, null, false, org.apache.logging.log4j.core.config.Property.EMPTY_ARRAY);
            start();
            of.addAppender(this);
        }

        @Override
        public void append(org.apache.logging.log4j.core.LogEvent event) {
            if (event.getLevel() == org.apache.logging.log4j.Level.WARN) lines.add(event.getMessage().getFormattedMessage());
        }

        @Override
        public void close() {
            of.removeAppender(this);
            stop();
        }
    }

    private List<LegacyModRecord> three() throws Exception {
        var all = List.of(mod("1.7.10", "First", firstMain, "firstjar"), mod("1.7.10", "Second", secondMain, "secondjar"),
                mod("1.7.10", "Third", loader.loadClass("splitmods.ThirdMod"), "thirdjar"));
        for (var mod : all) mod.platformData = new org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710(mod);
        return all;
    }

    /**
     * The main classes of three mods in one module, two of them with a dimension "moon": both were the first mod's for earlier builds, the second one asked with
     * its number. Each finds its own land again, whichever of the two had the plain name, and never the other's.
     */
    @ParameterizedTest
    @CsvSource({"firstjar/moon, firstjar/moon_8714", "firstjar/moon_8713, firstjar/moon", "firstjar/moon, ''"})
    void twoDimensionsNeverShareAnEarlierFolder(String seconds, String thirds, @TempDir Path world) throws Exception {
        GameForTests.boot();
        with(three(), () -> {
            DimensionManager.registerProviderType(8713, loader.loadClass("splitmods.second.WorldProviderMoon"), false);
            DimensionManager.registerProviderType(8714, loader.loadClass("splitmods.moved.WorldProviderMoon"), false);
            try {
                DimensionManager.registerDimension(8713, 8713);
                DimensionManager.registerDimension(8714, 8714);
                var second = LegacyDimensions.id(8713);
                var third = LegacyDimensions.id(8714);
                assertEquals(List.of(key("secondjar:moon"), key("thirdjar:moon")), List.of(second, third));
                var folders = world.resolve("dimensions");
                Files.createDirectories(folders.resolve(seconds).resolve("region"));
                var land = Files.writeString(folders.resolve(seconds).resolve("region/r.0.0.mca"), "land");
                if (!thirds.isEmpty()) Files.createDirectories(folders.resolve(thirds).resolve("region"));
                for (int start = 0; start < 2; start++) {
                    Path a, b;
                    try (var log = new Log()) {
                        a = chunks(world, second);
                        b = chunks(world, third);
                        // only the plain name is there, and each of the two can have had it: the choice is in the log, once, with both names
                        assertEquals(thirds.isEmpty() && start == 0 ? 1 : 0, log.lines.size(), log.lines.toString());
                        for (String line : log.lines) {
                            assertTrue(line.contains("firstjar:moon ") && line.contains("of secondjar:moon or of thirdjar:moon: secondjar:moon uses it"), line);
                        }
                    }
                    assertEquals("land", Files.readString(land));
                    Files.createDirectories(a.resolve("region"));
                    Files.createDirectories(b.resolve("region"));
                    assertEquals(folders.resolve(seconds), a);
                    assertEquals(folders.resolve(thirds.isEmpty() ? "thirdjar/moon" : thirds), b);
                    assertEquals(2, dimensions(world).size());
                }
                // without a world: what earlier builds would have named them, in the order of their numbers
                assertEquals(second, LegacyDimensions.alias(ResourceKey.create(Registries.DIMENSION, key("firstjar:moon"))).location());
                assertEquals(third, LegacyDimensions.alias(ResourceKey.create(Registries.DIMENSION, key("firstjar:moon_8714"))).location());
            } finally {
                for (int id : new int[] {8713, 8714}) {
                    DimensionManager.unregisterDimension(id);
                    DimensionManager.unregisterProviderType(id);
                }
            }
        });
    }

    /** Classes of several jars in one module: each has its jar's mod, whichever class is asked for first. */
    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void theOwnerDoesNotDependOnWhoAsksFirst(boolean secondFirst) throws Exception {
        with(three(), () -> {
            var classes = new java.util.ArrayList<>(List.of(firstMain, secondCode, loader.loadClass("splitmods.ThirdMod")));
            if (secondFirst) java.util.Collections.reverse(classes);
            var owners = new java.util.TreeMap<String, String>();
            for (var type : classes) owners.put(type.getName(), org.kylebeep.legacyconnector.core.degraded.DegradedOwners.recordOf(type).legacyId);
            assertEquals(java.util.Map.of("splitmods.FirstMod", "First", "splitmods.second.Code", "Second", "splitmods.ThirdMod", "Third"), owners);
        });
    }

    /** Saved chunks hold a structure's name and its places are reckoned from it, so it stays the one of earlier builds: of the first mod with its main class there. */
    @Test
    void aStructureKeepsTheNameEarlierBuildsGaveIt() throws Exception {
        with(three(), () -> {
            for (var type : List.of(loader.loadClass("splitmods.ThirdMod"), secondCode, firstMain)) {
                assertEquals("firstjar", org.kylebeep.legacyconnector.core.worldgen.LegacyStructureRegistry.namespaceOf(type), type.getName());
            }
            assertEquals("legacyconnector", org.kylebeep.legacyconnector.core.worldgen.LegacyStructureRegistry.namespaceOf(firstCode));
        });
    }

    /** Saved villagers hold the name of their profession: a class of the second jar that registers one by its number gives it the name of earlier builds. */
    @Test
    void aVillagerProfessionKeepsItsEarlierName() throws Exception {
        var register = loader.loadClass("splitmods.second.Villagers").getMethod("register");
        with(three(), () -> assertEquals(key("firstjar:villager_2435"), register.invoke(null)));
    }

    /** Saved entities hold the name of their type: registered while no mod is active, it is named as earlier builds named it. */
    @Test
    void anEntityRegisteredWhileNoModIsActiveKeepsItsEarlierName() throws Exception {
        var registering = legacyconnector.v1_7_10.cpw.mods.fml.common.registry.EntityRegistry.class.getDeclaredMethod("registering", Class.class);
        registering.setAccessible(true);
        with(three(), () -> {
            assertNull(org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active());
            assertEquals("firstjar", ((LegacyModRecord) registering.invoke(null, secondCode)).modernId);
        });
    }

    /** The same for an entity class a mod only puts into the game's list of names. */
    @Test
    void anEntityOnlyPutIntoTheGamesListKeepsItsEarlierName() throws Exception {
        var mapped = org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.class.getDeclaredMethod("modOf", Class.class);
        mapped.setAccessible(true);
        with(three(), () -> {
            assertNull(org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active());
            assertEquals("firstjar", mapped.invoke(null, secondCode));
        });
    }

    /** Biomes a class makes when it is first touched are made by the layer: named after the mod of the class, and found under the name of earlier builds. */
    @Test
    void aBiomeClassIsRunByItsOwnModAndKeepsItsEarlierName() throws Exception {
        GameForTests.boot();
        var mods = three();
        with(mods, () -> {
            org.kylebeep.legacyconnector.v1_7_10.bridge.BiomeClassesForTests.initialize(mods);
            var expected = new java.util.LinkedHashMap<String, String[]>();
            expected.put("splitmods.second.BiomeGenOwnSecond", new String[] {"secondjar", "firstjar"});
            expected.put("splitmods.moved.BiomeGenOwnMoved", new String[] {"thirdjar", "firstjar"});
            expected.put("splitmods.shared.BiomeGenOwnShared", new String[] {"secondjar", "legacyconnector"});
            for (var e : expected.entrySet()) {
                var biome = (BiomeGenBase) loader.loadClass(e.getKey()).getField("made").get(null);
                biome.biomeName = e.getKey().substring(e.getKey().lastIndexOf('.') + 1);
                var now = biome.mcc$modernId();
                assertEquals(e.getValue()[0], now.getNamespace(), e.getKey());
                ResourceKey<net.minecraft.core.Registry<String>> names = ResourceKey.createRegistryKey(key("splitmods:test"));
                var registry = new net.minecraft.core.MappedRegistry<String>(names, com.mojang.serialization.Lifecycle.stable());
                net.minecraft.core.Registry.register(registry, now, e.getKey());
                NameMappings.addAliases(NameMappings.Kind.BIOME, registry);
                assertEquals(e.getKey(), registry.get(ResourceLocation.fromNamespaceAndPath(e.getValue()[1], now.getPath())), e.getKey());
            }
        });
    }

    /** The same for a biome: chunks hold its name, and the earlier one is the same biome, not a second one. */
    @Test
    void aBiomeSavedUnderAnEarlierNameIsTheSameBiome() throws Exception {
        GameForTests.boot();
        with(List.of(mod("1.7.10", "First", firstMain, "firstjar"), mod("1.7.10", "Second", secondMain, "secondjar")), () -> {
            var biome = (BiomeGenBase) loader.loadClass("splitmods.second.BiomeGenMoon").getConstructor().newInstance();
            biome.biomeName = "Moon";
            var now = biome.mcc$modernId();
            assertEquals(key("secondjar:moon"), now);
            ResourceKey<net.minecraft.core.Registry<String>> names = ResourceKey.createRegistryKey(key("splitmods:test"));
            var registry = new net.minecraft.core.MappedRegistry<String>(names, com.mojang.serialization.Lifecycle.stable());
            net.minecraft.core.Registry.register(registry, now, "the moon");
            NameMappings.addAliases(NameMappings.Kind.BIOME, registry);
            assertEquals("the moon", registry.get(key("firstjar:moon")));
            assertEquals(List.of(now), List.copyOf(registry.keySet()));
            assertEquals(now, registry.getKey(registry.get(key("firstjar:moon"))));
        });
    }

    @Test
    void withoutAJarTheMainClassSaysIt() {
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "first");
        var mod = new LegacyModRecord("1.4.7", "First", firstMain.getName(), null, null, meta);
        assertNull(mod.module());
        mod.mainClass = firstMain;
        assertSame(firstMain.getModule(), mod.module());
    }
}
