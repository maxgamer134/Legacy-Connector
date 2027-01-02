package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.level.biome.Biome;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.world.SurfaceBuilders1165;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;

/** What Forge put into a mod's {@code @ObjectHolder} fields of biomes, paintings and surface builders, whose registries 1.21.1 lacks or fills from data. */
class ObjectHolderFill1201Test {
    /** The fields of a mod's holder class. */
    static class Holders {
        public static Biome marsh, unknown, mountains, plains, renamed, later, laterOwn;
        public static PaintingVariant kebab, noPainting, ownPainting, eventPainting, failing;
        public static SurfaceBuilder1165 vanillaBuilder, ownBuilder, noBuilder;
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

    /** {@code @ObjectHolder("mod:name") static final DataSerializerEntry}: no registry named, the field's type picks it. */
    @Test
    void aDataSerializerEntryHolderHasItsRegistry() {
        assertSame(net.neoforged.neoforge.registries.NeoForgeRegistries.ENTITY_DATA_SERIALIZERS,
                ObjectHolders1201.registryForType(net.minecraft.network.syncher.EntityDataSerializer.class));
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
}
