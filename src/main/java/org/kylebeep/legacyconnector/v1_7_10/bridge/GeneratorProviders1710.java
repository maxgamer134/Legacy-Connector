package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenStructure;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.InitMapGenEvent.EventType;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;
import legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderEnd;
import legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderFlat;
import legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderGenerate;
import legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderHell;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.FlatLevelSource;

/**
 * The {@code chunkGenerator} argument of {@code IWorldGenerator.generate}. Forge handed the dimension's own generator, and many mods
 * tell the dimensions apart by its class ({@code chunkGenerator instanceof ChunkProviderHell}, {@code ChunkProviderEnd},
 * {@code ChunkProviderGenerate}/{@code ChunkProviderFlat}), usually with the overworld as the branch every other class falls into.
 * A plain placeholder is an instance of none of them: such a mod then builds its overworld content in the Nether and the End (in the
 * End's void at y=0). The modern game generates the terrain itself, so the argument is a stand-in that is an instance of the class
 * 1.7.10 passed in that dimension and does nothing of its own: no terrain, no chunks, no structures.
 *
 * <p>The stand-ins are made without running a constructor (a vanilla generator's constructor builds noise generators and posts
 * the mods' noise events), and every method that would read the fields it never got is overridden.
 */
final class GeneratorProviders1710 {
    private static volatile IChunkProvider hell, end, overworld, flat;

    private GeneratorProviders1710() {}

    /** The stand-in of the dimension's vanilla generator class, or {@code fallback} for a dimension 1.7.10 had no generator class of. */
    static IChunkProvider forLevel(WorldGenLevel level, IChunkProvider fallback) {
        try {
            Level full = level.getLevel();
            var key = full.dimension();
            if (key == Level.NETHER) return hell != null ? hell : (hell = make(Hell.class));
            if (key == Level.END) return end != null ? end : (end = make(End.class));
            if (key == Level.OVERWORLD) {
                if (full instanceof net.minecraft.server.level.ServerLevel sl && sl.getChunkSource().getGenerator() instanceof FlatLevelSource) {
                    return flat != null ? flat : (flat = make(Flat.class));
                }
                return overworld != null ? overworld : (overworld = make(Overworld.class));
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // no stand-in: the placeholder
        }
        return fallback;
    }

    /**
     * The generator of a server world of a modern-generated dimension ({@code ChunkProviderServer.currentChunkProvider}): an instance of
     * the class 1.7.10 had there, answering with the level's own terrain ({@link VanillaChunkProvider1710}); a plain provider in a dimension
     * 1.7.10 had no generator class of.
     */
    static IChunkProvider backed(World world, VanillaChunkProvider1710 terrain) {
        try {
            if (world.mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel level) {
                var key = level.dimension();
                if (key == Level.NETHER) return withFinders(withTerrain(make(Hell.class), terrain), world);
                if (key == Level.END) return withTerrain(make(End.class), terrain);
                if (key == Level.OVERWORLD) {
                    return withFinders(withTerrain(level.getChunkSource().getGenerator() instanceof FlatLevelSource ? make(Flat.class) : make(Overworld.class), terrain), world);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // no stand-in class: the plain provider
        }
        return new Plain(terrain);
    }

    private static IChunkProvider withTerrain(IChunkProvider provider, VanillaChunkProvider1710 terrain) {
        if (provider instanceof Hell p) p.terrain = terrain;
        else if (provider instanceof End p) p.terrain = terrain;
        else if (provider instanceof Overworld p) p.terrain = terrain;
        else if (provider instanceof Flat p) p.terrain = terrain;
        return provider;
    }

    /**
     * The structure finders the constructor would have made. Mods read these fields to ask for the nearest village, stronghold or temple. Where a mod put
     * its own generator in the place of the game's, the field holds that one, as in 1.7.10.
     */
    private static IChunkProvider withFinders(IChunkProvider provider, World world) {
        if (provider instanceof Hell p) {
            p.genNetherBridge = new legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenNetherBridge();
            MapGenStructure.mcc$of(world, p.genNetherBridge);
        } else if (provider instanceof Overworld p) {
            p.strongholdGenerator = MapGenStructures1710.inPlaceOf(new legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenStronghold(), EventType.STRONGHOLD);
            p.villageGenerator = MapGenStructures1710.inPlaceOf(new legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenVillage(), EventType.VILLAGE);
            p.mineshaftGenerator = MapGenStructures1710.inPlaceOf(new legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenMineshaft(), EventType.MINESHAFT);
            p.scatteredFeatureGenerator = MapGenStructures1710.inPlaceOf(new legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenScatteredFeature(),
                    EventType.SCATTERED_FEATURE);
            MapGenStructure.mcc$of(world, p.strongholdGenerator, p.villageGenerator, p.mineshaftGenerator, p.scatteredFeatureGenerator);
        }
        return provider;
    }

    /** The level's terrain as a chunk provider of no vanilla class (a modern mod's dimension). */
    private record Plain(VanillaChunkProvider1710 terrain) implements IChunkProvider {
        @Override
        public boolean chunkExists(int x, int z) {
            return true;
        }

        @Override
        public String makeString() {
            return "ModernLevelSource";
        }

        @Override
        public int getLoadedChunkCount() {
            return 0;
        }

        @Override
        public Chunk provideChunk(int cx, int cz) {
            return terrain.provide(cx, cz);
        }

        @Override
        public void populate(IChunkProvider provider, int cx, int cz) {
            terrain.populate(cx, cz);
        }
    }

    private static IChunkProvider make(Class<? extends IChunkProvider> type) throws ReflectiveOperationException {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return type.cast(((sun.misc.Unsafe) field.get(null)).allocateInstance(type));
    }

    // The stand-ins. The constructors are never run (allocateInstance); they only let the classes compile.

    static final class Hell extends ChunkProviderHell {
        /** The level's terrain this generator answers with (null: the shared stand-in, which generates nothing). */
        VanillaChunkProvider1710 terrain;

        private Hell() {
            super(null, 0L);
        }

        @Override
        public Chunk provideChunk(int cx, int cz) {
            return terrain == null ? null : terrain.provide(cx, cz);
        }

        @Override
        public Chunk loadChunk(int cx, int cz) {
            return provideChunk(cx, cz);
        }

        @Override
        public void populate(IChunkProvider provider, int cx, int cz) {
            if (terrain != null) terrain.populate(cx, cz);
        }

        @Override
        public boolean chunkExists(int x, int z) {
            return true;
        }

        @Override
        public List getPossibleCreatures(EnumCreatureType type, int x, int y, int z) {
            return null;
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition findClosestStructure(World world, String name, int x, int y, int z) {
            return null;
        }

        @Override
        public void recreateStructures(int cx, int cz) {
        }

        @Override
        public boolean saveChunks(boolean all, Object progress) {
            return true;
        }
    }

    static final class End extends ChunkProviderEnd {
        /** The level's terrain this generator answers with (null: the shared stand-in, which generates nothing). */
        VanillaChunkProvider1710 terrain;

        private End() {
            super(null, 0L);
        }

        @Override
        public Chunk provideChunk(int cx, int cz) {
            return terrain == null ? null : terrain.provide(cx, cz);
        }

        @Override
        public Chunk loadChunk(int cx, int cz) {
            return provideChunk(cx, cz);
        }

        @Override
        public void populate(IChunkProvider provider, int cx, int cz) {
            if (terrain != null) terrain.populate(cx, cz);
        }

        @Override
        public boolean chunkExists(int x, int z) {
            return true;
        }

        @Override
        public List getPossibleCreatures(EnumCreatureType type, int x, int y, int z) {
            return null;
        }

        @Override
        public void recreateStructures(int cx, int cz) {
        }

        @Override
        public boolean saveChunks(boolean all, Object progress) {
            return true;
        }
    }

    static final class Overworld extends ChunkProviderGenerate {
        /** The level's terrain this generator answers with (null: the shared stand-in, which generates nothing). */
        VanillaChunkProvider1710 terrain;

        private Overworld() {
            super(null, 0L, false);
        }

        @Override
        public Chunk provideChunk(int cx, int cz) {
            return terrain == null ? null : terrain.provide(cx, cz);
        }

        @Override
        public void populate(IChunkProvider provider, int cx, int cz) {
            if (terrain != null) terrain.populate(cx, cz);
        }

        @Override
        public boolean chunkExists(int x, int z) {
            return true;
        }

        @Override
        public List getPossibleCreatures(EnumCreatureType type, int x, int y, int z) {
            return null;
        }
    }

    static final class Flat extends ChunkProviderFlat {
        /** The level's terrain this generator answers with (null: the shared stand-in, which generates nothing). */
        VanillaChunkProvider1710 terrain;

        private Flat() {
            super(null, 0L, false, null);
        }

        @Override
        public Chunk provideChunk(int cx, int cz) {
            return terrain == null ? null : terrain.provide(cx, cz);
        }

        @Override
        public Chunk loadChunk(int cx, int cz) {
            return provideChunk(cx, cz);
        }

        @Override
        public void populate(IChunkProvider provider, int cx, int cz) {
            if (terrain != null) terrain.populate(cx, cz);
        }

        @Override
        public boolean chunkExists(int x, int z) {
            return true;
        }

        @Override
        public List getPossibleCreatures(EnumCreatureType type, int x, int y, int z) {
            return null;
        }

        @Override
        public void recreateStructures(int cx, int cz) {
        }
    }
}
