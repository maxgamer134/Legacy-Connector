package org.kylebeep.legacyconnector.compat.forestry;

import legacyconnector.v1_7_10.forestry.api.core.EnumHumidity;
import legacyconnector.v1_7_10.forestry.api.core.EnumTemperature;
import legacyconnector.v1_7_10.forestry.api.core.IClimateProvider;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;

/** The climate of a place, as Forestry 4.2's own conditions read it from the biome there. No Forestry CE class is named here. */
public record PlaceClimate(BiomeGenBase biome, EnumTemperature temperature, EnumHumidity humidity) implements IClimateProvider {
    public static IClimateProvider of(World world, int x, int y, int z) {
        BiomeGenBase biome = world.getBiomeGenForCoords(x, z);
        return new PlaceClimate(biome, EnumTemperature.getFromBiome(biome, x, y, z), EnumHumidity.getFromValue(biome.rainfall));
    }

    @Override public BiomeGenBase getBiome() { return biome; }
    @Override public EnumTemperature getTemperature() { return temperature; }
    @Override public EnumHumidity getHumidity() { return humidity; }
}
