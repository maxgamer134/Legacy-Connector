package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Lifecycle;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * A legacy {@code Registry.register(BIOME_SOURCE / CHUNK_GENERATOR, id, Codec)} (rewritten to registerLate) stores the map codec 1.21.1's dispatch
 * casts to, as the DeferredRegister path does (ATM7: Twilight Forest's and Allthemodium's dimensions failed "MapCodecCodec cannot be cast to MapCodec").
 */
class RegisterLateMapCodec1201Test {
    record Thing(int size) {}

    private static final Codec<Thing> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("size").forGetter(Thing::size)).apply(i, Thing::new));

    @BeforeAll
    static void bootstrap() throws Exception {
        Worldgen1192Test.bootstrap();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aCodecIntoAMapCodecRegistryIsStoredAsItsMapCodec() {
        MappedRegistry registry = new MappedRegistry(Registries.BIOME_SOURCE, Lifecycle.stable());
        Identifier id = Identifier.parse("legacytest:source");
        Object returned = MiscCompat.registerLate(registry, id, (Object) CODEC);
        assertSame(CODEC, returned);
        assertInstanceOf(MapCodec.class, registry.getValue(id));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void otherRegistriesKeepTheValue() {
        MappedRegistry registry = new MappedRegistry(ResourceKey.createRegistryKey(Identifier.parse("legacytest:codecs")), Lifecycle.stable());
        Identifier id = Identifier.parse("legacytest:plain");
        MiscCompat.registerLate(registry, id, (Object) CODEC);
        assertSame(CODEC, registry.getValue(id));
    }
}
