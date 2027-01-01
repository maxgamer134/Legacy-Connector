package legacyconnector.v1_7_10.net.minecraft.world.chunk.storage;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;
import org.kylebeep.legacyconnector.core.LiveRegions;
import org.kylebeep.legacyconnector.core.OldChunkFormat;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/**
 * An Anvil/McRegion file: 32 by 32 chunks in 4 KiB sectors, a location table (sector offset and count) and a timestamp table at the
 * start, each chunk stored as a length, a compression byte (1 gzip, 2 deflate) and the data. This is the on-disk format the host's
 * own storage reads too, so mods that read or write region files directly (map mods, converters) see the same bytes.
 *
 * <p>A file of the running world is only read, never opened for writing ({@link LiveRegions}): the game has it open. What a mod writes to one goes
 * nowhere, and the log says so. Whether the world runs is asked at every use, as mods keep these objects over a change of worlds.
 *
 * <p>A chunk the present game saved is read in 1.7.10's shape ({@link OldChunkFormat}).
 */
public class RegionFile {
    private static final OldChunkFormat MCC$OLD = new OldChunkFormat(0,
            state -> legacyconnector.v1_7_10.net.minecraft.block.Block.getIdFromBlock(BlockBridge.legacyBlock(state)) << 4 | BlockBridge.legacyMeta(state) & 15,
            id -> {
                var biome = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.legacyBiome(id);
                return biome == null ? -1 : biome.biomeID;
            });

    private static final int SECTOR_BYTES = 4096;
    private static final int SECTOR_INTS = 1024;
    private static final byte[] EMPTY_SECTOR = new byte[SECTOR_BYTES];

    private final File fileName;
    private RandomAccessFile dataFile;
    private final int[] offsets = new int[SECTOR_INTS];
    private final int[] chunkTimestamps = new int[SECTOR_INTS];
    private List<Boolean> sectorFree;
    private int sizeDelta;
    private long lastModified;

    public RegionFile(File file) {
        this.fileName = org.kylebeep.legacyconnector.core.SaveFolders.regionFile(file); // the game's own, for the old folder of a dimension
        this.sizeDelta = 0;
        if (!mcc$live()) mcc$open();
    }

    /** Whether the game owns the file now; otherwise it is open here afterwards. */
    private boolean mcc$live() {
        if (!LiveRegions.gameOwns(fileName)) return false;
        if (dataFile != null) {
            try {
                dataFile.close();
            } catch (IOException ignored) {
            }
            dataFile = null;
        }
        return true;
    }

    private boolean mcc$liveElseOpen() {
        if (mcc$live()) return true;
        if (dataFile == null && !mcc$closed) mcc$open();
        return false;
    }

    private boolean mcc$closed;
    private boolean mcc$warned;

    private void mcc$open() {
        File file = fileName;
        try {
            if (file.exists()) lastModified = file.lastModified();
            dataFile = new RandomAccessFile(file, "rw");
            if (dataFile.length() < SECTOR_BYTES) {
                for (int i = 0; i < SECTOR_INTS; i++) dataFile.writeInt(0);
                for (int i = 0; i < SECTOR_INTS; i++) dataFile.writeInt(0);
                sizeDelta += SECTOR_BYTES * 2;
            }
            // The original wrote these zeros where the file pointer stood: at the start, over the table. Its own files always ended with a full sector;
            // one the present game did not close (a crash) does not, and would lose its chunks.
            long missing = -dataFile.length() & 4095L;
            if (missing != 0L) {
                dataFile.seek(dataFile.length());
                dataFile.write(new byte[(int) missing]);
            }
            int sectors = (int) dataFile.length() / SECTOR_BYTES;
            sectorFree = new ArrayList<>(sectors);
            for (int i = 0; i < sectors; i++) sectorFree.add(Boolean.TRUE);
            sectorFree.set(0, Boolean.FALSE);
            sectorFree.set(1, Boolean.FALSE);
            dataFile.seek(0L);
            for (int i = 0; i < SECTOR_INTS; i++) {
                int offset = dataFile.readInt();
                offsets[i] = offset;
                if (offset != 0 && (offset >> 8) + (offset & 255) <= sectorFree.size()) {
                    for (int s = 0; s < (offset & 255); s++) sectorFree.set((offset >> 8) + s, Boolean.FALSE);
                }
            }
            for (int i = 0; i < SECTOR_INTS; i++) chunkTimestamps[i] = dataFile.readInt();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized int getSizeDelta() {
        int delta = sizeDelta;
        sizeDelta = 0;
        return delta;
    }

    private static boolean outOfBounds(int x, int z) {
        return x < 0 || x >= 32 || z < 0 || z >= 32;
    }

    /** Whether the region's table has an entry for the chunk (region-local coordinates), readable or not. */
    public synchronized boolean isChunkSaved(int x, int z) {
        if (outOfBounds(x, z)) return false;
        return mcc$liveElseOpen() ? LiveRegions.has(fileName, x, z) : offsets[x + z * 32] != 0;
    }

    /** Whether the chunk (region-local coordinates) has been written. */
    public synchronized boolean chunkExists(int x, int z) {
        if (outOfBounds(x, z)) return false;
        if (mcc$liveElseOpen()) return LiveRegions.has(fileName, x, z);
        int offset = offsets[x + z * 32];
        if (offset == 0) return false;
        return (offset >> 8) + (offset & 255) <= sectorFree.size();
    }

    /** The chunk's data stream, decompressed; null when the chunk is absent or unreadable. */
    public synchronized DataInputStream getChunkDataInputStream(int x, int z) {
        if (!outOfBounds(x, z) && mcc$liveElseOpen()) return MCC$OLD.read(fileName, LiveRegions.read(fileName, x, z));
        if (!chunkExists(x, z)) return null;
        try {
            int offset = offsets[x + z * 32];
            int sector = offset >> 8;
            int count = offset & 255;
            dataFile.seek((long) sector * SECTOR_BYTES);
            int length = dataFile.readInt();
            if (length > SECTOR_BYTES * count || length <= 0) return null;
            byte version = dataFile.readByte();
            byte[] data = new byte[length - 1];
            dataFile.read(data);
            if (version == 1) return MCC$OLD.read(fileName, new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(data))));
            if (version == 2) return MCC$OLD.read(fileName, new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(data))));
            return null;
        } catch (IOException e) {
            return null;
        }
    }

    /** A stream whose content is compressed and stored as the chunk when it is closed. */
    public DataOutputStream getChunkDataOutputStream(int x, int z) {
        if (outOfBounds(x, z)) return null;
        return OldChunkFormat.writing(fileName, new DataOutputStream(new DeflaterOutputStream(new ChunkBuffer(x, z))));
    }

    private class ChunkBuffer extends ByteArrayOutputStream {
        private final int chunkX;
        private final int chunkZ;

        ChunkBuffer(int x, int z) {
            super(8096);
            this.chunkX = x;
            this.chunkZ = z;
        }

        @Override
        public void close() throws IOException {
            RegionFile.this.write(chunkX, chunkZ, buf, count);
        }
    }

    protected synchronized void write(int x, int z, byte[] data, int length) {
        if (mcc$liveElseOpen()) {
            if (!mcc$warned) org.slf4j.LoggerFactory.getLogger("LegacyConnector/World").warn("A mod's chunk data for {} is not saved: the game writes it itself", fileName.getName());
            mcc$warned = true;
            return;
        }
        try {
            int offset = offsets[x + z * 32];
            int sector = offset >> 8;
            int oldCount = offset & 255;
            int needed = (length + 5) / SECTOR_BYTES + 1;
            if (needed >= 256) return;
            if (sector != 0 && oldCount == needed) {
                writeSector(sector, data, length);
            } else {
                for (int i = 0; i < oldCount; i++) sectorFree.set(sector + i, Boolean.TRUE);
                int start = sectorFree.indexOf(Boolean.TRUE);
                int run = 0;
                if (start != -1) {
                    for (int i = start; i < sectorFree.size(); i++) {
                        if (run != 0) {
                            run = sectorFree.get(i) ? run + 1 : 0;
                        } else if (sectorFree.get(i)) {
                            start = i;
                            run = 1;
                        }
                        if (run >= needed) break;
                    }
                }
                if (run >= needed) {
                    sector = start;
                    setOffset(x, z, sector << 8 | needed);
                    for (int i = 0; i < needed; i++) sectorFree.set(sector + i, Boolean.FALSE);
                    writeSector(sector, data, length);
                } else {
                    dataFile.seek(dataFile.length());
                    sector = sectorFree.size();
                    for (int i = 0; i < needed; i++) {
                        dataFile.write(EMPTY_SECTOR);
                        sectorFree.add(Boolean.FALSE);
                    }
                    sizeDelta += SECTOR_BYTES * needed;
                    writeSector(sector, data, length);
                    setOffset(x, z, sector << 8 | needed);
                }
            }
            setTimestamp(x, z, (int) (System.currentTimeMillis() / 1000L));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void writeSector(int sector, byte[] data, int length) throws IOException {
        dataFile.seek((long) sector * SECTOR_BYTES);
        dataFile.writeInt(length + 1);
        dataFile.writeByte(2);
        dataFile.write(data, 0, length);
    }

    private void setOffset(int x, int z, int offset) throws IOException {
        offsets[x + z * 32] = offset;
        dataFile.seek((x + z * 32) * 4L);
        dataFile.writeInt(offset);
    }

    private void setTimestamp(int x, int z, int time) throws IOException {
        chunkTimestamps[x + z * 32] = time;
        dataFile.seek(SECTOR_BYTES + (x + z * 32) * 4L);
        dataFile.writeInt(time);
    }

    public synchronized void close() throws IOException {
        mcc$closed = true;
        if (dataFile != null) dataFile.close();
    }
}
