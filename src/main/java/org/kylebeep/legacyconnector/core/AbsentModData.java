package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/**
 * Data a mod attached to an entity, kept while the mod is missing. Forge rewrote an entity's attached data from what was there: taking a mod out for one
 * session lost a player's progress in it. Here it is put aside in the entity's persistent data, goes to the respawned player, and is given back when the
 * capability or extended property is there again.
 */
public final class AbsentModData {
    /** In the persistent data: {@code caps} and {@code extended} hold what is put aside, {@code owners} the keys each extended property wrote. */
    public static final String KEY = "LegacyConnectorAbsent";
    private static final String CAPS = "caps", EXTENDED = "extended", OWNERS = "owners";

    private static volatile boolean cloning;

    private AbsentModData() {}

    /**
     * Whether the mod of this id is there to read its data: installed (yes where nothing can tell, as in unit tests) and loaded in full. A mod that failed,
     * or lost a part of its loading, keeps its container and may not have attached what it attaches otherwise: it counts as missing.
     */
    public static boolean installed(String modId) {
        var record = LegacyMods.find(modId);
        if (record != null && LegacyLifecycle.isIncomplete(record)) return false;
        if (org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.failed().containsKey(modId)) return false;
        var mods = net.neoforged.fml.ModList.get();
        return mods == null || mods.isLoaded(modId);
    }

    /** Whether something is put aside: an entity whose own saved data has nothing may still have data to get back. */
    public static boolean any(CompoundTag persistent) {
        return persistent.contains(KEY, Tag.TAG_COMPOUND);
    }

    /**
     * {@code saved} is the capability data by provider name, {@code attached} the names that have a provider now. Returns the data to read: with what was
     * put aside for a provider that is back. An entry without a provider whose mod is not installed is put aside.
     */
    public static CompoundTag caps(CompoundTag persistent, CompoundTag saved, Collection<String> attached, Predicate<String> installed) {
        CompoundTag all = persistent.getCompound(KEY);
        CompoundTag aside = all.getCompound(CAPS);
        CompoundTag read = saved;
        for (String name : new ArrayList<>(aside.getAllKeys())) {
            if (!attached.contains(name)) continue;
            if (!read.contains(name)) {
                if (read == saved) read = saved.copy();
                read.put(name, aside.get(name).copy());
            }
            aside.remove(name);
        }
        for (String name : saved.getAllKeys()) {
            int colon = name.indexOf(':');
            if (colon > 0 && !attached.contains(name) && !installed.test(name.substring(0, colon))) aside.put(name, saved.get(name).copy());
        }
        store(persistent, all, CAPS, aside);
        return read;
    }

    /**
     * The entries of {@code saved} (capability data by provider name) that have no provider among {@code attached} and whose mod is missing: an object
     * writes them again with its own, where Forge wrote only what had a provider. For block entities, chunks and stacks, which live on as one object.
     */
    public static CompoundTag unattached(CompoundTag saved, Collection<String> attached) {
        return unattached(saved, attached, AbsentModData::installed);
    }

    /** {@link #unattached(CompoundTag, Collection)}: {@code installed} tells whether a mod is there and had its turn to attach. */
    public static CompoundTag unattached(CompoundTag saved, Collection<String> attached, Predicate<String> installed) {
        CompoundTag out = new CompoundTag();
        for (String name : saved.getAllKeys()) {
            int colon = name.indexOf(':');
            if (colon > 0 && !attached.contains(name) && !installed.test(name.substring(0, colon))) out.put(name, saved.get(name).copy());
        }
        return out;
    }

    /**
     * {@link #caps} for extended properties, which share one tag: {@code registered} are the ids there now. Keys of a property that is not there are put
     * aside under its id.
     */
    public static CompoundTag extended(CompoundTag persistent, CompoundTag saved, Collection<String> registered) {
        CompoundTag all = persistent.getCompound(KEY);
        CompoundTag aside = all.getCompound(EXTENDED), owners = all.getCompound(OWNERS);
        CompoundTag read = saved;
        for (String id : new ArrayList<>(aside.getAllKeys())) {
            if (!registered.contains(id)) continue;
            CompoundTag data = aside.getCompound(id);
            for (String k : data.getAllKeys()) {
                if (read.contains(k)) continue;
                if (read == saved) read = saved.copy();
                read.put(k, data.get(k).copy());
            }
            aside.remove(id);
        }
        for (String id : owners.getAllKeys()) {
            if (registered.contains(id)) continue;
            CompoundTag data = new CompoundTag();
            for (Tag k : owners.getList(id, Tag.TAG_STRING)) {
                if (saved.contains(k.getAsString())) data.put(k.getAsString(), saved.get(k.getAsString()).copy());
            }
            if (!data.isEmpty()) aside.put(id, data);
        }
        store(persistent, all, EXTENDED, aside);
        return read;
    }

    /**
     * The extended property {@code id} is there and saved, writing {@code keys}, which may be none. An older copy put aside under its id is gone with that:
     * a mod that registers its properties late (on join, at first use) finds the copy made again at every load, and it must never come back over what the
     * mod has saved since, a reset included.
     */
    public static void wrote(CompoundTag persistent, String id, Collection<String> keys) {
        CompoundTag all = persistent.getCompound(KEY);
        CompoundTag aside = all.getCompound(EXTENDED);
        if (aside.contains(id)) {
            aside.remove(id);
            store(persistent, all, EXTENDED, aside);
            all = persistent.getCompound(KEY);
        }
        CompoundTag owners = all.getCompound(OWNERS);
        if (keys.isEmpty() && !owners.contains(id)) return;
        if (keys.isEmpty()) {
            owners.remove(id);
        } else {
            ListTag list = new ListTag();
            keys.stream().sorted().forEach(k -> list.add(StringTag.valueOf(k)));
            owners.put(id, list);
        }
        store(persistent, all, OWNERS, owners);
    }

    private static void store(CompoundTag persistent, CompoundTag all, String part, CompoundTag value) {
        if (value.isEmpty()) all.remove(part);
        else all.put(part, value);
        if (all.isEmpty()) {
            persistent.remove(KEY);
            return;
        }
        persistent.put(KEY, all);
        if (!cloning && all.contains(CAPS) | all.contains(EXTENDED)) keepThroughRespawn();
    }

    private static synchronized void keepThroughRespawn() {
        if (cloning || net.neoforged.fml.ModList.get() == null) return;
        cloning = true;
        // a respawned player is a new object: the game copies only PlayerPersisted
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone e) ->
                carry(e.getOriginal().getPersistentData(), e.getEntity().getPersistentData()));
    }

    static void carry(CompoundTag from, CompoundTag to) {
        if (any(from) && !any(to)) to.put(KEY, from.getCompound(KEY).copy());
    }
}
