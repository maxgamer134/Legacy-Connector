package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

/** Where 1.14 and 1.15 put a traveller between dimensions ({@code Entity.changeDimension}, {@code ServerPlayer.changeDimension} of Forge 28 and 31). */
class Travel1152Test {
    private static final ResourceKey<Level> MOD = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("example", "mining"));

    @Test
    void everyPairIsScaledButTheEndsOwn() {
        for (boolean player : new boolean[] {true, false}) {
            assertEquals(Travel1152.Place.SCALED, Travel1152.place(Level.OVERWORLD, Level.NETHER, player));
            assertEquals(Travel1152.Place.SCALED, Travel1152.place(Level.OVERWORLD, MOD, player));
            assertEquals(Travel1152.Place.SCALED, Travel1152.place(MOD, Level.OVERWORLD, player));
            assertEquals(Travel1152.Place.END_ENTRANCE, Travel1152.place(Level.OVERWORLD, Level.END, player));
        }
        assertEquals(Travel1152.Place.SCALED, Travel1152.place(MOD, Level.END, true));
        assertEquals(Travel1152.Place.END_ENTRANCE, Travel1152.place(MOD, Level.END, false));
        assertEquals(Travel1152.Place.SCALED, Travel1152.place(Level.END, Level.OVERWORLD, true));
        assertEquals(Travel1152.Place.WORLD_SPAWN, Travel1152.place(Level.END, Level.OVERWORLD, false));
    }

    @Test
    void coordinatesAreScaledInsideTheBorder() {
        double edge = 29999984.0;
        assertEquals(100.0, Travel1152.scaled(800.0, 1.0 / 8.0, -edge, edge));
        assertEquals(-800.0, Travel1152.scaled(-100.0, 8.0, -edge, edge));
        assertEquals(84.0, Travel1152.scaled(500.0, 1.0, -100.0, 100.0)); // 16 blocks inside a small border
        assertEquals(29999872.0, Travel1152.scaled(2.0e7, 8.0, -edge, edge));
    }
}
