package legacyconnector.v1_6_4.facade.net.minecraft.world;

import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import org.kylebeep.legacyconnector.v1_6_4.bridge.TypeBiomes;

/** Facade of the 1.7.10 shim's {@code WorldType} for 1.6.4 mods. See {@code Hierarchy.facadeOf}. Never instantiated. */
public final class WorldType {
    private WorldType() {}

    /** Forge's {@code WorldType.base11Biomes} (1.4 to 1.6.4): the overworld biomes of Minecraft 1.1, which mods hand to {@code addSpawn}. */
    public static BiomeGenBase[] mcc$get$base11Biomes() {
        return TypeBiomes.BASE_11;
    }

    /** Forge's {@code WorldType.base12Biomes} (1.4 to 1.6.4): the overworld biomes since 1.2, with the jungle. */
    public static BiomeGenBase[] mcc$get$base12Biomes() {
        return TypeBiomes.BASE_12;
    }

    /** {@code biomesForWorldType = biomes}: mod world types assign the biomes their generator draws from. */
    public static void mcc$set$biomesForWorldType(legacyconnector.v1_7_10.net.minecraft.world.WorldType self, BiomeGenBase[] biomes) {
        TypeBiomes.set(self, biomes);
    }

    /** {@code biomesForWorldType}: the biomes the land layers of this type draw from. */
    public static BiomeGenBase[] mcc$get$biomesForWorldType(legacyconnector.v1_7_10.net.minecraft.world.WorldType self) {
        return TypeBiomes.of(self);
    }

    /** Forge 1.6.4's getter of {@code biomesForWorldType}. */
    public static BiomeGenBase[] getBiomesForWorldType(legacyconnector.v1_7_10.net.minecraft.world.WorldType self) {
        return TypeBiomes.of(self);
    }
}
