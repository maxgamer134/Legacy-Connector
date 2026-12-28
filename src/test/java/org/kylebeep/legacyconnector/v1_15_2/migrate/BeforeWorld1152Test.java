package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.world.BiomeNames1165;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CritCompat;

/** What 1.14 and 1.15 mods hand the game before a world: configurations written as data, advancement triggers read with the plain Gson context. */
class BeforeWorld1152Test {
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
    }

    /** A mod's configuration of 1.15: it writes itself. */
    public record Rooms(int count) implements FeatureConfiguration {
        public <T> Dynamic<T> serialize(DynamicOps<T> ops) {
            return new Dynamic<>(ops, ops.createMap(Map.of(ops.createString("rooms"), ops.createInt(count))));
        }

        static Rooms read(Dynamic<?> data) {
            return new Rooms(data.get("rooms").asInt(0));
        }
    }

    public record Mute(int count) implements FeatureConfiguration {}

    @SuppressWarnings("unchecked")
    private static Codec<Object> codec(Function<Dynamic<?>, ?> reader) {
        return (Codec<Object>) Worldgen1152.codec(reader);
    }

    @Test
    void aConfigurationIsWrittenAndReadBack() {
        Codec<Object> own = codec(Rooms::read);
        var json = own.encodeStart(JsonOps.INSTANCE, new Rooms(7)).getOrThrow();
        assertEquals(JsonParser.parseString("{\"rooms\":7}"), json);
        assertEquals(new Rooms(7), own.parse(JsonOps.INSTANCE, json).getOrThrow());
        // in a structure's file the configuration is a field
        Codec<Object> field = own.fieldOf("config").codec();
        assertEquals(new Rooms(3), field.parse(JsonOps.INSTANCE, field.encodeStart(JsonOps.INSTANCE, new Rooms(3)).getOrThrow()).getOrThrow());

        Codec<Object> none = codec(Worldgen1152::noneConfiguration).fieldOf("config").codec();
        var written = none.encodeStart(JsonOps.INSTANCE, NoneFeatureConfiguration.INSTANCE).getOrThrow();
        assertSame(NoneFeatureConfiguration.INSTANCE, none.parse(JsonOps.INSTANCE, written).getOrThrow());

        Codec<Object> chance = codec(Worldgen1152::probabilityConfiguration);
        var half = chance.parse(JsonOps.INSTANCE, chance.encodeStart(JsonOps.INSTANCE, new ProbabilityFeatureConfiguration(0.5F)).getOrThrow()).getOrThrow();
        assertEquals(0.5F, ((ProbabilityFeatureConfiguration) half).probability);

        assertTrue(codec(d -> new Mute(0)).encodeStart(JsonOps.INSTANCE, new Mute(1)).isError(), "one that has neither way is still told");
    }

    public static class Trigger115 {
        Object given;

        public Identifier getId() {
            return Identifier.parse("examplemod:thrown");
        }

        public String createInstance(JsonObject json, JsonDeserializationContext context) {
            given = context.deserialize(json.get("count"), Integer.class);
            return "read";
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void aTriggerOf115GetsThePlainContext() {
        Trigger115 trigger = new Trigger115();
        Object read = ((Codec<Object>) CritCompat.directCodec(trigger)).parse(JsonOps.INSTANCE, JsonParser.parseString("{\"count\":4}")).getOrThrow();
        assertEquals("read", read);
        assertEquals(4, trigger.given);
    }

    private static net.minecraft.world.level.biome.Biome biome() {
        return new net.minecraft.world.level.biome.Biome.BiomeBuilder().hasPrecipitation(false).temperature(0.5F)
                .downfall(0.5F).specialEffects(new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0)
                        .skyColor(0).build())
                .mobSpawnSettings(net.minecraft.world.level.biome.MobSpawnSettings.EMPTY)
                .generationSettings(net.minecraft.world.level.biome.BiomeGenerationSettings.EMPTY).build();
    }

    @Test
    void aBiomeRegisteredInCodeHasItsName() {
        net.minecraft.world.level.biome.Biome biome = biome();
        Identifier id = Identifier.parse("examplemod:bog");
        assertNull(RegistryNames1182.getRegistryName(biome));
        assertNull(BiomeNames1165.oldString1152(null), "a biome without a name has none, as null was on Forge");
        BuiltinRegistries1192.registerData(net.minecraft.core.registries.Registries.BIOME, id, biome);
        assertEquals(id, RegistryNames1182.getRegistryName(biome));
        assertEquals("examplemod:bog", BiomeNames1165.oldString1152(RegistryNames1182.getRegistryName(biome)));
    }

    /** Forge's numeric queries before a world: the number getID gives leads back to the biome (a 1.19.2 mod's client setup asks for its key that way). */
    @Test
    void aBiomeRegisteredInCodeIsFoundByItsNumber() {
        net.minecraft.world.level.biome.Biome biome = biome();
        Identifier id = Identifier.parse("examplemod:fen");
        BuiltinRegistries1192.registerData(net.minecraft.core.registries.Registries.BIOME, id, biome);
        var biomes = (legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry<net.minecraft.world.level.biome.Biome>)
                legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.BIOMES;
        int number = biomes.getID(biome);
        assertTrue(number >= 0);
        assertEquals(id, biomes.getKey(number));
        assertSame(biome, biomes.getValue(number));
        assertEquals("ResourceKey[minecraft:worldgen/biome / examplemod:fen]",
                "" + org.kylebeep.legacyconnector.v1_20_1.migrate.MemberGaps1201.registryKeyById(biomes, number));
        assertNull(biomes.getKey(-1));
    }

    @Test
    void theVersionsBefore116() {
        for (String v : List.of("1.15.2", "1.14.4", "1.13.2")) assertTrue(Forge1201Runtime.before1165(v), v);
        for (String v : List.of("1.16.5", "1.17.1", "1.20.1", "")) assertFalse(Forge1201Runtime.before1165(v), v);
    }
}
