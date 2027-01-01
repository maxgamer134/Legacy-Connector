package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.world.DimensionType;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProviderSingle;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProviderEnd;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManagerHell;
import legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AClientLevel;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122;
import org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects;
import testmod1122.Burnt1122;
import testmod1122.Cavern1122;
import testmod1122.Void1122;
import testmod1710.Broken1710;
import testmod1710.Void1710;

/** A mod that registers its own world provider under 1 has the End, whatever its provider changes; only one that brings a generator makes the land. */
class ReplacedEndTest {
    private static DimensionType land1122;
    private static DimensionType scale1122;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        land1122 = DimensionType.register("void_land_test", "_vland", 1, Void1122.Land.class, false);
        scale1122 = DimensionType.register("void_scale_test", "_vscale", 1, Void1122.Scale.class, false);
    }

    @AfterEach
    void theGamesAgain() {
        swap(WorldProviderEnd.class);
        swap1122(DimensionType.THE_END);
    }

    private static void swap(Class<?> provider) {
        DimensionManager.unregisterProviderType(1);
        DimensionManager.registerProviderType(1, provider, false);
    }

    private static void swap1122(DimensionType type) {
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.unregisterDimension(1);
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.registerDimension(1, type);
    }

    private static <L extends Level> L end(L level) throws ReflectiveOperationException {
        Allocated.set(level, Level.class, "dimension", Level.END);
        return level;
    }

    private static WorldProvider made() throws Exception {
        return LegacyDimensions.newProvider(end(Allocated.of(ServerLevel.class)));
    }

    private static boolean contributed() {
        var out = new LinkedHashMap<String, Supplier<byte[]>>();
        ReplacedEnd.contribute(out);
        return out.containsKey("data/minecraft/dimension/the_end.json");
    }

    @Test
    void theGamesOwnIsNoReplacement() throws Exception {
        assertNull(ReplacedEnd.provider());
        assertNull(ReplacedEnd.terrainProvider());
        assertNull(Dimensions1122.replacedEnd());
        assertFalse(LegacyDimensions.ofAMod(end(Allocated.of(ServerLevel.class))));
        assertFalse(Dimensions1122.ofAMod(end(Allocated.of(ServerLevel.class))));
        assertFalse(contributed());
    }

    @Test
    void aProviderWithoutAGeneratorIsTheEndsOverTheGamesLand() throws Exception {
        swap(Void1710.Name.class);
        assertNull(ReplacedEnd.terrainProvider());
        assertFalse(contributed(), "the End stays the game's");
        assertTrue(LegacyDimensions.ofAMod(end(Allocated.of(ServerLevel.class))));
        var name = made();
        assertSame(Void1710.Name.class, name.getClass());
        assertEquals("Void", name.getDimensionName());
        assertEquals(1, name.dimensionId);
        name.registerWorld(new Broken1710.Yard());
        assertInstanceOf(WorldChunkManager.WorldView.class, name.worldChunkMgr, "the game's End has several biomes");
    }

    @Test
    void oneWithAGeneratorMakesTheLand() throws Exception {
        swap(Void1710.Land.class);
        assertSame(Void1710.Land.class, ReplacedEnd.terrainProvider());
        assertTrue(contributed());
        var land = made();
        land.registerWorld(new Broken1710.Yard());
        assertInstanceOf(WorldChunkManagerHell.class, land.worldChunkMgr);
    }

    @Test
    void of1122WithoutAGenerator() throws Exception {
        swap1122(scale1122);
        assertSame(Void1122.Scale.class, Dimensions1122.replacedEnd());
        assertNull(Dimensions1122.replacedEndTerrain());
        assertTrue(Dimensions1122.ofAMod(end(Allocated.of(ServerLevel.class))));
        var provider = Dimensions1122.newProvider(1);
        assertEquals(3.0D, provider.getMovementFactor());
        provider.setWorld(new Cavern1122(5L));
        assertTrue(provider.getBiomeProvider().mcc$asksItsWorld(), "the biomes of the game's End");
    }

    @Test
    void of1122WithOne() {
        swap1122(land1122);
        assertSame(Void1122.Land.class, Dimensions1122.replacedEndTerrain());
        var provider = Dimensions1122.newProvider(1);
        provider.setWorld(new Cavern1122(5L));
        assertInstanceOf(BiomeProviderSingle.class, provider.getBiomeProvider(), "its own: the world would ask it back");
    }

    /** When mods of both versions make the End's land, the newer one's is made; the older mod still has its provider. */
    @Test
    void ofBothVersionsTheNewerMakesTheLand() {
        swap(Void1710.Land.class);
        swap1122(land1122);
        assertNull(ReplacedEnd.terrainProvider());
        assertSame(Void1710.Land.class, ReplacedEnd.provider());
        assertFalse(contributed());
        swap1122(scale1122);
        assertSame(Void1710.Land.class, ReplacedEnd.terrainProvider());
    }

    /** 1.12.2's classes of the Nether and the End name one biome; a dimension of a mod's own had the plains, as its provider asked the world and that the provider. */
    @Test
    void aDimensionOfAModsOwnHasTheClasssBiome() {
        for (var provider : new legacyconnector.v1_12_2.net.minecraft.world.WorldProvider[] {new Void1122.Scale(), new Burnt1122.Fog()}) {
            provider.setDimension(42);
            provider.setWorld(new Cavern1122(5L));
            assertInstanceOf(BiomeProviderSingle.class, provider.getBiomeProvider());
        }
    }

    /** What such a provider overrides of the looks is drawn, what it leaves alone is the game's. */
    @Test
    void itsCloudsAndFog() throws Exception {
        try (var game = new RunningGame()) {
            var level = end(AClientLevel.of());
            game.minecraft.level = level;
            assertEquals(1.0F, LegacyDimensionEffects1122.replacedCloudHeight(1.0F));
            assertEquals(1.0F, LegacyDimensionEffects.replacedCloudHeight(1.0F));
            swap1122(scale1122);
            legacyconnector.v1_12_2.net.minecraft.world.World.mcc$set$provider(WorldBridge1122.wrap(level), new Void1122.Scale());
            assertEquals(77.0F, LegacyDimensionEffects1122.replacedCloudHeight(1.0F));
            assertTrue(LegacyDimensionEffects1122.replacedFoggy(false, 5, 0));
            assertFalse(LegacyDimensionEffects1122.replacedFoggy(true, 6, 0));
            float[] glow = {1.0F};
            assertSame(glow, LegacyDimensionEffects1122.replacedSunrise(glow, 0.0F, 0.0F), "the End's class says none, the mod says nothing");
            swap(Void1710.Name.class);
            org.kylebeep.legacyconnector.Allocated.set(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), legacyconnector.v1_7_10.net.minecraft.world.World.class, "mcc$provider", new Void1710.Name());
            assertEquals(66.0F, LegacyDimensionEffects.replacedCloudHeight(1.0F));
            assertTrue(LegacyDimensionEffects.replacedFoggy(false, 5, 0));
        }
    }
}
