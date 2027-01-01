package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Unit;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * What a 1.7.10 generator learns of the entities generators spawned. A generation region answers every search for entities with nothing, so a generator
 * that keeps one inhabitant at a fixed place ("none in this box: spawn one") spawned another for every chunk of the world. 1.7.10's world had them.
 *
 * <p>A search during generation is answered with the entities generators spawned since the server started. One that finds nothing is remembered; an entity
 * spawned for it past the region waits until its place is loaded (which 1.7.10 did) and is dropped when the same search finds one there after all: an
 * earlier session's.
 */
public final class GeneratedEntities1710 {
    /** So many are remembered per level; past that the oldest is forgotten. */
    static final int KEPT = 256;
    private static final int QUESTIONS = 16;
    private static final TicketType<Unit> PLACE = TicketType.create("legacyconnector_generated_entity", (a, b) -> 0, 600);

    /** A search a region could not answer. */
    record Question(Class<?> type, AABB box) {
        boolean asksFor(Entity entity, AABB at) {
            return type.isInstance(entity) && box.intersects(at);
        }
    }

    private record Waiting(ServerLevel level, Entity entity, Question question) {}

    private static final ThreadLocal<ArrayDeque<Question>> UNANSWERED = ThreadLocal.withInitial(ArrayDeque::new);
    private static final Map<Object, ArrayDeque<Entity>> KNOWN = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<Waiting> WAITING = new ConcurrentLinkedQueue<>();
    private static boolean installed;

    static {
        // an unloaded level and the entities made in it are not kept until the server stops
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(level -> {
            KNOWN.remove(level);
            WAITING.removeIf(w -> w.level == level);
        });
    }

    private GeneratedEntities1710() {}

    /** The legacy entities generators spawned that such a search finds; {@code level} is only a key here. */
    static List<Entity> search(Object level, Class<?> type, AABB box, Predicate<Entity> filter) {
        List<Entity> out = new ArrayList<>();
        Question question = new Question(type, box);
        var known = KNOWN.get(level);
        if (known != null) {
            synchronized (known) {
                known.removeIf(GeneratedEntities1710::gone);
                for (Entity e : known) if (question.asksFor(e, e.mcc$entity.getBoundingBox()) && (filter == null || filter.test(e))) out.add(e);
            }
        }
        if (out.isEmpty()) {
            var asked = UNANSWERED.get();
            asked.remove(question);
            if (asked.size() >= QUESTIONS) asked.removeFirst();
            asked.addLast(question);
        }
        return out;
    }

    /** Adds what a region's search missed ({@code out} holds what the region itself knows). */
    public static void answer(ServerLevel level, Class<?> type, AABB box, Predicate<Entity> filter, List<Object> out) {
        install();
        for (Entity e : search(level, type, box, filter)) if (!out.contains(e)) out.add(e);
    }

    /** The search that found nothing before the generator on this thread spawned the entity, or null. */
    static Question questionFor(Entity entity) {
        AABB at = entity.mcc$entity.getBoundingBox();
        for (Question q : UNANSWERED.get()) if (q.asksFor(entity, at)) return q;
        return null;
    }

    /** A generator spawned the entity into its region. */
    static void spawned(Object level, Entity entity) {
        if (questionFor(entity) != null) remember(level, entity);
    }

    /** A generator spawned the entity past its region, after a search found none there. False: nothing was asked, the caller adds it. */
    static boolean spawnedFar(ServerLevel level, Entity entity) {
        Question question = questionFor(entity);
        if (question == null) return false;
        remember(level, entity);
        WAITING.add(new Waiting(level, entity, question));
        return true;
    }

    private static void remember(Object level, Entity entity) {
        var known = KNOWN.computeIfAbsent(level, k -> new ArrayDeque<>());
        synchronized (known) {
            if (known.contains(entity)) return;
            if (known.size() >= KEPT) known.removeFirst();
            known.addLast(entity);
        }
    }

    /** Dead or taken away; one that was only unloaded with its chunk still exists. */
    private static boolean gone(Entity entity) {
        var reason = entity.mcc$entity.getRemovalReason();
        return reason != null && reason.shouldDestroy();
    }

    private static synchronized void install() {
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> settle());
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> {
            WAITING.clear(); // the next session's generators ask again
            KNOWN.clear();
        });
    }

    private static void settle() {
        for (int n = WAITING.size(); n > 0; n--) {
            Waiting w = WAITING.poll();
            if (w == null) return;
            var modern = w.entity.mcc$entity;
            if (modern.isRemoved()) continue;
            ChunkPos place = modern.chunkPosition();
            if (!w.level.areEntitiesLoaded(place.toLong())) {
                w.level.getChunkSource().addRegionTicket(PLACE, place, 0, Unit.INSTANCE);
                WAITING.add(w);
                continue;
            }
            List<Entity> there = new ArrayList<>();
            for (var e : w.level.getEntities(modern, w.question.box, e -> !e.isRemoved())) {
                Entity legacy = EntityBridge.wrap(e);
                if (w.question.type.isInstance(legacy)) there.add(legacy);
            }
            if (there.isEmpty()) {
                if (w.level.getEntity(modern.getUUID()) == null) w.level.addFreshEntity(modern);
            } else {
                var known = KNOWN.get(w.level);
                if (known != null) synchronized (known) {
                    known.remove(w.entity);
                }
                for (Entity e : there) remember(w.level, e);
            }
        }
    }
}
