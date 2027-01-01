package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.server.level.ServerLevel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.worldgen.RegionRef;
import testmod1710.HostHooks1710;

/** A 1.7.10 world asks its provider for the time of day and the biome of a place, and the provider its world type for the clouds, as Forge did. */
class WorldProviderAnswers1710Test {
    private static sun.misc.Unsafe unsafe;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        unsafe = (sun.misc.Unsafe) field.get(null);
    }

    private static void put(Object target, Class<?> owner, String name, Object value) throws ReflectiveOperationException {
        unsafe.putObject(target, unsafe.objectFieldOffset(owner.getDeclaredField(name)), value);
    }

    @Test
    void theProviderAnswersForItsWorld() throws ReflectiveOperationException {
        var level = (ServerLevel) unsafe.allocateInstance(ServerLevel.class);
        var world = (World) unsafe.allocateInstance(World.class);
        put(world, World.class, "mcc$level", new RegionRef(level));
        var provider = new HostHooks1710.SunnyProvider();
        provider.biome = (BiomeGenBase) unsafe.allocateInstance(BiomeGenBase.class);
        put(world, World.class, "mcc$provider", provider);
        provider.worldObj = world;
        assertTrue(world.isDaytime());
        assertSame(provider.biome, world.getBiomeGenForCoords(3, 4));
    }

    /** The Lord of the Rings Mod's provider: without end while the chunk's array was filled by asking the provider again. */
    @Test
    void aProviderMayReadTheChunksBiomes() throws ReflectiveOperationException {
        var world = (World) unsafe.allocateInstance(HostHooks1710.DesertWorld.class);
        var provider = new HostHooks1710.ChunkReadingProvider();
        put(world, World.class, "mcc$provider", provider);
        provider.worldObj = world;
        var chunk = (legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk) unsafe.allocateInstance(
                legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.class);
        legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.mcc$set$worldObj(chunk, world);
        provider.chunk = chunk;
        assertSame(BiomeGenBase.desert, world.getBiomeGenForCoords(3, 4)); // the array
        assertSame(BiomeGenBase.desert, world.getBiomeGenForCoords(19, 4)); // the chunk's own question
        assertSame(BiomeGenBase.desert, world.getBiomeGenForCoords(-3, 4)); // the chunk manager
    }

    @Test
    void theProviderSaysHowFullTheMoonIsAndHowDarkItGets() throws ReflectiveOperationException {
        var world = (World) unsafe.allocateInstance(World.class);
        var provider = new HostHooks1710.HalfMoonProvider();
        put(world, World.class, "mcc$provider", provider);
        provider.worldObj = world;
        assertEquals(0.5F, world.getCurrentMoonPhaseFactor());
        provider.dimensionId = 42;
        assertEquals(0.1F, provider.darkest(), 1.0E-6F);
    }

    /** By the class, as the original: a mod dimension like the nether scales, one that only took its id does not. */
    @Test
    void theNethersClassScalesTravel() throws ReflectiveOperationException {
        var hell = new legacyconnector.v1_7_10.net.minecraft.world.WorldProviderHell();
        hell.dimensionId = 42;
        assertEquals(8.0D, hell.getMovementFactor());
        var other = new HostHooks1710.SunnyProvider();
        other.dimensionId = -1;
        assertEquals(1.0D, other.getMovementFactor());
        var plain = (WorldProvider) unsafe.allocateInstance(WorldProvider.class);
        plain.dimensionId = -1;
        assertEquals(8.0D, plain.getMovementFactor());
    }

    /** Forge's DimensionManager.init: a class each for 0, -1 and 1, which mods ask for ("only in the overworld"); the world keeps its own biomes. */
    @Test
    void theGamesWorldsHaveTheirOwnProviderClass() throws ReflectiveOperationException {
        var surface = WorldProvider.mcc$forLevel(net.minecraft.world.level.Level.OVERWORLD, true, false);
        var hell = WorldProvider.mcc$forLevel(net.minecraft.world.level.Level.NETHER, false, true);
        var end = WorldProvider.mcc$forLevel(net.minecraft.world.level.Level.END, false, false);
        assertSame(legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface.class, surface.getClass());
        assertSame(legacyconnector.v1_7_10.net.minecraft.world.WorldProviderHell.class, hell.getClass());
        assertSame(legacyconnector.v1_7_10.net.minecraft.world.WorldProviderEnd.class, end.getClass());
        assertEquals("0 -1 1", surface.dimensionId + " " + hell.dimensionId + " " + end.dimensionId);
        assertEquals("false true true", surface.hasNoSky + " " + hell.hasNoSky + " " + end.hasNoSky);
        for (var p : new WorldProvider[] {hell, end}) {
            p.registerWorld((legacyconnector.v1_7_10.net.minecraft.world.World) unsafe.allocateInstance(legacyconnector.v1_7_10.net.minecraft.world.World.class));
            assertSame(legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager.WorldView.class, p.worldChunkMgr.getClass(), "not the one biome of its class");
        }
        var field = legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.class.getDeclaredField("providers");
        field.setAccessible(true);
        var table = (java.util.Map<?, ?>) field.get(null);
        assertSame(surface.getClass(), table.get(0));
        assertSame(hell.getClass(), table.get(-1));
        assertSame(end.getClass(), table.get(1));
    }

    @Test
    void theWorldTypeSaysHowHighTheCloudsAre() throws ReflectiveOperationException {
        var provider = new HostHooks1710.SunnyProvider();
        assertEquals(128, provider.getCloudHeight());
        put(provider, WorldProvider.class, "terrainType", unsafe.allocateInstance(HostHooks1710.HighClouds.class));
        assertEquals(200, provider.getCloudHeight());
    }
}
