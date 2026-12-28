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
import net.minecraft.resources.Identifier;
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

    private static Identifier hosted(CompoundTag tag, Predicate<String> isHosted) {
        Identifier id = Identifier.tryParse(tag.getStringOr("id", ""));
        return id != null && isHosted.test(id.getNamespace()) ? id : null;
    }

    private static void report(Identifier id, String where) {
        LegacyProblems.record(LegacyProblems.Kind.NBT_FAILURE, id.getNamespace(), id + " " + where, "could not be loaded; its saved data is kept");
        LoggerFactory.getLogger("LegacyConnector/SavedData").warn("{} at {} could not be loaded (see above); its saved data is kept as it is", id, where);
    }

    // ---- block entities: the tags ----

    public static boolean hasKept(CompoundTag tag) {
        return org.kylebeep.legacyconnector.core.OldNbt.contains(tag, KEY, Tag.TAG_COMPOUND) || org.kylebeep.legacyconnector.core.OldNbt.contains(tag, DISPLACED_KEY, Tag.TAG_LIST);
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
        CompoundTag original = org.kylebeep.legacyconnector.core.OldNbt.contains(tag, KEY, Tag.TAG_COMPOUND) ? tag.getCompoundOrEmpty(KEY).copy() : null;
        ListTag displaced = org.kylebeep.legacyconnector.core.OldNbt.list(tag, DISPLACED_KEY, Tag.TAG_COMPOUND).copy();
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
        Identifier id = hosted(tag, isHosted);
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
        report(Identifier.parse(tag.getStringOr("id", "")), pos.toShortString());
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
                    + " it is kept in the chunk under {}", tag.getStringOr("id", ""), pos.toShortString(), DISPLACED_KEY);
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
        for (Tag passenger : org.kylebeep.legacyconnector.core.OldNbt.list(((CompoundTag) tag), "Passengers", Tag.TAG_COMPOUND)) collect(passenger, into);
    }

    /** Whether {@code tag} is one of the saved entities of a chunk that is being read. */
    public static boolean isSavedInChunk(CompoundTag tag) {
        Set<CompoundTag> saved = CHUNK_TAGS.get();
        return saved != null && saved.contains(tag);
    }

    /**
     * After an entity was loaded from {@code tag}: what failed is replaced by a marker (no tick, no model, no collision, so no code of the mod runs on a
     * half-read object) that keeps the data, and a marker that keeps an entity which loads now is that entity again.
     */
    public static Optional<Entity> entity(Optional<Entity> loaded, CompoundTag tag, Level level, Predicate<String> isHosted) {
        if (loaded.isPresent()) {
            Entity entity = loaded.get();
            if (entity.getType() != EntityType.MARKER || !entity.getPersistentData().contains(ENTITY_KEY)) return loaded;
            CompoundTag kept = entity.getPersistentData().getCompoundOrEmpty(ENTITY_KEY);
            if (hosted(kept, isHosted) == null && !entity.getPersistentData().getBooleanOr(MISSING_KEY, false)) return loaded;
            try {
                Optional<Entity> again = EntityType.create(kept.copy(), level);
                return again.isPresent() ? again : loaded;
            } catch (RuntimeException | LinkageError e) {
                return loaded;
            }
        }
        Identifier id = hosted(tag, isHosted);
        if (id == null || !net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(id)) return loaded;
        Entity marker = EntityType.MARKER.create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
        if (marker == null) return loaded;
        ListTag pos = org.kylebeep.legacyconnector.core.OldNbt.list(tag, "Pos", Tag.TAG_DOUBLE);
        marker.setPos(pos.getDoubleOr(0, 0.0), pos.getDoubleOr(1, 0.0), pos.getDoubleOr(2, 0.0));
        if (org.kylebeep.legacyconnector.core.OldNbt.hasUuid(tag, "UUID")) marker.setUUID(org.kylebeep.legacyconnector.core.OldNbt.uuid(tag, "UUID"));
        CompoundTag kept = tag.copy();
        kept.remove("Passengers"); // the riders are loaded, and saved, as entities of their own
        marker.getPersistentData().put(ENTITY_KEY, kept);
        report(id, marker.blockPosition().toShortString());
        return Optional.of(marker);
    }
}
