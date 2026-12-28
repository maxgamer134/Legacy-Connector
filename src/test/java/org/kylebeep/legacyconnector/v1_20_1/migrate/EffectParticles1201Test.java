package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.particles.SimpleParticleType;
import net.neoforged.bus.api.BusBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182;

/** The effect swirls of 1.20.1, whose speeds are their colour: two simple types of the layer. */
class EffectParticles1201Test {
    @BeforeAll
    static void bootstrap() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void theTypesOfTheLayer() {
        EffectParticles1201.register(BusBuilder.builder().build());
        SimpleParticleType effect = EffectParticles1201.entityEffect(), ambient = EffectParticles1201.ambientEntityEffect();
        assertSame(effect, EffectParticles1201.entityEffect(), "every read answers the same instance");
        assertNotSame(effect, ambient);
        assertNotSame(ambient, EffectParticles1201.ambientEntityEffect1165());
        assertEquals("minecraft:ambient_entity_effect", RegistryNames1182.getRegistryName(EffectParticles1201.ambientEntityEffect1165()).toString());
        assertEquals("minecraft:entity_effect", RegistryNames1182.getRegistryName(effect).toString());
        assertEquals("minecraft:ambient_entity_effect", RegistryNames1182.getRegistryName(ambient).toString());
        assertFalse(effect.getOverrideLimiter() || ambient.getOverrideLimiter());
    }

    /** A mod that constructs before the registry event asks Forge's registry for the names (Forge 47: {@code getKey}, never null for a particle of the game). */
    @Test
    void theirOldNamesInForgesRegistry() {
        EffectParticles1201.register(BusBuilder.builder().build());
        var registry = legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.PARTICLE_TYPES;
        var effect = EffectParticles1201.entityEffect();
        var ambient = EffectParticles1201.ambientEntityEffect();
        var entityName = net.minecraft.resources.Identifier.withDefaultNamespace("entity_effect");
        var ambientName = net.minecraft.resources.Identifier.withDefaultNamespace("ambient_entity_effect");
        assertEquals(entityName, registry.getKey(effect));
        assertEquals(ambientName, registry.getKey(ambient));
        assertEquals(ambientName, registry.getKey(EffectParticles1201.ambientEntityEffect1165()));
        assertEquals(entityName, registry.getResourceKey(effect).orElseThrow().identifier());
        assertSame(effect, registry.getValue(entityName));
        assertSame(ambient, registry.getValue(ambientName));
        assertTrue(registry.containsKey(entityName) && registry.containsKey(ambientName) && registry.containsValue(effect));
        var witch = net.minecraft.core.particles.ParticleTypes.WITCH;
        assertEquals("minecraft:witch", registry.getKey(witch).toString());
        assertSame(witch, registry.getValue(registry.getKey(witch)));
    }

    /** The same for the barrier of mods up to 1.17.1, which keeps the name the layer gave it. */
    @Test
    void theBarriersNameInForgesRegistry() {
        EffectParticles1201.register(BusBuilder.builder().build());
        org.kylebeep.legacyconnector.v1_17_1.world.BarrierParticle1171.register(BusBuilder.builder().build());
        var barrier = org.kylebeep.legacyconnector.v1_17_1.world.BarrierParticle1171.barrier();
        var registry = legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.PARTICLE_TYPES;
        assertEquals("legacyconnector:barrier", registry.getKey(barrier).toString());
        assertEquals("minecraft:smoke", registry.getKey(net.minecraft.core.particles.ParticleTypes.SMOKE).toString());
    }

    /**
     * Every question about a name, through Forge's registry and through the game's (a mod's call goes to the helper its row names), gives 1.20.1's answer both
     * before the registry event and after the layer registered the types under its own names.
     */
    @Test
    void theOldNamesBeforeAndAfterRegistration() throws Exception {
        var bus = BusBuilder.builder().build();
        EffectParticles1201.register(bus);
        bus.start();
        var game = (net.minecraft.core.MappedRegistry<net.minecraft.core.particles.ParticleType<?>>) net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE;
        assertFalse(game.containsValue(EffectParticles1201.entityEffect()), "not registered yet");
        everyLookup();
        var event = net.neoforged.neoforge.registries.RegisterEvent.class.getDeclaredConstructor(net.minecraft.resources.ResourceKey.class, net.minecraft.core.Registry.class);
        event.setAccessible(true);
        boolean frozen = game.frozen;
        game.unfreeze();
        try {
            bus.post(event.newInstance(net.minecraft.core.registries.Registries.PARTICLE_TYPE, game));
        } finally {
            if (frozen) game.freeze();
        }
        assertEquals("legacyconnector:entity_effect", game.getKey(EffectParticles1201.entityEffect()).toString(), "saved and sent under the layer's name");
        everyLookup();
        var forge = legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.PARTICLE_TYPES;
        var name = net.minecraft.resources.Identifier.withDefaultNamespace("entity_effect");
        assertSame(EffectParticles1201.entityEffect(), forge.getHolder(name).orElseThrow().value());
        assertSame(EffectParticles1201.entityEffect(), forge.getHolder(EffectParticles1201.entityEffect()).orElseThrow().value());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void everyLookup() {
        var forge = legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.PARTICLE_TYPES;
        net.minecraft.core.Registry game = net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE;
        var types = new SimpleParticleType[] {EffectParticles1201.entityEffect(), EffectParticles1201.ambientEntityEffect()};
        var names = new String[] {"entity_effect", "ambient_entity_effect"};
        for (int i = 0; i < 2; i++) {
            SimpleParticleType type = types[i];
            var name = net.minecraft.resources.Identifier.withDefaultNamespace(names[i]);
            var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.PARTICLE_TYPE, name);
            assertEquals(name, RegistryNames1182.getRegistryName(type));
            assertEquals(name, forge.getKey(type));
            assertEquals(key, forge.getResourceKey(type).orElseThrow());
            assertSame(type, forge.getValue(name));
            assertTrue(forge.containsKey(name) && forge.containsValue(type));
            assertEquals(1, forge.getKeys().stream().filter(name::equals).count());
            assertEquals(1, forge.getValues().stream().filter(v -> name.equals(forge.getKey(v))).count(), "listed once");
            assertTrue(forge.getEntries().stream().anyMatch(e -> e.getKey().equals(key) && e.getValue() == type));
            assertSame(type, forge.getCodec().parse(com.mojang.serialization.JsonOps.INSTANCE, new com.google.gson.JsonPrimitive(name.toString())).getOrThrow());

            assertEquals(name, EffectParticles1201.registryKey(game, type));
            assertEquals(key, EffectParticles1201.registryResourceKey(game, type).orElseThrow());
            assertSame(type, EffectParticles1201.registryGetOptional(game, name).orElseThrow());
            assertSame(type, HolderCompat.registryGet(game, name));
            assertSame(type, HolderCompat.registryGet(game, key));
            assertSame(type, HolderCompat.registryGetOptional(game, key).orElseThrow());
            assertTrue(HolderCompat.registryContainsKey(game, name));
            // up to 1.18.2 the same calls take the older stages' helpers
            assertEquals(name, org.kylebeep.legacyconnector.v1_18_2.world.structure.Structures1182.registryKey(game, type));
            assertEquals(key, org.kylebeep.legacyconnector.v1_18_2.world.structure.Structures1182.registryResourceKey(game, type).orElseThrow());
            assertSame(type, org.kylebeep.legacyconnector.v1_16_5.world.BiomeNames1165.getOptional(game, name).orElseThrow());
            assertSame(type, org.kylebeep.legacyconnector.v1_16_5.world.BiomeNames1165.get(game, name));
            assertTrue(org.kylebeep.legacyconnector.v1_16_5.world.BiomeNames1165.containsKey(game, name));
        }
        // no name of the layer's own is seen, and no value without a name
        for (var value : forge.getValues()) assertTrue(forge.getKey(value) != null, () -> "no name: " + value);
        assertFalse(forge.getKeys().stream().anyMatch(n -> n.getNamespace().equals("legacyconnector") && n.getPath().contains("effect")));
        // other types and other registries answer as ever
        var witch = net.minecraft.core.particles.ParticleTypes.WITCH;
        assertEquals("minecraft:witch", EffectParticles1201.registryKey(game, witch).toString());
        assertSame(witch, HolderCompat.registryGet(game, net.minecraft.resources.Identifier.withDefaultNamespace("witch")));
        assertTrue(EffectParticles1201.registryGetOptional((net.minecraft.core.Registry) net.minecraft.core.registries.BuiltInRegistries.FLUID,
                net.minecraft.resources.Identifier.withDefaultNamespace("entity_effect")).isEmpty());
    }

    /** Each has the sprites of the game's own effect. */
    @Test
    void theSprites() throws Exception {
        for (String name : new String[] {"entity_effect", "ambient_entity_effect", "ambient_entity_effect_1165"}) {
            try (var in = getClass().getResourceAsStream("/assets/legacyconnector/particles/" + name + ".json")) {
                var textures = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("textures");
                assertEquals(8, textures.size(), name);
                for (int i = 0; i < 8; i++) assertEquals("minecraft:effect_" + (7 - i), textures.get(i).getAsString(), name);
            }
        }
    }
}
