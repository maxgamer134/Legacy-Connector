package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ForgeWorldType1165;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** A Forge 36/37 world type that makes the world settings itself (Biomes O' Plenty 1.16.5 and 1.17.1) keeps the dimensions it puts there. */
class WorldTypeDimensions1165Test {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("m", "own_nether");

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static ChunkGenerator flat(Registry<Biome> biomes) {
        return new FlatLevelSource(new FlatLevelGeneratorSettings(Optional.empty(), biomes.getHolderOrThrow(Biomes.PLAINS), List.of()));
    }

    private static class PlainType extends ForgeWorldType1165 {
        PlainType() {
            super((IBasicChunkGeneratorFactory) null);
        }

        @Override
        public ChunkGenerator createChunkGenerator(Registry<Biome> biomes, Registry<NoiseGeneratorSettings> settings, long seed, String options) {
            return flat(biomes);
        }
    }

    /** Biomes O' Plenty 1.17.1's way: the game's default dimensions, its nether registered over the game's when the config says so, its overworld in front. */
    private static final class OwnNether extends PlainType {
        private final boolean nether;
        private ChunkGenerator made;

        OwnNether(boolean nether) {
            this.nether = nether;
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public WorldGenSettings createSettings(RegistryAccess registries, long seed, boolean structures, boolean loot, String options) {
            var types = registries.registryOrThrow(Registries.DIMENSION_TYPE);
            var biomes = registries.registryOrThrow(Registries.BIOME);
            var noise = registries.registryOrThrow(Registries.NOISE_SETTINGS);
            MappedRegistry dimensions = DimensionTypes1165.defaultDimensions(types, biomes, noise, seed);
            if (nether) {
                made = flat(biomes);
                Generators1165.register(dimensions, (net.minecraft.resources.ResourceKey) LevelStem.NETHER,
                        new LevelStem(types.getHolderOrThrow(BuiltinDimensionTypes.NETHER), made), Lifecycle.stable());
            }
            return Generators1165.worldGenSettings(seed, structures, loot,
                    Generators1165.withOverworld(types, dimensions, createChunkGenerator(biomes, noise, seed, null)));
        }
    }

    @Test
    void theTypesOwnNetherIsInItsPreset() {
        Map<String, JsonObject> stems = WorldTypeDimensions1165.stems(ID, new OwnNether(true));
        assertEquals(Set.of("minecraft:the_nether"), stems.keySet(), "the end is the game's own");
        JsonObject nether = stems.get("minecraft:the_nether");
        assertEquals("minecraft:the_nether", nether.get("type").getAsString());
        assertEquals("{\"type\":\"legacyconnector:forge_world_type_1165\",\"world_type\":\"m:own_nether\",\"dimension\":\"minecraft:the_nether\"}",
                nether.get("generator").toString());
    }

    /** Biomes O' Plenty 1.16.5 names the type with 1.16's constant: a value without a name, which equals no registered type. */
    @Test
    void aTypeNamedByItsConstantIsFound() {
        ForgeWorldType1165 type = new PlainType() {
            @Override
            public WorldGenSettings createSettings(RegistryAccess registries, long seed, boolean structures, boolean loot, String options) {
                var biomes = registries.registryOrThrow(Registries.BIOME);
                MappedRegistry<LevelStem> dimensions = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.experimental());
                dimensions.register(LevelStem.NETHER, new LevelStem(Generators1165.dimensionType(() -> RegistrySuppliers1165.dimensionType("DEFAULT_NETHER")),
                        flat(biomes)), net.minecraft.core.RegistrationInfo.BUILT_IN);
                return Generators1165.worldGenSettings(seed, structures, loot, Generators1165.withOverworld(
                        registries.registryOrThrow(Registries.DIMENSION_TYPE), dimensions, flat(biomes)));
            }
        };
        Map<String, JsonObject> stems = WorldTypeDimensions1165.stems(ID, type);
        assertEquals(Set.of("minecraft:the_nether"), stems.keySet());
        assertEquals("minecraft:the_nether", stems.get("minecraft:the_nether").get("type").getAsString());
    }

    @Test
    void theGamesDimensionsStayTheGames() {
        assertEquals(Map.of(), WorldTypeDimensions1165.stems(ID, new OwnNether(false)), "the mod's config turned its nether off");
        assertEquals(Map.of(), WorldTypeDimensions1165.stems(ID, new PlainType()));
        // and not because its settings could not be made
        for (ForgeWorldType1165 type : List.of(new OwnNether(false), new PlainType())) {
            var made = type.createSettings(WorldTypeDimensions1165.beforeWorld(), 7L, true, false, "").dimensions().dimensions();
            assertEquals(Set.of(LevelStem.OVERWORLD, LevelStem.NETHER, LevelStem.END), Set.copyOf(made.keySet()));
            assertInstanceOf(FlatLevelSource.class, made.get(LevelStem.OVERWORLD).generator());
        }
    }

    @Test
    void theOverworldComesFromTheSettingsOfATypeThatMakesThem() {
        RegistryAccess registries = WorldTypeDimensions1165.beforeWorld();
        assertInstanceOf(FlatLevelSource.class, WorldTypeDimensions1165.overworld(ID, new OwnNether(true), registries, 7L));
        assertEquals(null, WorldTypeDimensions1165.overworld(ID, new PlainType(), registries, 7L));
    }

    /**
     * A mod's settings class as the loader leaves it: {@code asked++; return super.isDebug() | own;}, where the super call is marked and goes to the helper. Made
     * as bytes, since javac lets nothing extend a record. The access transformer that opens the record works in the running game only: here the record and
     * the class that asks are defined once more, the record without its final flag.
     */
    private static Class<?> ownSettings() throws ClassNotFoundException {
        String name = "test/OwnSettings", record = "net/minecraft/world/level/levelgen/WorldGenSettings";
        String options = "(Lnet/minecraft/world/level/levelgen/WorldOptions;Lnet/minecraft/world/level/levelgen/WorldDimensions;)V";
        String calls = "org/kylebeep/legacyconnector/v1_20_1/migrate/SuperCalls";
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, record, null);
        w.visitField(Opcodes.ACC_PUBLIC, "own", "Z", null, null);
        w.visitField(Opcodes.ACC_PUBLIC, "asked", "I", null, null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", options, null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitVarInsn(Opcodes.ALOAD, 2);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, record, "<init>", options, false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m = w.visitMethod(Opcodes.ACC_PUBLIC, "isDebug", "()Z", null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitInsn(Opcodes.DUP);
        m.visitFieldInsn(Opcodes.GETFIELD, name, "asked", "I");
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IADD);
        m.visitFieldInsn(Opcodes.PUTFIELD, name, "asked", "I");
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitLdcInsn("isDebug()Z");
        m.visitLdcInsn(name);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, calls, "enter", "(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;)V", false);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_16_5/world/Levels1165", "isDebug", "(L" + record + ";)Z", false);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, calls, "exit", "()V", false);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, name, "own", "Z");
        m.visitInsn(Opcodes.IOR);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        w.visitEnd();
        byte[] bytes = w.toByteArray();
        return new ClassLoader(WorldTypeDimensions1165Test.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String type, boolean resolve) throws ClassNotFoundException {
                synchronized (getClassLoadingLock(type)) {
                    Class<?> made = findLoadedClass(type);
                    if (made != null) return made;
                    if (type.equals("test.OwnSettings")) return defineClass(type, bytes, 0, bytes.length);
                    if (!type.equals(WorldGenSettings.class.getName()) && !type.equals(Levels1165.class.getName()) && !type.startsWith(Levels1165.class.getName() + "$")) return super.loadClass(type, resolve);
                    try (var in = getParent().getResourceAsStream(type.replace('.', '/') + ".class")) {
                        var node = new org.objectweb.asm.tree.ClassNode();
                        new org.objectweb.asm.ClassReader(in).accept(node, 0);
                        node.access &= ~Opcodes.ACC_FINAL;
                        ClassWriter open = new ClassWriter(0);
                        node.accept(open);
                        byte[] own = open.toByteArray();
                        return defineClass(type, own, 0, own.length);
                    } catch (java.io.IOException e) {
                        throw new ClassNotFoundException(type, e);
                    }
                }
            }
        }.loadClass("test.OwnSettings");
    }

    @Test
    void aSettingsClassMayAskItsSuperClassWhetherItIsADebugWorld() throws ReflectiveOperationException {
        WorldGenSettings plain = new OwnNether(false).createSettings(WorldTypeDimensions1165.beforeWorld(), 7L, true, false, "");
        assertEquals(false, Levels1165.isDebug(plain));
        Class<?> type = ownSettings();
        var asks = Class.forName(Levels1165.class.getName(), true, type.getClassLoader()).getMethod("isDebug", type.getSuperclass());
        for (boolean own : new boolean[] {false, true}) {
            Object settings = type.getConstructors()[0].newInstance(plain.options(), plain.dimensions());
            type.getField("own").setBoolean(settings, own);
            assertEquals(own, asks.invoke(null, settings));
            assertEquals(1, type.getField("asked").getInt(settings));
        }
    }

    @Test
    void theNetherGeneratorIsTheTypes() {
        OwnNether type = new OwnNether(true);
        LevelStem stem = type.createSettings(WorldTypeDimensions1165.beforeWorld(), 7L, true, false, "").dimensions().dimensions().get(LevelStem.NETHER);
        assertSame(type.made, stem.generator());
    }
}
