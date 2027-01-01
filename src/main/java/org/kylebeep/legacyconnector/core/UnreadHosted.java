package org.kylebeep.legacyconnector.core;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.slf4j.LoggerFactory;

/**
 * Block entities and entities of translated mods whose own loading throws. 1.21.1 logs it and goes on without the object, and the next save of the chunk
 * is without its data. Here the saved data is kept, and read again at every load, so that a fixed build finds it. Never for other mods.
 */
public final class UnreadHosted {
    /** Beside a block entity's own saved data in a chunk: the data that could not be read. */
    public static final String KEY = "legacyconnector_unread";
    /** Beside it: what stand-ins held when the data could be read again. */
    public static final String DISPLACED_KEY = "legacyconnector_unread_displaced";
    /** Under this key of a marker entity's persistent data: the entity it stands for. */
    public static final String ENTITY_KEY = "legacyconnector_unread_entity";
    /** Beside {@link #ENTITY_KEY} on a marker that stands for an entity whose mod was missing when its old chunk was upgraded ({@link EntityUpgrade}). */
    public static final String MISSING_KEY = "legacyconnector_missing_mod";

    /** Beside {@link #ENTITY_KEY} on a marker that stands for an entity whose mod's class could not be constructed ({@link Unmade}). */
    public static final String UNMADE_KEY = "legacyconnector_unmade_entity";

    /** The host of an old mod's entity: it exists, and leaves the world with its first tick, also when the mod's own object could not be made. */
    public interface Unmade {
        /** Whether there is no object of the mod in it (on a client also until its spawn data arrived). */
        boolean legacyconnector$unmade();
    }

    private static boolean unmade(Entity entity) {
        return entity instanceof Unmade host && host.legacyconnector$unmade();
    }

    /** A block entity (all of them, by mixin) and what is kept with it. */
    public interface Holder {
        /** @param original the data that could not be read (null: nothing), @param displaced shelved contents of stand-ins (null or empty: none) */
        void legacyconnector$keep(CompoundTag original, ListTag displaced);

        CompoundTag legacyconnector$original();

        ListTag legacyconnector$displaced();
    }

    /** What a saved tag with kept data turned into. {@code shelved}: the original loaded, and the stand-in's own contents were set aside now. */
    public record Loaded<T>(T value, CompoundTag original, ListTag displaced, boolean shelved) {}

    private static final ThreadLocal<Boolean> PROBING = new ThreadLocal<>();
    private static final ThreadLocal<Set<CompoundTag>> CHUNK_TAGS = new ThreadLocal<>();

    private UnreadHosted() {}

    private static ResourceLocation hosted(CompoundTag tag, Predicate<String> isHosted) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("id"));
        return id != null && isHosted.test(id.getNamespace()) ? id : null;
    }

    private static void report(ResourceLocation id, String where) {
        LegacyProblems.record(LegacyProblems.Kind.NBT_FAILURE, id.getNamespace(), id + " " + where, "could not be loaded; its saved data is kept");
        LoggerFactory.getLogger("LegacyConnector/SavedData").warn("{} at {} could not be loaded (see above); its saved data is kept as it is", id, where);
    }

    // ---- block entities: the tags ----

    public static boolean hasKept(CompoundTag tag) {
        return tag.contains(KEY, Tag.TAG_COMPOUND) || tag.contains(DISPLACED_KEY, Tag.TAG_LIST);
    }

    /**
     * Reads a saved tag that has kept data. The original goes first; if it throws again the stand-in's own data is read and the original stays beside it;
     * if that throws too, a fresh object keeps both. No key of ours reaches {@code load}.
     *
     * @param load        reads a tag, null when that fails
     * @param fresh       an empty object, or null when there is none
     * @param hasContents whether a stand-in's own data differs from an empty one
     */
    public static <T> Loaded<T> read(CompoundTag tag, Function<CompoundTag, T> load, Supplier<T> fresh, Predicate<CompoundTag> hasContents) {
        CompoundTag original = tag.contains(KEY, Tag.TAG_COMPOUND) ? tag.getCompound(KEY).copy() : null;
        ListTag displaced = tag.getList(DISPLACED_KEY, Tag.TAG_COMPOUND).copy();
        CompoundTag own = tag.copy();
        own.remove(KEY);
        own.remove(DISPLACED_KEY);
        if (original != null) {
            T value = load.apply(original.copy());
            if (value != null) {
                boolean shelve = hasContents.test(own);
                if (shelve) displaced.add(own);
                return new Loaded<>(value, null, displaced, shelve);
            }
        }
        T value = load.apply(own.copy());
        if (value != null) return new Loaded<>(value, original, displaced, false);
        if (original == null) original = own;
        else displaced.add(own);
        return new Loaded<>(fresh.get(), original, displaced, false);
    }

    /** Puts the kept data beside a block entity's own saved data. */
    public static CompoundTag write(CompoundTag tag, CompoundTag original, ListTag displaced) {
        if (original != null) tag.put(KEY, original.copy());
        if (displaced != null && !displaced.isEmpty()) tag.put(DISPLACED_KEY, displaced.copy());
        return tag;
    }

    // ---- block entities: the game ----

    /**
     * What a chunk saves for a block entity, with the kept data. Only here: not in {@code saveWithFullMetadata} and the other save methods, which also
     * fill client updates, dropped items and copies.
     */
    public static CompoundTag forChunk(CompoundTag saved, BlockEntity blockEntity) {
        if (!(blockEntity instanceof Holder)) return saved;
        CompoundTag original = ((Holder) blockEntity).legacyconnector$original();
        ListTag displaced = ((Holder) blockEntity).legacyconnector$displaced();
        if (original == null && (displaced == null || displaced.isEmpty())) return saved;
        if (saved != null) return write(saved, original, displaced);
        // the stand-in itself could not be written
        return original == null ? null : write(original.copy(), null, displaced);
    }

    private static BlockEntity fresh(BlockPos pos, BlockState state, CompoundTag tag, Predicate<String> isHosted) {
        ResourceLocation id = hosted(tag, isHosted);
        if (id == null) return null;
        var type = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null || !type.isValid(state)) return null;
        try {
            return type.create(pos, state);
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/SavedData").warn("No block entity could keep the data of {} at {}: {}", id, pos.toShortString(), e.toString());
            return null;
        }
    }

    /** What to have at {@code pos} after loading {@code tag} failed: a new block entity of its type that keeps the data, or null as before. */
    public static BlockEntity standIn(BlockPos pos, BlockState state, CompoundTag tag, Predicate<String> isHosted) {
        if (PROBING.get() != null) return null;
        BlockEntity fresh = fresh(pos, state, tag, isHosted);
        if (!(fresh instanceof Holder)) return null;
        ((Holder) fresh).legacyconnector$keep(tag.copy(), null);
        report(ResourceLocation.parse(tag.getString("id")), pos.toShortString());
        return fresh;
    }

    /** Loads a block entity from a tag that has kept data ({@link #read}). */
    public static BlockEntity loadKept(BlockPos pos, BlockState state, CompoundTag tag, HolderLookup.Provider registries, Predicate<String> isHosted) {
        Function<CompoundTag, BlockEntity> load = t -> {
            Boolean before = PROBING.get();
            PROBING.set(true);
            try {
                return BlockEntity.loadStatic(pos, state, t, registries);
            } finally {
                if (before == null) PROBING.remove();
            }
        };
        Predicate<CompoundTag> hasContents = own -> {
            BlockEntity empty = fresh(pos, state, own, isHosted);
            if (empty == null) return true;
            CompoundTag contents = own.copy();
            contents.remove("keepPacked");
            try {
                return !contents.equals(empty.saveWithFullMetadata(registries));
            } catch (RuntimeException | LinkageError e) {
                return true;
            }
        };
        Loaded<BlockEntity> loaded = read(tag, load, () -> fresh(pos, state, tag, isHosted), hasContents);
        if (!(loaded.value() instanceof Holder)) return loaded.value();
        ((Holder) loaded.value()).legacyconnector$keep(loaded.original(), loaded.displaced());
        if (loaded.original() != null && hosted(loaded.original(), isHosted) != null) {
            report(hosted(loaded.original(), isHosted), pos.toShortString());
        }
        if (loaded.shelved()) {
            LoggerFactory.getLogger("LegacyConnector/SavedData").warn("The data of {} at {} loads again. What the empty stand-in held in the meantime is not in it;"
                    + " it is kept in the chunk under {}", tag.getString("id"), pos.toShortString(), DISPLACED_KEY);
        }
        return loaded.value();
    }

    // ---- entities ----

    /**
     * Marks the tags of a chunk's saved entities (and their passengers) while {@code entities} reads them. Only those are replaced by a marker when they
     * fail: a spawner, /summon, a spawn egg or a structure keeps the mod's own behaviour.
     */
    public static <E> Stream<E> readingChunk(Stream<E> entities, List<? extends Tag> tags) {
        Set<CompoundTag> saved = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Tag tag : tags) collect(tag, saved);
        Spliterator<E> source = entities.spliterator();
        return StreamSupport.stream(new Spliterators.AbstractSpliterator<E>(source.estimateSize(), 0) {
            @Override
            public boolean tryAdvance(Consumer<? super E> action) {
                Set<CompoundTag> before = CHUNK_TAGS.get();
                CHUNK_TAGS.set(saved);
                try {
                    return source.tryAdvance(action);
                } finally {
                    if (before == null) CHUNK_TAGS.remove();
                    else CHUNK_TAGS.set(before);
                }
            }
        }, false);
    }

    private static void collect(Tag tag, Set<CompoundTag> into) {
        if (!(tag instanceof CompoundTag)) return;
        into.add((CompoundTag) tag);
        for (Tag passenger : ((CompoundTag) tag).getList("Passengers", Tag.TAG_COMPOUND)) collect(passenger, into);
    }

    /**
     * Makes a saved entity. An {@code Error} of a hosted mod's class becomes an exception, which the game catches for this entity alone: an error took all
     * entities of the chunk with it, and what came into the chunk after that was not saved either.
     */
    public static <T> T linking(CompoundTag tag, Supplier<T> create) {
        try {
            return create.get();
        } catch (LinkageError e) {
            if (!isSavedInChunk(tag) || hosted(tag, org.kylebeep.legacyconnector.api.internal.InPlaceMods::isContentNamespace) == null) throw e;
            throw new IllegalStateException("The class of " + tag.getString("id") + " does not work", e);
        }
    }

    /**
     * {@code load} brings what a player rode, with its riders, into the world, like a chunk's saved entities. A marker that took the place of the vehicle cannot
     * be mounted, and the game removes what it cannot put the player on: null is the answer for it, and it stays where it is.
     */
    public static Entity vehicle(CompoundTag tag, Supplier<Entity> load) {
        Set<CompoundTag> saved = Collections.newSetFromMap(new IdentityHashMap<>());
        collect(tag, saved);
        Set<CompoundTag> before = CHUNK_TAGS.get();
        CHUNK_TAGS.set(saved);
        Entity entity;
        try {
            entity = load.get();
        } finally {
            if (before == null) CHUNK_TAGS.remove();
            else CHUNK_TAGS.set(before);
        }
        return entity != null && entity.getType() == EntityType.MARKER && entity.getPersistentData().contains(ENTITY_KEY) ? null : entity;
    }

    /** Whether {@code tag} is one of the saved entities of a chunk that is being read. */
    public static boolean isSavedInChunk(CompoundTag tag) {
        Set<CompoundTag> saved = CHUNK_TAGS.get();
        return saved != null && saved.contains(tag);
    }

    /**
     * After an entity was loaded from {@code tag}: what failed is replaced by a marker (no tick, no model, no collision, so no code of the mod runs on a
     * half-read object) that keeps the data, and so is a host without the mod's object, which would be gone for good after a tick; a marker that keeps an entity which loads now is that entity again.
     */
    public static Optional<Entity> entity(Optional<Entity> loaded, CompoundTag tag, Level level, Predicate<String> isHosted) {
        boolean unmade = loaded.isPresent() && unmade(loaded.get());
        if (loaded.isPresent() && !unmade) {
            Entity entity = loaded.get();
            if (entity.getType() != EntityType.MARKER || !entity.getPersistentData().contains(ENTITY_KEY)) return loaded;
            CompoundTag kept = entity.getPersistentData().getCompound(ENTITY_KEY);
            if (hosted(kept, isHosted) == null && !entity.getPersistentData().getBoolean(MISSING_KEY)
                    && !entity.getPersistentData().getBoolean(UNMADE_KEY)) return loaded;
            try {
                Optional<Entity> again = EntityType.create(kept.copy(), level);
                return again.isPresent() && !unmade(again.get()) ? again : loaded;
            } catch (RuntimeException | LinkageError e) {
                return loaded;
            }
        }
        ResourceLocation id = unmade ? ResourceLocation.tryParse(tag.getString("id")) : hosted(tag, isHosted);
        if (id == null || !net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(id)) return loaded;
        Entity marker = EntityType.MARKER.create(level);
        if (marker == null) return loaded;
        ListTag pos = tag.getList("Pos", Tag.TAG_DOUBLE);
        marker.setPos(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2));
        if (tag.hasUUID("UUID")) marker.setUUID(tag.getUUID("UUID"));
        CompoundTag kept = tag.copy();
        kept.remove("Passengers"); // the riders are loaded, and saved, as entities of their own
        marker.getPersistentData().put(ENTITY_KEY, kept);
        if (unmade) marker.getPersistentData().putBoolean(UNMADE_KEY, true);
        report(id, marker.blockPosition().toShortString());
        return Optional.of(marker);
    }
}
