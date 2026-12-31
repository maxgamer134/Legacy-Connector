package legacyconnector.v1_12_2.net.minecraft.world.chunk.storage;

import java.io.DataInputStream;
import java.io.File;
import org.kylebeep.legacyconnector.core.LiveRegions;
import org.kylebeep.legacyconnector.core.OldChunkFormat;

/**
 * 1.12.2 region file (.mca, 32x32 chunks): reads through the modern region file of the same format. A chunk the present
 * game saved is read in 1.12.2's shape ({@link OldChunkFormat}). The files of the running world are written by the game alone (a second writer would corrupt the file the server keeps
 * open), and are not even opened by the modern class here, which writes when it closes ({@link LiveRegions} reads them); a file elsewhere, such as
 * the copy of a world a mod makes, can be written. Whether the world runs is asked at every use, as mods keep these objects over a change of worlds.
 */
public class RegionFile {
    private static final OldChunkFormat MCC$OLD = new OldChunkFormat(OldChunkFormat.VERSION_1122,
            state -> {
                var legacy = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state);
                if (legacy == null) return 0;
                var block = legacy.getBlock();
                return legacyconnector.v1_12_2.net.minecraft.block.Block.getIdFromBlock(block) << 4 | block.getMetaFromState(legacy) & 15;
            },
            id -> {
                var biome = org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.legacy(id);
                return biome == null ? -1 : legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.getIdForBiome(biome);
            });

    private final File fileName;
    private net.minecraft.world.level.chunk.storage.RegionFile mcc$modern;

    private boolean mcc$closed;

    public RegionFile(File fileNameIn) {
        this.fileName = org.kylebeep.legacyconnector.core.SaveFolders.regionFile(fileNameIn); // the game's own, for the old folder of a dimension
        mcc$liveElseOpen();
    }

    /** Whether the game owns the file now; otherwise it is open here afterwards, if it can be. */
    private synchronized boolean mcc$liveElseOpen() {
        if (LiveRegions.gameOwns(fileName)) {
            if (mcc$modern != null) {
                try {
                    mcc$modern.file.close(); // not its own close(), which writes to the end of the file
                } catch (java.io.IOException ignored) {
                }
                mcc$modern = null;
            }
            return true;
        }
        if (mcc$modern != null || mcc$closed) return false;
        try {
            var info = new net.minecraft.world.level.chunk.storage.RegionStorageInfo("legacy", net.minecraft.world.level.Level.OVERWORLD, "chunk");
            this.mcc$modern = new net.minecraft.world.level.chunk.storage.RegionFile(info, fileName.toPath(), fileName.getParentFile().toPath(), false);
        } catch (java.io.IOException | RuntimeException e) {
            this.mcc$modern = null;
        }
        return false;
    }

    /** Local chunk coordinates (0..31) inside the region. */
    public synchronized DataInputStream getChunkDataInputStream(int x, int z) {
        if (x < 0 || x >= 32 || z < 0 || z >= 32) return null;
        if (mcc$liveElseOpen()) return MCC$OLD.read(fileName, LiveRegions.read(fileName, x, z));
        if (mcc$modern == null) return null;
        try {
            return MCC$OLD.read(fileName, mcc$modern.getChunkDataInputStream(new net.minecraft.world.level.ChunkPos(x, z)));
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    /**
     * The stream whose bytes become the chunk's data when it is closed; null outside the region, as in 1.12.2. For a file of the running world the bytes
     * go nowhere, and the log says so once per file.
     */
    public synchronized java.io.DataOutputStream getChunkDataOutputStream(int x, int z) {
        if (x < 0 || x >= 32 || z < 0 || z >= 32) return null;
        try {
            boolean live = mcc$liveElseOpen();
            if (mcc$modern != null) return OldChunkFormat.writing(fileName, mcc$modern.getChunkDataOutputStream(new net.minecraft.world.level.ChunkPos(x, z)));
            mcc$warn(live ? "the game writes it itself" : "the file cannot be opened", null);
        } catch (java.io.IOException | RuntimeException e) {
            mcc$warn("the file cannot be written", e);
        }
        return new java.io.DataOutputStream(java.io.OutputStream.nullOutputStream());
    }

    private boolean mcc$warned;

    private void mcc$warn(String why, Exception e) {
        if (mcc$warned) return;
        mcc$warned = true;
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/World").warn("A mod's chunk data for {} is not saved: {}", fileName.getName(), why, e);
    }

    public boolean isChunkSaved(int x, int z) {
        if (x < 0 || x >= 32 || z < 0 || z >= 32) return false;
        if (mcc$liveElseOpen()) return LiveRegions.has(fileName, x, z);
        return mcc$modern != null && mcc$modern.hasChunk(new net.minecraft.world.level.ChunkPos(x, z));
    }

    /** Whether the region holds data for the chunk (the 1.12 name of {@link #isChunkSaved}). */
    public boolean chunkExists(int x, int z) {
        return isChunkSaved(x, z);
    }

    public synchronized void close() throws java.io.IOException {
        if (LiveRegions.gameOwns(fileName)) mcc$liveElseOpen();
        mcc$closed = true;
        if (mcc$modern != null) mcc$modern.close();
    }

    public File mcc$file() {
        return fileName;
    }
}
