package testmod1710;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;

/** A mod that notes something for every chunk its generator makes, and other code of it that asks whether a chunk exists. */
public final class ChunkNotes1710 {
    private ChunkNotes1710() {}

    /** Every few seconds: the notes of chunks that are gone go too. */
    public static int tidy(Map<ChunkCoordIntPair, String> notes, IChunkProvider chunks) {
        List<ChunkCoordIntPair> gone = new ArrayList<>();
        for (ChunkCoordIntPair at : notes.keySet()) {
            if (!chunks.chunkExists(at.chunkXPos, at.chunkZPos)) gone.add(at);
        }
        for (ChunkCoordIntPair at : gone) notes.remove(at);
        return gone.size();
    }

    /** Looks at the ground of the chunks on its list and takes them off it. */
    public static List<Block> visit(List<ChunkCoordIntPair> list, World world, IChunkProvider chunks) {
        List<Block> seen = new ArrayList<>();
        for (ChunkCoordIntPair at : new ArrayList<>(list)) {
            if (!chunks.chunkExists(at.chunkXPos, at.chunkZPos)) continue;
            seen.add(world.getBlock(at.chunkXPos << 4 | 3, 40, at.chunkZPos << 4 | 3));
            list.remove(at);
        }
        return seen;
    }

    /** Takes chunks off its list and has other code of the mod do something there. */
    public static int build(List<ChunkCoordIntPair> list, World world, IChunkProvider chunks) {
        int built = 0;
        for (ChunkCoordIntPair at : new ArrayList<>(list)) {
            if (!chunks.chunkExists(at.chunkXPos, at.chunkZPos)) continue;
            list.remove(at);
            built += house(world, at);
        }
        return built;
    }

    private static int house(World world, ChunkCoordIntPair at) {
        return 1;
    }

    /** The same with a lambda. */
    public static void later(List<ChunkCoordIntPair> list, List<Runnable> jobs, World world, IChunkProvider chunks) {
        for (ChunkCoordIntPair at : new ArrayList<>(list)) {
            if (!chunks.chunkExists(at.chunkXPos, at.chunkZPos)) continue;
            list.remove(at);
            jobs.add(() -> house(world, at));
        }
    }

    public static boolean there(IChunkProvider chunks, int x, int z) {
        return chunks.chunkExists(x, z);
    }
}
