package org.kylebeep.legacyconnector.v1_12_2.bridge;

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
import net.neoforged.neoforge.event.level.LevelEvent;
import org.slf4j.LoggerFactory;

/**
 * {@code WorldProvider.canDropChunk}: 1.12.2 asked a world's provider before it dropped a chunk, and a dimension said no to keep one loaded. The host
 * decides by tickets alone, so once a second a mod's provider that overrides it is asked about the loaded chunks of its dimension, and a refused one
 * holds a ticket of its own ({@link ChunkKeeper1122}). The ticket has no distance: the chunk stays, and loads no other that would be asked in turn.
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
        final ChunkKeeper1122 keeper = new ChunkKeeper1122();
        int ticks;
    }

    /** Server thread only. Dimensions of mods: the game's own have the layer's providers, which have nothing to say. */
    private static final Map<ServerLevel, Chunks> LEVELS = new WeakHashMap<>();

    private ChunkKeep1122() {}

    static void register(IEventBus bus) {
        bus.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level && !level.dimension().location().getNamespace().equals("minecraft"))
                LEVELS.computeIfAbsent(level, k -> new Chunks()).keeper.loaded(e.getChunk().getPos().toLong());
        });
        bus.addListener((ChunkEvent.Unload e) -> {
            if (!(e.getLevel() instanceof ServerLevel level)) return;
            Chunks chunks = LEVELS.get(level);
            if (chunks != null) chunks.keeper.unloaded(e.getChunk().getPos().toLong());
        });
        bus.addListener((LevelEvent.Unload e) -> {
            if (!(e.getLevel() instanceof ServerLevel level)) return;
            Chunks chunks = LEVELS.remove(level);
            if (chunks != null) chunks.keeper.close(tickets(level));
        });
    }

    private static ChunkKeeper1122.Tickets tickets(ServerLevel level) {
        return new ChunkKeeper1122.Tickets() {
            @Override
            public void hold(long at) {
                ChunkPos pos = new ChunkPos(at);
                level.getChunkSource().addRegionTicket(KEPT, pos, 0, pos);
            }

            @Override
            public void release(long at) {
                ChunkPos pos = new ChunkPos(at);
                level.getChunkSource().removeRegionTicket(KEPT, pos, 0, pos);
            }
        };
    }

    static void tick(ServerLevel level, World world) {
        Chunks chunks = LEVELS.get(level);
        if (chunks == null || ++chunks.ticks % 20 != 0) return;
        WorldProvider provider = World.mcc$get$provider(world);
        if (provider == null || !ASKS.get(provider.getClass())) return;
        try {
            if (chunks.keeper.pass(at -> provider.canDropChunk(ChunkPos.getX(at), ChunkPos.getZ(at)), tickets(level)))
                LoggerFactory.getLogger("LegacyConnector/ChunkKeep").warn("{} refuses to drop more than {} chunks: the rest of {} unload as usual",
                        provider.getClass().getName(), ChunkKeeper1122.MOST, level.dimension().location());
        } catch (RuntimeException | LinkageError e) {
            chunks.ticks = Integer.MIN_VALUE; // not asked again for a long time
            LoggerFactory.getLogger("LegacyConnector/ChunkKeep").error("The world provider {} failed on canDropChunk", provider.getClass().getName(), e);
        }
    }
}
