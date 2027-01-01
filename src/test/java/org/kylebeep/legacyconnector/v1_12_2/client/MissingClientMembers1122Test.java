package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Fields of 1.12.2's client that mods read or replace by their name, with the values the game gave them. */
class MissingClientMembers1122Test {
    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        // the client class asks for the game folder
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
    }

    private static Object field(Class<?> owner, Object of, String name) throws Exception {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(of);
    }

    /** EntityRenderer's constructor: -dz / distance and dx / distance for each of 32 by 32 columns, the viewer's own without a direction. */
    @Test
    void theRainTablesAreThoseOfTheConstructor() throws Exception {
        EntityRenderer renderer = new EntityRenderer(null, null);
        float[] x = (float[]) field(EntityRenderer.class, renderer, "rainXCoords");
        float[] y = (float[]) field(EntityRenderer.class, renderer, "rainYCoords");
        assertEquals(1024, x.length);
        assertEquals(0F, x[16 << 5 | 17], 0F);
        assertEquals(1F, y[16 << 5 | 17], 0F);
        assertEquals(-1F, x[17 << 5 | 16], 0F);
        assertEquals(0F, y[17 << 5 | 16], 0F);
        assertEquals(0.70710677F, x[0], 1.0E-6F);
        assertEquals(-0.70710677F, y[0], 1.0E-6F);
        assertTrue(Float.isNaN(x[16 << 5 | 16]) && Float.isNaN(y[16 << 5 | 16]));
        assertNotNull(field(EntityRenderer.class, renderer, "random"));
    }

    /** A mod puts its own music in by the field's 1.12.2 name. */
    @Test
    void theMusicTickerIsReplacedByName() throws Exception {
        Minecraft mc = Allocated.of(Minecraft.class);
        class Own extends MusicTicker {
            Own() {
                super(null);
            }
        }
        MusicTicker own = new Own();
        var field = Minecraft.class.getDeclaredField("musicTicker");
        field.setAccessible(true);
        field.set(mc, own);
        assertSame(own, mc.getMusicTicker());
        assertSame(own, mc.mcc$replacedMusicTicker());
    }
}
