package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.init.Biomes;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;

/** A core mod's hook at the end of Biome.getTemperature answers the mods that call it, not only the modern game. */
public class BiomeTemperature1122Test {
    public static float warmer(float own, Biome biome, BlockPos pos) {
        return own + pos.getY();
    }

    @Test
    void aModsCallGetsTheHooksAnswer() throws Exception {
        GameForTests.boot();
        var field = CoremodAsked1122.Method.class.getDeclaredField("changed");
        field.setAccessible(true);
        var site = (CoremodSites.Site) field.get(CoremodAsked1122.TEMPERATURE);
        var pos = new BlockPos(5, 60, 5);
        float own = Biomes.PLAINS.getTemperature(pos);
        assertEquals(Biomes.PLAINS.getDefaultTemperature(), own);
        String biome = Biome.class.getName().replace('.', '/'), at = BlockPos.class.getName().replace('.', '/');
        ChangedSlotHook1122Test.with(BiomeTemperature1122Test.class, site, "warmer", "(FL" + biome + ";L" + at + ";)F",
                new Class<?>[] {float.class, Biome.class, BlockPos.class}, float.class, () -> assertEquals(own + 60, Biomes.PLAINS.getTemperature(pos)));
        assertEquals(own, Biomes.PLAINS.getTemperature(pos));
    }
}
