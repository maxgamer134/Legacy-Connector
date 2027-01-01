package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProviderHell;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManagerHell;
import legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Burnt1122;
import testmod1710.Broken1710;
import testmod1710.Burnt1710;

/** A mod that registers its own world provider under -1 has the Nether, as 0 and 1; one that brings a generator makes its land. */
class ReplacedNetherTest {
    private static legacyconnector.v1_12_2.net.minecraft.world.DimensionType land1122;
    private static legacyconnector.v1_12_2.net.minecraft.world.DimensionType fog1122;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        land1122 = legacyconnector.v1_12_2.net.minecraft.world.DimensionType.register("burnt_land_test", "_land", -1, Burnt1122.Land.class, false);
        fog1122 = legacyconnector.v1_12_2.net.minecraft.world.DimensionType.register("burnt_fog_test", "_fog", -1, Burnt1122.Fog.class, false);
    }

    @AfterEach
    void theGamesAgain() {
        swap(WorldProviderHell.class);
        swap1122(legacyconnector.v1_12_2.net.minecraft.world.DimensionType.NETHER);
    }

    private static void swap(Class<?> provider) {
        DimensionManager.unregisterProviderType(-1);
        DimensionManager.registerProviderType(-1, provider, false);
    }

    private static void swap1122(legacyconnector.v1_12_2.net.minecraft.world.DimensionType type) {
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.unregisterDimension(-1);
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.registerDimension(-1, type);
    }

    private static WorldProvider made() throws Exception {
        ServerLevel level = Allocated.of(ServerLevel.class);
        Allocated.set(level, Level.class, "dimension", Level.NETHER);
        return LegacyDimensions.newProvider(level);
    }

    private static RegistryAccess registries() {
        return new RegistryAccess.ImmutableRegistryAccess(List.of(new MappedRegistry<>(Registries.BIOME, Lifecycle.stable())));
    }

    @Test
    void theGamesOwnIsNoReplacement() {
        assertNull(ReplacedNether.provider());
        assertNull(ReplacedNether.terrainProvider());
        assertNull(ReplacedNether.generator(null, null), "the generator given");
        assertNull(org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.replacedNether());
        assertNull(org.kylebeep.legacyconnector.v1_12_2.dimension.SwitchGenerator1122.forNether(null, null));
    }

    @Test
    void theNethersWorldHasTheModsProvider() throws Exception {
        swap(Burnt1710.Land.class);
        assertSame(Burnt1710.Land.class, DimensionManager.createProviderFor(-1).getClass());
        var provider = made();
        assertSame(Burnt1710.Land.class, provider.getClass());
        assertEquals(-1, provider.dimensionId);
    }

    @Test
    void itsGeneratorMakesTheLand() {
        swap(Burnt1710.Land.class);
        assertSame(Burnt1710.Land.class, ReplacedNether.terrainProvider());
        var generator = assertInstanceOf(LegacyChunkGenerator.class, ReplacedNether.generator(null, registries()));
        assertEquals(-1, generator.legacyDimension());
        assertInstanceOf(LegacyBiomeSource.class, generator.getBiomeSource());
        assertNull(generator.modernTerrain().terrain(), "the mode for mod dimensions");
        assertSame(generator, ReplacedNether.generator(generator, null), "a legacy generator stays");
        assertSame(Level.NETHER, LegacyDimensions.generatedKey(-1));
        assertSame(Level.OVERWORLD, LegacyDimensions.generatedKey(0));
        assertSame(Level.END, LegacyDimensions.generatedKey(1));
    }

    /** The game's Nether has several biomes; the old class names one, which is right for a mod's land only. */
    @Test
    void aProviderWithoutAGeneratorKeepsTheGamesLandAndBiomes() throws Exception {
        swap(Burnt1710.Name.class);
        assertNull(ReplacedNether.terrainProvider());
        assertNull(ReplacedNether.generator(null, null), "the generator given");
        var name = made();
        assertSame(Burnt1710.Name.class, name.getClass());
        name.registerWorld(new Broken1710.Yard());
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager.WorldView.class, name.worldChunkMgr);
        swap(Burnt1710.Land.class);
        var land = made();
        land.registerWorld(new Broken1710.Yard());
        assertInstanceOf(WorldChunkManagerHell.class, land.worldChunkMgr);
    }

    /** The same class for a dimension of the mod's own is not the Nether. */
    @Test
    void anotherDimensionOfThatClassHasItsBiome() {
        swap(Burnt1710.Name.class);
        var own = new Burnt1710.Name();
        own.setDimension(42);
        own.registerWorld(new Broken1710.Yard());
        assertInstanceOf(WorldChunkManagerHell.class, own.worldChunkMgr);
    }

    @Test
    void of1122() {
        swap1122(land1122);
        assertSame(Burnt1122.Land.class, org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.replacedNether());
        var generator = org.kylebeep.legacyconnector.v1_12_2.dimension.SwitchGenerator1122.forNether(null, registries());
        assertInstanceOf(org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122.class, generator);
        var provider = legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.createProviderFor(-1);
        ((legacyconnector.v1_12_2.net.minecraft.world.WorldProviderHell) provider).init();
        assertInstanceOf(legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProviderSingle.class, provider.getBiomeProvider(),
                "its own: the world would ask it back");
    }

    /** Two mods, one of each version, that both make the Nether's land: the 1.12.2 one does, so the world is asked for its biomes, not the other mod. */
    @Test
    void ofBothVersionsTheNewerMakesTheLand() throws Exception {
        swap(Burnt1710.Land.class);
        swap1122(land1122);
        assertNull(ReplacedNether.terrainProvider());
        assertSame(Burnt1710.Land.class, ReplacedNether.provider(), "the old world still has its mod's provider");
        var generator = ReplacedNether.generator(org.kylebeep.legacyconnector.v1_12_2.dimension.SwitchGenerator1122.forNether(null, registries()), registries());
        assertInstanceOf(org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122.class, generator);
        var land = made();
        land.registerWorld(new Broken1710.Yard());
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager.WorldView.class, land.worldChunkMgr);
        swap1122(fog1122);
        assertSame(Burnt1710.Land.class, ReplacedNether.terrainProvider(), "a 1.12.2 provider without a generator makes no land");
    }

    @Test
    void of1122WithoutAGenerator() {
        swap1122(fog1122);
        assertSame(Burnt1122.Fog.class, org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.replacedNether());
        assertNull(org.kylebeep.legacyconnector.v1_12_2.dimension.SwitchGenerator1122.forNether(null, null), "the generator given");
        var provider = legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.createProviderFor(-1);
        ((legacyconnector.v1_12_2.net.minecraft.world.WorldProviderHell) provider).init();
        assertFalse(provider.getBiomeProvider() instanceof legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProviderSingle, "the biomes of the world");
    }
}
