package org.kylepitcock.legacyconnector.v1_12_2.compat;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.slf4j.LoggerFactory;

/** GVC Reversion 2 builds from onBlockAdded, which protochunk writes do not run. */
public final class StructureMarkers1122 {
    private final Set<Block> markers = new HashSet<>();
    private final IdentityHashMap<ServerLevel, LinkedHashMap<ChunkPos, Scan>> pending = new IdentityHashMap<>();
    private boolean resolved;

    private static final class Scan {
        int retries;
        ArrayDeque<BlockPos> positions;
    }

    private StructureMarkers1122() {}

    public static void register(IEventBus bus) {
        var handler = new StructureMarkers1122();
        bus.addListener(handler::load);
        bus.addListener(handler::tick);
        bus.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                var queue = handler.pending.get(level);
                if (queue != null) queue.remove(e.getChunk().getPos());
            }
        });
        bus.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) handler.pending.remove(level);
        });
    }

    private void load(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var dim = level.dimension();
        if (dim != Level.OVERWORLD && dim != Level.NETHER && dim != Level.END) return;
        if (!resolved) {
            for (var id : BuiltInRegistries.BLOCK.keySet()) {
                if (id.getNamespace().equals("gvcr2") && id.getPath().startsWith("gvcr2_block_building_")
                        && !id.getPath().endsWith("_chest")) markers.add(BuiltInRegistries.BLOCK.get(id));
            }
            resolved = true;
        }
        if (!markers.isEmpty()) pending.computeIfAbsent(level, ignored -> new LinkedHashMap<>())
                .put(event.getChunk().getPos(), new Scan());
    }

    private void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var queue = pending.get(level);
        if (queue == null || level.players().isEmpty()) return;
        for (int budget = Math.min(32, queue.size()); budget > 0 && !queue.isEmpty(); budget--) {
            var next = queue.pollFirstEntry();
            var key = next.getKey();
            var scan = next.getValue();
            var chunk = level.getChunkSource().getChunkNow(key.x, key.z);
            if (chunk == null) {
                if (++scan.retries <= 5) queue.put(key, scan);
                continue;
            }
            if (scan.positions == null) scan.positions = find(chunk);
            while (!scan.positions.isEmpty()) {
                var pos = scan.positions.removeFirst();
                var state = chunk.getBlockState(pos);
                if (!markers.contains(state.getBlock())) continue;
                if (!scan.positions.isEmpty()) queue.put(key, scan);
                // Replay only the missed callback, never delete a marker or overwrite a generated structure.
                state.onPlace(level, pos, Blocks.AIR.defaultBlockState(), false);
                if (level.getBlockState(pos).is(state.getBlock()))
                    LoggerFactory.getLogger("LegacyConnector/StructureMarkers").warn("Unresolved marker at {}", pos);
                return;
            }
        }
    }

    private ArrayDeque<BlockPos> find(LevelChunk chunk) {
        var result = new ArrayDeque<BlockPos>();
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            var section = sections[i];
            if (!section.maybeHas(state -> markers.contains(state.getBlock()))) continue;
            int baseY = chunk.getMinBuildHeight() + i * 16;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                if (markers.contains(section.getBlockState(x, y, z).getBlock()))
                    result.add(chunk.getPos().getBlockAt(x, baseY + y, z));
            }
        }
        return result;
    }
}
