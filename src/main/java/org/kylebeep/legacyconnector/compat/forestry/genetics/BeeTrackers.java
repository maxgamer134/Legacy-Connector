package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.mojang.authlib.GameProfile;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.forestry.api.apiculture.IApiaristTracker;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldSavedData;
import legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage;
import org.kylebeep.legacyconnector.core.SavedDataFiles;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/**
 * What each player found out about bees, under the names Forestry kept it in ({@code ApiaristTracker.<player>}; {@code common} holds the beekeeping mode).
 * Today's Forestry keeps its own discoveries under the same names, written in another way: the files here are {@code data/legacy_ApiaristTracker.<player>.dat},
 * and those of a world from the old game are renamed to that before today's Forestry could write over them. A client of another one's server has them in memory until it leaves.
 */
final class BeeTrackers {
    /** One of those files. */
    static final class Saved extends WorldSavedData {
        private volatile Supplier<ModernTracker> modern = () -> null;
        final Mutations.Tracker tracker = new Mutations.Tracker(this::markDirty, () -> modern.get());

        public Saved(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            tracker.decodeFromNBT(tag);
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            tracker.encodeToNBT(tag);
        }
    }

    private final Map<String, Saved> inMemory = new HashMap<>();
    private final Supplier<MapStorage> files;
    private final Function<GameProfile, ModernTracker> modern;

    /** @param left what else is of the world that was left */
    BeeTrackers(Runnable left) {
        this(left, BeeTrackers::worldFiles, ModernTracker::of);
    }

    BeeTrackers(Runnable left, Supplier<MapStorage> files) {
        this(left, files, p -> null);
    }

    BeeTrackers(Runnable left, Supplier<MapStorage> files, Function<GameProfile, ModernTracker> modern) {
        this.files = files;
        this.modern = modern;
        SavedDataFiles.usedByModernMod("ApiaristTracker");
        SavedDataFiles.usedByModernMod("ArboristTracker"); // the trees': no root for them here, but an old world's file is not to be written over
        WorldStateReset.onWorldLeft(() -> {
            synchronized (this) {
                inMemory.clear();
            }
            left.run();
        });
    }

    /** All dimensions share the overworld's; a single player's client asks its own server's, which it was sent in the old game. */
    private static MapStorage worldFiles() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        var overworld = server == null ? null : server.overworld();
        return overworld == null ? null : World.mcc$get$mapStorage(World.mcc$wrap(overworld));
    }

    IApiaristTracker of(GameProfile player) {
        String name = "ApiaristTracker." + (player == null ? "common" : player.getId());
        MapStorage storage = files.get();
        Saved saved;
        if (storage == null) {
            synchronized (this) {
                saved = inMemory.computeIfAbsent(name, Saved::new);
            }
        } else {
            saved = storage.mcc$one(name, () -> {
                if (storage.loadData(Saved.class, name) instanceof Saved known) return known;
                Saved fresh = new Saved(name);
                storage.setData(name, fresh);
                return fresh;
            });
        }
        saved.tracker.player = player;
        saved.modern = () -> modern.apply(player);
        return saved.tracker;
    }
}
