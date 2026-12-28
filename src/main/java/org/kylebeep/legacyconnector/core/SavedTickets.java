package org.kylebeep.legacyconnector.core;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

/**
 * One level's chunk loading tickets of one legacy version, as saved data in a file of that version. Earlier builds used one file for all: with
 * mods of two versions installed the second one to open it failed. That file is read once, when a version has none of its own yet, for the tickets
 * that are its own mods', and is left as it is.
 */
public final class SavedTickets extends SavedData {
    static final String SHARED = "legacyconnector_forced_chunk_tickets";
    /** The only version that wrote the marker below into the shared file. */
    private static final String MARKED = "1.7.10";
    /** Written by 1.7.10 since its chunks are NeoForge forced chunks; older saves held them in the vanilla forced chunk list. */
    private static final String NATIVE = "native";
    /** In a version's own file that still holds what the shared file said (see {@link #save}). */
    private static final String FROM_SHARED = "shared";
    /** The mods of each version that registered a loading callback. */
    private static final Map<String, Set<String>> OWNERS = new ConcurrentHashMap<>();

    private final Supplier<ListTag> live;
    private CompoundTag loaded;
    private boolean shared;

    private SavedTickets(CompoundTag loaded, Supplier<ListTag> live) {
        this.loaded = loaded;
        this.live = live;
        this.shared = loaded != null && loaded.getBooleanOr(FROM_SHARED, false);
    }

    /** {@code version}'s mod {@code mod} takes back the tickets saved under its id. */
    public static void owner(String version, String mod) {
        OWNERS.computeIfAbsent(version, k -> ConcurrentHashMap.newKeySet()).add(mod);
    }

    static String file(String version) {
        return SHARED + "_" + version.replace('.', '_');
    }

    /** The tickets of {@code version} in {@code storage}; {@code live} lists them as they are when the level is saved. */
    public static SavedTickets open(DimensionDataStorage storage, String version, Supplier<ListTag> live) {
        SavedTickets own = storage.get(factory(live), file(version));
        if (own != null) return own;
        SavedTickets old = storage.get(factory(ListTag::new), SHARED);
        own = new SavedTickets(old == null || old.loaded == null ? null : old.loaded.copy(), live);
        own.shared = own.loaded != null;
        if (own.shared) own.setDirty(); // the version has a file of its own from now on: a ticket released later does not come back from the shared one
        storage.set(file(version), own);
        return own;
    }

    private static Factory<SavedTickets> factory(Supplier<ListTag> live) {
        return new Factory<>(() -> new SavedTickets(null, live), (tag, registries) -> new SavedTickets(tag, live), null);
    }

    /** Whether the tickets read back were saved with their chunks in the vanilla forced chunk list (asked before {@link #take}). */
    public boolean inVanillaList() {
        return loaded != null && !loaded.getBooleanOr(NATIVE, false);
    }

    /** The saved tickets of {@code version}'s mods, once; the mods of every version have registered their callbacks by now. */
    public ListTag take(String version) {
        CompoundTag tag = loaded;
        loaded = null;
        if (tag == null) return new ListTag();
        ListTag all = org.kylebeep.legacyconnector.core.OldNbt.list(tag, "tickets", Tag.TAG_COMPOUND);
        if (!shared) return all;
        if (tag.getBooleanOr(NATIVE, false)) return version.equals(MARKED) ? all : new ListTag();
        ListTag out = new ListTag();
        for (int i = 0; i < all.size(); i++) {
            CompoundTag ticket = all.getCompoundOrEmpty(i);
            if (version.equals(ownerOf(ticket.getStringOr("mod", "")))) out.add(ticket);
        }
        return out;
    }

    /** The version whose mod a ticket without the marker is; a mod installed for two versions is the one that never wrote the marker. */
    private static String ownerOf(String mod) {
        String found = null;
        for (var e : OWNERS.entrySet()) {
            if (e.getValue().contains(mod) && (found == null || found.equals(MARKED))) found = e.getKey();
        }
        return found;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        // saved before the tickets were handed back (a stop while the server starts): what was read stays
        if (loaded != null) {
            CompoundTag kept = loaded.copy();
            if (shared) kept.putBoolean(FROM_SHARED, true);
            return kept;
        }
        tag.put("tickets", live.get());
        tag.putBoolean(NATIVE, true);
        return tag;
    }
}
