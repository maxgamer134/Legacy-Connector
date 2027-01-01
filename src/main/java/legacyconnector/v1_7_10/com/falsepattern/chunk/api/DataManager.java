package legacyconnector.v1_7_10.com.falsepattern.chunk.api;

import java.io.IOException;
import java.nio.ByteBuffer;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_7_10.net.minecraft.network.play.server.S23PacketBlockChange;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;

/** ChunkAPI: data a mod keeps beside a chunk. What it implements says where the data goes. */
public interface DataManager {
    String domain();

    String id();

    /** Sent to the players with the chunk. */
    interface PacketDataManager extends DataManager {
        int maxPacketSize();

        void writeToBuffer(Chunk chunk, int sections, boolean full, ByteBuffer buffer);

        void readFromBuffer(Chunk chunk, int sections, boolean full, ByteBuffer buffer);
    }

    /** Sent with the change of one block. */
    interface BlockPacketDataManager extends DataManager {
        void writeBlockToPacket(Chunk chunk, int x, int y, int z, S23PacketBlockChange packet);

        void readBlockFromPacket(Chunk chunk, int x, int y, int z, S23PacketBlockChange packet);

        void writeBlockPacketToBuffer(S23PacketBlockChange packet, PacketBuffer buffer) throws IOException;

        void readBlockPacketFromBuffer(S23PacketBlockChange packet, PacketBuffer buffer) throws IOException;
    }

    /** Saved with the chunk. */
    interface ChunkDataManager extends DataManager {
        default boolean chunkPrivilegedAccess() {
            return false;
        }

        void writeChunkToNBT(Chunk chunk, NBTTagCompound tag);

        void readChunkFromNBT(Chunk chunk, NBTTagCompound tag);

        void cloneChunk(Chunk from, Chunk to);
    }
}
