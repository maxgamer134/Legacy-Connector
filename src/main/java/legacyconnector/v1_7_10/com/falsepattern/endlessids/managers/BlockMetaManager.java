package legacyconnector.v1_7_10.com.falsepattern.endlessids.managers;

import java.nio.ByteBuffer;
import legacyconnector.v1_7_10.com.falsepattern.chunk.api.DataManager;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/** EndlessIDs: the metadata of one chunk section to and from a buffer, for mods that send sections in packets of their own. */
public class BlockMetaManager implements DataManager {
    private static final int BLOCKS = 4096;

    @Override
    public String domain() {
        return "endlessids";
    }

    @Override
    public String id() {
        return "blockmeta";
    }

    public int maxPacketSizeCubic() {
        return BLOCKS * 2;
    }

    public void writeToBuffer(Chunk chunk, ExtendedBlockStorage section, ByteBuffer buffer) {
        for (int i = 0; i < BLOCKS; i++) {
            buffer.putShort((short) section.eid$getMetadata(i & 15, i >> 8, i >> 4 & 15));
        }
    }

    public void readFromBuffer(Chunk chunk, ExtendedBlockStorage section, ByteBuffer buffer) {
        for (int i = 0; i < BLOCKS; i++) {
            section.eid$setMetadata(i & 15, i >> 8, i >> 4 & 15, buffer.getShort() & 0xFFFF);
        }
    }

    public void cloneSubChunk(Chunk chunk, ExtendedBlockStorage from, ExtendedBlockStorage to) {
        for (int i = 0; i < BLOCKS; i++) to.eid$setMetadata(i & 15, i >> 8, i >> 4 & 15, from.eid$getMetadata(i & 15, i >> 8, i >> 4 & 15));
    }
}
