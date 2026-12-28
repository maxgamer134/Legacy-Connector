package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.19.2's {@code BuiltinRegistries.REGISTRY} also answers registries that left the static registry of registries (a library looks a registry up in
 * {@code Registry.REGISTRY}, then there), and {@code SoundEvents.GOAT_HORN_SOUND_VARIANTS} reads as sound events.
 */
class RootRegistry1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void rootFindsTheEnchantmentRegistryBeforeAWorld() {
        Registry<?> root = BuiltinRegistries1192.registry("REGISTRY");
        Identifier enchantment = Registries.ENCHANTMENT.identifier();
        assertFalse(BuiltInRegistries.REGISTRY.containsKey(enchantment), "enchantments are data driven in 1.21.1");
        assertTrue(root.containsKey(enchantment));
        Object found = root.getValue(enchantment);
        assertNotNull(found);
        assertSame(org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat.enchantmentRegistry(), found);
        assertTrue(root.getOptional(enchantment).isPresent());
    }

    @Test
    void rootAnswersWorldgenStandInsAndStaticRegistries() {
        Registry<?> root = BuiltinRegistries1192.registry("REGISTRY");
        Object biome = root.getValue(Registries.BIOME.identifier());
        assertSame(BuiltinRegistries1192.registry("BIOME"), biome);
        assertSame(BuiltInRegistries.BLOCK, root.getValue(Registries.BLOCK.identifier()));
        assertFalse(root.containsKey(Identifier.fromNamespaceAndPath("mod", "no_such_registry")));
        assertSame(root, BuiltinRegistries1192.registry("REGISTRY"));
    }

    @Test
    void rootFindsEveryDataDrivenRegistry() {
        Registry<?> root = BuiltinRegistries1192.registry("REGISTRY");
        // the registries that left the static registry of registries (all data driven in 1.21.1); the layer's own views where a field has one
        List<net.minecraft.resources.ResourceKey<? extends Registry<?>>> moved = List.of(Registries.ENCHANTMENT, Registries.PAINTING_VARIANT,
                Registries.BANNER_PATTERN, Registries.JUKEBOX_SONG, Registries.DAMAGE_TYPE, Registries.TRIM_MATERIAL, Registries.TRIM_PATTERN,
                Registries.WOLF_VARIANT, Registries.CHAT_TYPE, Registries.DIMENSION_TYPE, Registries.BIOME, Registries.CONFIGURED_FEATURE,
                Registries.PLACED_FEATURE, Registries.STRUCTURE, Registries.LEVEL_STEM);
        for (var key : moved) {
            Identifier id = key.identifier();
            assertFalse(BuiltInRegistries.REGISTRY.containsKey(id), id + " is not static");
            assertTrue(root.containsKey(id), id.toString());
            Object found = root.getValue(id);
            assertNotNull(found, id.toString());
            assertEquals(key, ((Registry<?>) found).key(), id.toString());
        }
        // the painting variant view is made fresh on each read (the field read too): the same kind of view
        assertEquals(org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.paintingVariants().toString(), root.getValue(Registries.PAINTING_VARIANT.identifier()).toString());
        assertSame(org.kylebeep.legacyconnector.v1_20_1.migrate.Round4Compat.bannerPatternRegistry(), root.getValue(Registries.BANNER_PATTERN.identifier()));
        // and every registry 1.21.1 loads from data packs
        for (var list : List.of(net.minecraft.resources.RegistryDataLoader.WORLDGEN_REGISTRIES, net.minecraft.resources.RegistryDataLoader.DIMENSION_REGISTRIES)) {
            for (var data : list) assertTrue(root.containsKey(data.key().identifier()), data.key().identifier().toString());
        }
        // instruments are still static in 1.21.1
        assertSame(BuiltInRegistries.INSTRUMENT, root.getValue(Registries.INSTRUMENT.identifier()));
    }

    @Test
    void goatHornSoundsAreTheSoundEvents() {
        List<SoundEvent> sounds = ProbeGaps1192.goatHornSounds();
        assertEquals(SoundEvents.GOAT_HORN_SOUND_VARIANTS.size(), sounds.size());
        for (int i = 0; i < sounds.size(); i++) assertSame(SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(i).value(), sounds.get(i));
    }
}
