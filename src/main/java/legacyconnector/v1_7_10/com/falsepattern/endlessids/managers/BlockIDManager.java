package legacyconnector.v1_7_10.com.falsepattern.endlessids.managers;

import java.nio.ByteBuffer;
import legacyconnector.v1_7_10.com.falsepattern.chunk.api.DataManager;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/** EndlessIDs: the block ids of one chunk section to and from a buffer, for mods that send sections in packets of their own. */
public class BlockIDManager implements DataManager {
    private static final int BLOCKS = 4096;

    @Override
    public String domain() {
        return "endlessids";
    }

    @Override
    public String id() {
        return "blockid";
    }

    public int maxPacketSizeCubic() {
        return BLOCKS * 3;
    }

    public void writeToBuffer(Chunk chunk, ExtendedBlockStorage section, ByteBuffer buffer) {
        for (int i = 0; i < BLOCKS; i++) {
            int id = section.eid$getID(i & 15, i >> 8, i >> 4 & 15);
            buffer.put((byte) (id >> 16)).putShort((short) id);
        }
    }

    public void readFromBuffer(Chunk chunk, ExtendedBlockStorage section, ByteBuffer buffer) {
        for (int i = 0; i < BLOCKS; i++) {
            int id = (buffer.get() & 255) << 16 | buffer.getShort() & 0xFFFF;
            section.eid$setID(i & 15, i >> 8, i >> 4 & 15, id);
        }
    }

    public void cloneSubChunk(Chunk chunk, ExtendedBlockStorage from, ExtendedBlockStorage to) {
        for (int i = 0; i < BLOCKS; i++) to.eid$setID(i & 15, i >> 8, i >> 4 & 15, from.eid$getID(i & 15, i >> 8, i >> 4 & 15));
    }
}
