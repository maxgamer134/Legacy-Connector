package org.kylebeep.legacyconnector.v1_12_2.bridge;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.Comparator;
import java.util.Map;
import java.util.WeakHashMap;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.slf4j.LoggerFactory;

/**
 * {@code WorldProvider.canDropChunk}: 1.12.2 asked a world's provider before it dropped a chunk, and a dimension said no to keep one loaded. The host
 * decides by tickets alone, so once a second a mod's provider that overrides it is asked about the loaded chunks of its dimension, and a refused one
 * holds a ticket of its own. The ticket has no distance: the chunk stays, and loads no other that would be asked in turn.
 */
final class ChunkKeep1122 {
    private static final TicketType<ChunkPos> KEPT = TicketType.create("legacyconnector_kept", Comparator.comparingLong(ChunkPos::toLong));

    /** Whether a class between the provider and the layer's own says something itself. */
    private static final ClassValue<Boolean> ASKS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
                try {
                    c.getDeclaredMethod("canDropChunk", int.class, int.class);
                    return true;
                } catch (NoSuchMethodException e) {
                    // the class above
                } catch (LinkageError e) {
                    return false;
                }
            }
            return false;
        }
    };

    private static final class Chunks {
        final LongSet loaded = new LongOpenHashSet();
        final LongSet kept = new LongOpenHashSet();
        int ticks;
    }

    /** Server thread only. Dimensions of mods: the game's own have the layer's providers, which have nothing to say. */
    private static final Map<ServerLevel, Chunks> LEVELS = new WeakHashMap<>();

    private ChunkKeep1122() {}

    static void register(IEventBus bus) {
        bus.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level && !level.dimension().location().getNamespace().equals("minecraft"))
                LEVELS.computeIfAbsent(level, k -> new Chunks()).loaded.add(e.getChunk().getPos().toLong());
        });
        bus.addListener((ChunkEvent.Unload e) -> {
            if (!(e.getLevel() instanceof ServerLevel level)) return;
            Chunks chunks = LEVELS.get(level);
            if (chunks != null) chunks.loaded.remove(e.getChunk().getPos().toLong());
        });
    }

    static void tick(ServerLevel level, World world) {
        Chunks chunks = LEVELS.get(level);
        if (chunks == null || ++chunks.ticks % 20 != 0) return;
        WorldProvider provider = World.mcc$get$provider(world);
        if (provider == null || !ASKS.get(provider.getClass())) return;
        try {
            // a copy: a provider may load a chunk while it answers
            for (long at : chunks.loaded.toLongArray()) {
                ChunkPos pos = new ChunkPos(at);
                boolean keep = !provider.canDropChunk(pos.x, pos.z);
                if (keep && chunks.kept.add(at)) level.getChunkSource().addRegionTicket(KEPT, pos, 0, pos);
                else if (!keep && chunks.kept.remove(at)) level.getChunkSource().removeRegionTicket(KEPT, pos, 0, pos);
            }
        } catch (RuntimeException | LinkageError e) {
            chunks.ticks = Integer.MIN_VALUE; // not asked again for a long time
            LoggerFactory.getLogger("LegacyConnector/ChunkKeep").error("The world provider {} failed on canDropChunk", provider.getClass().getName(), e);
        }
    }
}
