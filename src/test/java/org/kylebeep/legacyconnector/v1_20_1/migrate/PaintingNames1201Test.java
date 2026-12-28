package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.painting.PaintingVariant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * Paintings are data in 1.21.1, but a mod asks the registry for the name of the one it registered during its setup, before any world: IC2 Classic writes its
 * tags from these names and lost the rest of its setup to a null.
 */
class PaintingNames1201Test {
    private static final Identifier KEBAB = Identifier.withDefaultNamespace("kebab");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theHandleKnowsWhatTheModRegistered() {
        ForgeRegistryWrapper<PaintingVariant> registry = new ForgeRegistryWrapper<>(Registries.PAINTING_VARIANT);
        Identifier bio = Identifier.parse("paintingnames:hazard_bio"), trip = Identifier.parse("paintingnames:hazard_trip");
        PaintingVariant first = RoundCompat.newPaintingVariant(16, 16), second = RoundCompat.newPaintingVariant(16, 16);
        registry.register(bio, first);
        DataDrivenEntries1201.record(Registries.PAINTING_VARIANT, trip, () -> second);
        assertEquals(bio, registry.getKey(first));
        assertEquals(trip, registry.getKey(second));
        assertEquals(trip, registry.getResourceKey(second).orElseThrow().identifier());
        assertTrue(registry.containsValue(first));
        assertTrue(registry.containsKey(bio) && registry.containsKey(trip));
        assertSame(first, registry.getValue(bio));
        assertSame(second, registry.getValue(trip));
    }

    @Test
    void theGamesOwnAndTheDefault() {
        ForgeRegistryWrapper<PaintingVariant> registry = new ForgeRegistryWrapper<>(Registries.PAINTING_VARIANT);
        Identifier none = Identifier.parse("paintingnames:none"), wither = Identifier.withDefaultNamespace("wither");
        assertEquals(wither, registry.getKey(registry.getValue(wither)));
        assertFalse(registry.containsKey(none));
        assertNull(registry.getRaw(none));
        assertEquals(KEBAB, registry.getKey(registry.getValue(none)));
        assertEquals(KEBAB, registry.getKey(RoundCompat.newPaintingVariant(48, 48)));
        assertEquals(KEBAB, registry.getDefaultKey());
    }

    @Test
    @SuppressWarnings("unchecked")
    void theOldFieldAnswersTheSame() {
        Identifier id = Identifier.parse("paintingnames:by_field");
        PaintingVariant own = RoundCompat.newPaintingVariant(32, 32);
        Registry<PaintingVariant> field = (Registry<PaintingVariant>) RoundCompat.paintingVariants();
        MiscCompat.registerLate(field, id, own);
        assertEquals(id, field.getKey(own));
        assertEquals(id, field.getResourceKey(own).orElseThrow().identifier());
        assertEquals(KEBAB, field.getKey(RoundCompat.newPaintingVariant(48, 48)));
    }
}
