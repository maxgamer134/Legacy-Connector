package org.kylebeep.legacyconnector.v1_7_10.adapter;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;

/**
 * Tile entities a legacy generator placed in a chunk that was written to disk before it finished loading. 1.7.10 populated chunks that
 * were loaded already, so a tile entity a generator placed and set up in memory stayed that object until it ticked; mods relied on it
 * and keep such setup out of their NBT (Witchery's town wall post holds the village's outline until its first ticks build the wall,
 * and removes itself when it has none). A modern chunk is generated ahead and may be saved and dropped in between, and its tile entity
 * would come back from NBT without that state. So the object saved from a generating chunk is kept (a few per level, the oldest
 * dropped first) and is the tile entity again when its chunk loads, if the saved data names the same tile entity.
 */
final class GenerationTiles {
    private static final int PER_LEVEL = 512;
    private static final Map<ServerLevel, Map<Long, TileEntity>> KEPT = new WeakHashMap<>();

    private GenerationTiles() {}

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(GenerationTiles::stopped); // a mod's tile entity may know its level by a field of its own
    }

    private static synchronized void stopped() {
        KEPT.clear();
    }

    /** A tile entity saved while its chunk generates: kept, without the generation region it was created in. */
    static synchronized void keep(BlockPos pos, TileEntity te) {
        if (te == null || te.worldObj == null || !(te.worldObj.mcc$level() instanceof WorldGenRegion region)) return;
        ServerLevel level = region.getLevel();
        if (level == null) return;
        // the region is gone after generation: the tile must not hold its chunks (it gets the region again if generation asks for it)
        te.worldObj = null;
        KEPT.computeIfAbsent(level, k -> new LinkedHashMap<>(64, 0.75F, false) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, TileEntity> eldest) {
                return size() > PER_LEVEL;
            }
        }).put(pos.asLong(), te);
    }

    /** The tile entity kept for this position if the saved data is that tile entity's ({@code id}), else null. Taken once. */
    static synchronized TileEntity take(net.minecraft.world.level.Level level, BlockPos pos, String id) {
        if (!(level instanceof ServerLevel server)) return null;
        Map<Long, TileEntity> m = KEPT.get(server);
        if (m == null) return null;
        TileEntity te = m.remove(pos.asLong());
        if (te == null || id == null || !id.equals(TileEntityBridge.idOrFallback(te.getClass()))) return null;
        return te;
    }

    /** The tile entity reached its level with its block entity (the chunk was not written in between): nothing to keep. */
    static synchronized void forget(net.minecraft.world.level.Level level, BlockPos pos, TileEntity te) {
        if (!(level instanceof ServerLevel server)) return;
        Map<Long, TileEntity> m = KEPT.get(server);
        if (m != null && m.get(pos.asLong()) == te) m.remove(pos.asLong());
    }
}
