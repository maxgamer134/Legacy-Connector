package testmod1122;

import java.util.ArrayDeque;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable;

/**
 * A mod that brings its ores into land that is older than the mod. A chunk without its note is put on a list when its data are read, a tick later the ores are
 * made without asking whether the chunk is loaded, and every chunk is saved with the note.
 */
public final class LateOres1122 {
    private record Old(World world, int x, int z) {}

    private final ArrayDeque<Old> old = new ArrayDeque<>();

    /** ChunkDataEvent.Load. */
    public void read(World world, int x, int z, NBTTagCompound data) {
        if (!data.getCompoundTag("LateOres").getBoolean("generated")) old.add(new Old(world, x, z));
    }

    /** ChunkDataEvent.Save. */
    public void save(NBTTagCompound data) {
        NBTTagCompound note = new NBTTagCompound();
        note.setBoolean("generated", true);
        data.setTag("LateOres", note);
    }

    /** The end of a world tick. */
    public void tick() {
        Old next = old.pollFirst();
        if (next == null) return;
        Random rand = new Random(7);
        var vein = new WorldGenMinable(Blocks.COAL_ORE.getDefaultState(), 8);
        for (int y = 10; y <= 30; y += 10) vein.generate(next.world, rand, new BlockPos(next.x * 16, y, next.z * 16));
        vein.generate(next.world, rand, new BlockPos(next.x * 16 + 8, 20, next.z * 16)); // across the edge
        next.world.getChunkProvider().provideChunk(next.x, next.z).setModified(true);
    }
}
