package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * The 1.8 form of a chunk's data. The packet itself is {@link SPacketChunkData}; what stays under the old name is the holder class {@link Extracted},
 * which 1.9 dropped, and the code that fills it.
 */
public final class S21PacketChunkData {
    private S21PacketChunkData() {}

    /** The bytes of a chunk and which sections they are of (a bit each). */
    public static class Extracted {
        public byte[] data;
        public int dataSize;
    }

    /** The length of the data: two bytes a block, half a byte of block light and of sky light, a byte a column for the biomes. */
    static int length(int sections, boolean sky, boolean biomes) {
        return sections * 8192 + sections * 2048 + (sky ? sections * 2048 : 0) + (biomes ? 256 : 0);
    }

    /**
     * The sections asked for, below height 256 (1.8 had no others): all block states by number, then all block light, then all sky light, then the biomes.
     *
     * @param whole a whole chunk: empty sections are left out and the biomes added
     */
    static Extracted extract(Chunk chunk, boolean whole, boolean sky, int wanted) {
        Extracted out = new Extracted();
        List<ExtendedBlockStorage> sections = new ArrayList<>();
        ExtendedBlockStorage[] all = chunk.getBlockStorageArray();
        for (int i = 0; i < Math.min(16, all.length); i++) {
            if (all[i] == null || whole && all[i].isEmpty() || (wanted & 1 << i) == 0) continue;
            out.dataSize |= 1 << i;
            sections.add(all[i]);
        }
        out.data = new byte[length(sections.size(), sky, whole)];
        int at = 0;
        for (ExtendedBlockStorage s : sections) {
            for (char state : org.kylebeep.legacyconnector.v1_8_9.bridge.StateIds189.data(s)) {
                out.data[at++] = (byte) state;
                out.data[at++] = (byte) (state >> 8);
            }
        }
        for (ExtendedBlockStorage s : sections) at = light(s, false, out.data, at);
        if (sky) for (ExtendedBlockStorage s : sections) at = light(s, true, out.data, at);
        if (whole) System.arraycopy(chunk.getBiomeArray(), 0, out.data, at, 256);
        return out;
    }

    /** Two cells a byte, the even x in the low half. */
    static int light(ExtendedBlockStorage s, boolean sky, byte[] data, int at) {
        for (int i = 0; i < 4096; i += 2) data[at++] = (byte) (light(s, sky, i) | light(s, sky, i + 1) << 4);
        return at;
    }

    private static int light(ExtendedBlockStorage s, boolean sky, int i) {
        int x = i & 15;
        int y = i >> 8;
        int z = i >> 4 & 15;
        return (sky ? s.getSkyLight(x, y, z) : s.getBlockLight(x, y, z)) & 15;
    }
}
