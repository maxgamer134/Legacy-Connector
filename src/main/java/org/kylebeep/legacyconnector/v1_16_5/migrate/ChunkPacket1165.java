package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * 1.16's {@code ClientboundLevelChunkPacket} (SRG {@code SChunkDataPacket}): 1.18 merged it with the light packet into
 * {@code ClientboundLevelChunkWithLightPacket}, which always carries the whole chunk (the loader renames the class, getX/getZ are the same).
 * <ul>
 * <li>{@code new ClientboundLevelChunkPacket(chunk, sectionMask)}: the packet of the whole chunk with its light. 1.16 sent only the sections of the mask
 * (65535 = all); the whole chunk is a superset the client handles the same way.</li>
 * <li>{@code isFullChunk()}: true, every packet since 1.18 replaces the whole chunk.</li>
 * <li>{@code getBiomes()}: 1.16 sent the biome ids of the 4x4x4 cells of y 0-255 (1024 ints, index {@code y << 4 | z << 2 | x}) with a full chunk.
 * 1.18 moved them into the section data; they are read back from the client level's copy of the chunk (a mod reads them while handling the packet,
 * after or while the client loads it), null when the client has no such chunk (1.16 answered null for a partial chunk too); client side,
 * {@link ChunkPacketClient1165}.</li>
 * </ul>
 */
public final class ChunkPacket1165 {
    private ChunkPacket1165() {}

    /** 1.16's biome array: 4x4 cells by 64 cells of height (y 0-255). */
    private static final int BIOME_CELLS = 1024;

    public static ClientboundLevelChunkWithLightPacket create(LevelChunk chunk, int sectionMask) {
        return new ClientboundLevelChunkWithLightPacket(chunk, chunk.getLevel().getLightEngine(), null, null);
    }

    public static boolean isFullChunk(ClientboundLevelChunkWithLightPacket packet) {
        return true;
    }

    /** The 1.16 biome array of a chunk: registry ids of the noise biomes of y 0-255, clamped to the level's height. */
    public static int[] biomes(Level level, ChunkAccess chunk) {
        var registry = level.registryAccess().lookupOrThrow(Registries.BIOME);
        int[] out = new int[BIOME_CELLS];
        int qx = chunk.getPos().x << 2;
        int qz = chunk.getPos().z << 2;
        int minQ = level.getMinY() >> 2;
        int maxQ = ((level.getMaxY() + 1) >> 2) - 1;
        for (int i = 0; i < BIOME_CELLS; i++) {
            int x = i & 3;
            int z = (i >> 2) & 3;
            int y = Math.max(minQ, Math.min(maxQ, i >> 4));
            Biome biome = chunk.getNoiseBiome(qx + x, y, qz + z).value();
            out[i] = Math.max(0, registry.getId(biome));
        }
        return out;
    }
}
