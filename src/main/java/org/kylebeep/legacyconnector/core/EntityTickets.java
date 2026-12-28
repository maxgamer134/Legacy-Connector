package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.slf4j.LoggerFactory;

/**
 * Saved chunk loading tickets bound to an entity. Forge loaded the entity's chunk and bound it before the mod's callback ran; the game loads entities
 * after their chunk, some ticks later, so the ticket waits here with the chunk forced. A waiting ticket is saved again with its level.
 */
public final class EntityTickets {
    private static final int PATIENCE = 1200;

    private static final class Waiting {
        final ServerLevel level;
        final String version;
        final CompoundTag entry;
        final Consumer<Entity> found;
        final UUID owner = UUID.randomUUID();
        int ticks;

        Waiting(ServerLevel level, String version, CompoundTag entry, Consumer<Entity> found) {
            this.level = level;
            this.version = version;
            this.entry = entry;
            this.found = found;
        }

        void chunk(boolean add) {
            LegacyChunkLoading.force(level, owner, entry.getIntOr("chunkX", 0), entry.getIntOr("chunkZ", 0), add);
        }
    }

    private static final List<Waiting> WAITING = new ArrayList<>();
    private static boolean listening;

    private EntityTickets() {}

    public static synchronized void await(ServerLevel level, String version, CompoundTag entry, Consumer<Entity> found) {
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
                if (e.getLevel() instanceof ServerLevel s) tick(s);
            });
            NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> {
                synchronized (EntityTickets.class) {
                    WAITING.clear();
                }
            });
        }
        Waiting w = new Waiting(level, version, entry.copy(), found);
        WAITING.add(w);
        w.chunk(true);
    }

    /** Adds the tickets of {@code version} still waiting in {@code level} to what is saved. */
    public static synchronized void waiting(ServerLevel level, String version, ListTag out) {
        for (Waiting w : WAITING) if (w.level == level && w.version.equals(version)) out.add(w.entry.copy());
    }

    private static void tick(ServerLevel level) {
        List<Waiting> ready = new ArrayList<>(), late = new ArrayList<>();
        synchronized (EntityTickets.class) {
            if (WAITING.isEmpty()) return;
            WAITING.removeIf(w -> {
                if (w.level != level) return false;
                if (level.getEntity(org.kylebeep.legacyconnector.core.OldNbt.uuid(w.entry, "entity")) != null) return ready.add(w);
                return ++w.ticks > PATIENCE && late.add(w);
            });
        }
        for (Waiting w : ready) {
            try {
                w.found.accept(level.getEntity(org.kylebeep.legacyconnector.core.OldNbt.uuid(w.entry, "entity")));
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/ChunkLoading").error("A chunk loading ticket of {} could not be bound to its entity", w.entry.getStringOr("mod", ""), e);
            }
            w.chunk(false);
        }
        for (Waiting w : late) {
            // Forge dropped a ticket whose entity was gone as well
            LoggerFactory.getLogger("LegacyConnector/ChunkLoading").warn("The entity {} of a chunk loading ticket of {} did not appear; the ticket is dropped",
                    org.kylebeep.legacyconnector.core.OldNbt.uuid(w.entry, "entity"), w.entry.getStringOr("mod", ""));
            w.chunk(false);
        }
    }
}
