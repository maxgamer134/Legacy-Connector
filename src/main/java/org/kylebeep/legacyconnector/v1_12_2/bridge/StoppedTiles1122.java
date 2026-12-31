package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;
import org.slf4j.LoggerFactory;

/**
 * Tile entities a mod marked for removal ({@code World.markTileEntityForRemoval}, dropped by {@code World.mcc$dropMarked}). A hosted one is asked for its mark
 * before it ticks; one of the game's own (a furnace, a chest) is ticked by its chunk, which gets the ticker taken away and given back here.
 */
public final class StoppedTiles1122 {
    private StoppedTiles1122() {}

    /** It is told that its chunk unloads; one that fails does not keep the others marked. */
    public static void unloads(TileEntity tile) {
        try {
            tile.onChunkUnload();
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/Tiles").warn("Legacy tile entity {} failed in onChunkUnload: {}", tile.getClass().getName(), e.toString());
        }
    }

    public static void stops(TileEntity tile) {
        BlockEntity host = game(tile);
        if (host != null && host.getLevel().getChunkAt(host.getBlockPos()) instanceof org.kylebeep.legacyconnector.mixin.LevelChunkTickerAccess chunk)
            chunk.legacyconnector$removeBlockEntityTicker(host.getBlockPos());
    }

    /** The tile entity is put into the world again. */
    public static void ticks(TileEntity tile) {
        BlockEntity host = game(tile);
        if (host != null) host.getLevel().getChunkAt(host.getBlockPos()).updateBlockEntityTicker(host);
    }

    /** The block entity of the game itself that the tile entity is a view of, where it stands in a loaded chunk; else null. */
    private static BlockEntity game(TileEntity tile) {
        BlockEntity host = tile.mcc$host;
        if (host == null || host instanceof Legacy1122BlockEntity || host.isRemoved()) return null;
        var level = host.getLevel();
        return level != null && level.isLoaded(host.getBlockPos()) && level.getBlockEntity(host.getBlockPos()) == host ? host : null;
    }
}
