package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.BitSet;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.GenerationStep;

/**
 * Forward stage A1: 1.16's chunk members that changed shape. A 1.16 proto chunk was 256 blocks high from y 0 and knew no biome registry (1.18 put the
 * biomes into the sections); its carving masks were bit sets indexed {@code x | z << 4 | y << 8} with y from 0 (1.18: {@link CarvingMask}, from the
 * level's minimum y); a chunk took a whole 1.16 biome container at once ({@code setBiomes}).
 */
public final class Chunks1165 {
    private Chunks1165() {
    }

    /**
     * 1.16's {@code new ProtoChunk(pos, upgradeData)}: a proto chunk of 1.16's height (0 to 256) over the server's biomes (the layer's built-in ones
     * when no server runs).
     */
    public static ProtoChunk protoChunk(ChunkPos pos, UpgradeData upgrade) {
        return new ProtoChunk(pos, upgrade, LevelHeightAccessor.create(0, 256), biomes(), null);
    }

    /**
     * The arguments 1.21.1's constructor added, for a mod's proto chunk subclass whose {@code super(pos, upgradeData)} keeps the 1.16 shape (an
     * {@code =args} super call row): 1.16's height (0 to 256), the level's biomes, no blending.
     */
    public static LevelHeightAccessor protoHeight() {
        return LevelHeightAccessor.create(0, 256);
    }

    public static Registry<Biome> protoBiomes() {
        return biomes();
    }

    public static net.minecraft.world.level.levelgen.blending.BlendingData protoBlending() {
        return null;
    }

    static Registry<Biome> biomes() {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.registryAccess().registryOrThrow(Registries.BIOME);
        return Generators1165.builtin().registryOrThrow(Registries.BIOME);
    }

    /** 1.16's {@code new LevelChunk(level, protoChunk)}: the chunk made from the proto chunk (1.17 added the post-load step; none here). */
    public static LevelChunk levelChunk(Level level, ProtoChunk proto) {
        if (!(level instanceof ServerLevel server)) {
            throw new IllegalArgumentException("Legacy Connector: new LevelChunk(level, protoChunk) needs a server level, got " + level);
        }
        return new LevelChunk(server, proto, null);
    }

    /**
     * 1.16's {@code getOrCreateCarvingMask(step)}: the chunk's carving mask as 1.16's bit set. The bit set reads and writes the chunk's mask itself
     * (bit {@code x | z << 4 | y << 8}, y the block's own height, as in 1.16); a bit outside the chunk's height reads false and is not kept.
     * Bulk operations ({@code cardinality}, {@code stream}) see only what was set through this bit set.
     */
    public static BitSet getOrCreateCarvingMask(ProtoChunk chunk, GenerationStep.Carving step) {
        return new MaskView(chunk.getOrCreateCarvingMask(step), chunk.getMinBuildHeight(), chunk.getMaxBuildHeight());
    }

    /** A 1.16 carving bit set over a 1.18 carving mask. */
    static final class MaskView extends BitSet {
        private final transient CarvingMask mask;
        private final int minY;
        private final int maxY;

        MaskView(CarvingMask mask, int minY, int maxY) {
            super(0);
            this.mask = mask;
            this.minY = minY;
            this.maxY = maxY;
        }

        private boolean inside(int index) {
            int y = index >> 8;
            return index >= 0 && y >= minY && y < maxY;
        }

        @Override
        public boolean get(int index) {
            return inside(index) && mask.get(index & 15, index >> 8, (index >> 4) & 15);
        }

        @Override
        public void set(int index) {
            if (!inside(index)) return;
            mask.set(index & 15, index >> 8, (index >> 4) & 15);
            super.set(index);
        }

        @Override
        public void set(int index, boolean value) {
            if (value) set(index);
            else clear(index);
        }

        @Override
        public void clear(int index) {
            if (!inside(index)) return;
            mask.mask.clear(index - (minY << 8)); // CarvingMask.getIndex: x | z << 4 | (y - minY) << 8; it has a set, but no clear
            super.clear(index);
        }
    }

    /**
     * 1.16's {@code protoChunk.setBiomes(container)}: the chunk's biomes become the container's (quarter cells, y from 0 as in 1.16; below 0 the
     * lowest cell, above 63 the highest).
     */
    public static void setBiomes(ProtoChunk chunk, ChunkBiomeContainer1165 container) {
        if (container == null) return;
        ChunkBiomeContainer1165.setOn(chunk, container);
        Registry<Biome> registry = biomes();
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
            Biome biome = container.getNoiseBiome(x & 3, y, z & 3);
            if (biome == null) return chunk.getNoiseBiome(x, y, z);
            return holder(registry, biome);
        }, Climate.empty());
    }

    static Holder<Biome> holder(Registry<Biome> registry, Biome biome) {
        // a biome a mod built in code is found by the id it registered it under: a direct holder in a chunk fails its save ("Unregistered holder")
        return org.kylebeep.legacyconnector.v1_19_2.migrate.BiomeSources1192.resolve(registry, biome);
    }

    /** 1.16's {@code protoChunk.getCarvingMask(step)}: null while nothing asked for the mask, as in 1.16. */
    public static BitSet getCarvingMask(ProtoChunk chunk, GenerationStep.Carving step) {
        return chunk.getCarvingMask(step) == null ? null : getOrCreateCarvingMask(chunk, step);
    }

    /** 1.15's {@code chunk.getCarvingMask(step)} of any chunk, made when missing; a finished chunk has none (1.15 threw there). */
    public static BitSet carvingMask(net.minecraft.world.level.chunk.ChunkAccess chunk, GenerationStep.Carving step) {
        return chunk instanceof ProtoChunk proto ? getOrCreateCarvingMask(proto, step) : new BitSet(65536);
    }
}
