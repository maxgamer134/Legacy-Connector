package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyStructures1152;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.world.SurfaceBuilders1165;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.StructureFeature1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;

/** What Forge put into a mod's {@code @ObjectHolder} fields of biomes, paintings and surface builders, whose registries 1.21.1 lacks or fills from data. */
class ObjectHolderFill1201Test {
    /** The fields of a mod's holder class. */
    static class Holders {
        public static Biome marsh, unknown, mountains, plains, renamed, later, laterOwn;
        public static PaintingVariant kebab, noPainting, ownPainting, eventPainting, failing;
        public static SurfaceBuilder1165 vanillaBuilder, ownBuilder, noBuilder;
        public static EntityDataSerializer<?> serializer, noSerializer;
        public static StructureFeature1182<?> temple, noStructure;
        public static StructureFeature1171<?> well;
        public static Feature<?> plainFeature, wellAsFeature;
    }

    private static Biome own;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        assertNull(ObjectHolders1201.biome(vanilla("plains"), "1.16.5"), "the game's biomes wait for the biome event");
        own = org.kylebeep.legacyconnector.v1_19_2.migrate.Biomes1192.overworldJungle(); // a biome of its own: one object has one name in a registry
        assertTrue(BuiltinRegistries1192.registerData(Registries.BIOME, id("marsh"), own));
        ObjectHolders1201.afterBiomes();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("holderfill", path);
    }

    private static ResourceLocation vanilla(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }

    private static boolean fill(String field, String registry, ResourceLocation key, String source) throws Exception {
        return ObjectHolders1201.fill(Holders.class.getField(field), registry, key, source);
    }

    @Test
    void aModsBiomeIsFilledInEveryVersion() throws Exception {
        assertTrue(fill("marsh", "", id("marsh"), "1.14.4"));
        assertSame(own, Holders.marsh);
        assertTrue(fill("laterOwn", "minecraft:worldgen/biome", id("marsh"), "1.20.1"));
        assertSame(own, Holders.laterOwn);
    }

    @Test
    void aNameNobodyRegisteredLeavesTheFieldAsItWas() throws Exception {
        assertFalse(fill("unknown", "", id("nothing"), "1.16.5"));
        assertNull(Holders.unknown);
        Holders.unknown = own;
        assertFalse(fill("unknown", "", id("nothing"), "1.16.5"));
        assertSame(own, Holders.unknown);
        assertFalse(fill("noPainting", "", id("nothing"), "1.18.2"));
        assertNull(Holders.noPainting);
        assertFalse(fill("noBuilder", "", id("nothing"), "1.16.5"));
        assertNull(Holders.noBuilder);
    }

    @Test
    void theGamesBiomesAnswerTheirOldNamesToo() throws Exception {
        assertTrue(fill("plains", "", vanilla("plains"), "1.19.2"));
        assertSame(BuiltinRegistries1192.vanillaValue(Registries.BIOME, vanilla("plains")), Holders.plains);
        assertTrue(fill("mountains", "", vanilla("mountains"), "1.16.5"));
        assertSame(BuiltinRegistries1192.vanillaValue(Registries.BIOME, vanilla("windswept_hills")), Holders.mountains);
        assertTrue(fill("renamed", "", vanilla("snowy_tundra"), "1.14.4"));
        assertSame(BuiltinRegistries1192.vanillaValue(Registries.BIOME, vanilla("snowy_plains")), Holders.renamed);
    }

    @Test
    void since1193TheGamesBiomesWereNotInForgesRegistry() throws Exception {
        for (String source : List.of("1.19.3", "1.19.4", "1.20.1")) assertFalse(fill("later", "minecraft:worldgen/biome", vanilla("plains"), source), source);
        assertNull(Holders.later);
        assertTrue(ObjectHolders1201.biomesInRegistry("1.19.2"));
        assertTrue(ObjectHolders1201.biomesInRegistry(""), "the layer's own code");
    }

    @Test
    void paintingsAreTheGamesAndTheMods() throws Exception {
        assertTrue(fill("kebab", "", vanilla("kebab"), "1.16.5"));
        assertEquals(1, Holders.kebab.width());
        assertEquals(vanilla("kebab"), RegistryNames1182.getRegistryName(Holders.kebab), "what the mod asks the field for");
        var painting = new PaintingVariant(2, 1, id("sunset"));
        assertTrue(BuiltinRegistries1192.registerData(Registries.PAINTING_VARIANT, id("sunset"), painting));
        assertTrue(fill("ownPainting", "minecraft:painting_variant", id("sunset"), "1.19.2"));
        assertSame(painting, Holders.ownPainting);
        assertEquals(id("sunset"), RegistryNames1182.getRegistryName(painting));
        assertNull(RegistryNames1182.getRegistryName(new PaintingVariant(5, 1, id("unregistered"))));
    }

    /** 1.19's register event and deferred registers keep a painting elsewhere than Forge 40's registry event. */
    @Test
    void aPaintingOfTheRegisterEventIsFilled() throws Exception {
        assertFalse(fill("eventPainting", "minecraft:painting_variant", id("dusk"), "1.19.2"));
        var painting = new PaintingVariant(2, 2, id("dusk"));
        org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.record(Registries.PAINTING_VARIANT, id("dusk"), () -> painting);
        assertTrue(fill("eventPainting", "minecraft:painting_variant", id("dusk"), "1.19.2"));
        assertSame(painting, Holders.eventPainting);
        assertEquals(id("dusk"), org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.registeredName(Registries.PAINTING_VARIANT, painting));
        org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.record(Registries.PAINTING_VARIANT, id("broken"), () -> {
            throw new IllegalStateException("the mod's own fault");
        });
        assertFalse(fill("failing", "minecraft:painting_variant", id("broken"), "1.19.2"));
    }

    @Test
    void surfaceBuildersAreTheGamesAndTheMods() throws Exception {
        assertTrue(fill("vanillaBuilder", "", vanilla("default"), "1.16.5"));
        assertSame(SurfaceBuilder1165.vanilla("default"), Holders.vanillaBuilder);
        assertEquals(vanilla("default"), RegistryNames1182.getRegistryName(Holders.vanillaBuilder));
        assertNull(RegistryNames1182.getRegistryName(new SurfaceBuilder1165((Object) "a mod's, never registered")));
        SurfaceBuilder1165 mine = SurfaceBuilder1165.vanilla("mountain");
        net.minecraft.core.Registry.register(SurfaceBuilders1165.own(), id("mine"), mine);
        assertTrue(fill("ownBuilder", "", id("mine"), "1.16.5"));
        assertSame(mine, Holders.ownBuilder);
    }

    /** Forge's {@code DataSerializerEntry}: an entity class asks the field for its serializer when it is first used. */
    @Test
    void anEntityDataSerializerIsFilled() throws Exception {
        EntityDataSerializer<Integer> own = EntityDataSerializer.forValueType(net.minecraft.network.codec.ByteBufCodecs.VAR_INT);
        assertFalse(fill("serializer", "", id("owner"), "1.17.1"), "not registered yet");
        MiscCompat.registerLate(NeoForgeRegistries.ENTITY_DATA_SERIALIZERS, id("owner"), own);
        assertTrue(fill("serializer", "", id("owner"), "1.17.1"));
        assertSame(own, Holders.serializer);
        assertFalse(fill("noSerializer", "", id("nothing"), "1.17.1"));
        assertNull(Holders.noSerializer);
    }

    /** Structures had a registry of their own from Forge 36 to 40, though their class is a feature's here. */
    @Test
    void aStructureIsFilledFromTheStructureTypes() throws Exception {
        var own = new StructureFeature1182<>(NoneFeatureConfiguration.CODEC, context -> java.util.Optional.empty());
        MiscCompat.registerLate(BuiltInRegistries.STRUCTURE_TYPE, id("temple"), own);
        assertTrue(fill("temple", "", id("temple"), "1.18.2"));
        assertSame(own, Holders.temple);
        assertFalse(fill("noStructure", "", id("nothing"), "1.18.2"));
        assertNull(Holders.noStructure);
    }

    /** Up to Forge 31 a structure was registered as a feature, and its holder was filled after the features' event. */
    @Test
    void aStructureFiledAsAFeatureIsFilledToo() throws Exception {
        StructureFeature1171<NoneFeatureConfiguration> own = new StructureFeature1171<>(NoneFeatureConfiguration.CODEC) {
            @Override
            public org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureStartFactory1171<NoneFeatureConfiguration> getStartFactory() {
                return null;
            }
        };
        MiscCompat.registerLate(BuiltInRegistries.FEATURE, id("well"), (Feature<?>) LegacyStructures1152.entry(Registries.FEATURE, own));
        assertTrue(fill("well", "", id("well"), "1.15.2"));
        assertSame(own, Holders.well);
        assertTrue(fill("wellAsFeature", "", id("well"), "1.15.2"));
        assertSame(own, Holders.wellAsFeature);
        assertTrue(fill("plainFeature", "", vanilla("tree"), "1.15.2"));
        assertSame(Feature.TREE, Holders.plainFeature);
    }
}
