package org.kylebeep.legacyconnector.v1_17_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Misc1182;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182;

/** What an old mod reads in the text of a biome (a list of biomes in a book) and of a hand. */
class BiomeText1171Test {
    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Biome biome() {
        return new Biome.BiomeBuilder().hasPrecipitation(true).temperature(.8F).downfall(.4F)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(1).waterColor(1).waterFogColor(1).skyColor(1).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build();
    }

    @Test
    void aBiomesTextIsItsId() {
        Biome named = biome();
        RegistryNames1182.setRegistryName(named, ResourceLocation.fromNamespaceAndPath("sky", "shore"));
        assertEquals("sky:shore", Misc1171.biomeName(named));
    }

    @Test
    void aBiomeWithoutAnIdKeepsObjectsText() {
        Biome unnamed = biome();
        assertEquals(unnamed.toString(), Misc1171.biomeName(unnamed));
    }

    @Test
    void aHandsTextIsNotTheConstant() {
        assertEquals(HumanoidArm.LEFT.getCaption().getString(), Misc1182.armName(HumanoidArm.LEFT));
        assertEquals(false, "LEFT".equals(Misc1182.armName(HumanoidArm.LEFT)));
    }
}
