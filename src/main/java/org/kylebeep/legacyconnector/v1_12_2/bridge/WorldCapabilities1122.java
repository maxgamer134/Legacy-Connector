package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.HashSet;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.kylebeep.legacyconnector.core.SavedDataFiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The capabilities of a world. Forge 1.10 to 1.12.2 gathered them while the world was made ({@code World.initCapabilities}: the provider's own and what
 * {@code AttachCapabilitiesEvent} attached) and kept them in {@code data/capabilities.dat} of the dimension, written at every save. That name belongs to
 * 1.20.1's mods here ({@code CapsSave1201}), so these have a file of their own, which starts with what Forge's file held. That file is looked for in the
 * folder the level's chunks are read from; the {@code DIM<id>} folder of a mod's dimension is not read, neither for its chunks nor for this.
 */
public final class WorldCapabilities1122 {
    public static final String FILE = "legacyconnector_capabilities_1122";
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldCapabilities");

    private WorldCapabilities1122() {}

    /** Where the capabilities of a level are saved; null for the client's levels and other mods' copies of a level, which 1.12 did not save either. */
    public static DimensionDataStorage storage(Level level) {
        return level instanceof ServerLevel server && !org.kylebeep.legacyconnector.core.VirtualLevels.isVirtual(level) && server.getChunkSource() != null
                ? server.getDataStorage() : null;
    }

    /** What an earlier view of the same level gathered, or null: its state is newer than the file. */
    public static CapabilityDispatcher live(DimensionDataStorage storage) {
        return storage != null && read(storage) instanceof Record record ? record.live : null;
    }

    /** Asks the world's provider and the mods; null when none has any. */
    public static CapabilityDispatcher gather(World world) {
        ICapabilityProvider parent = null;
        try {
            var provider = World.mcc$get$provider(world);
            if (provider != null) parent = provider.initCapabilities();
        } catch (RuntimeException | LinkageError e) {
            LOG.error("The world provider's capabilities could not be made", e);
        }
        var event = new AttachCapabilitiesEvent.World(world);
        try {
            MinecraftForge.EVENT_BUS.post(event);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("A mod failed to attach its capabilities to a world", e);
        }
        return event.getCapabilities().isEmpty() && parent == null ? null : new CapabilityDispatcher(event.getCapabilities(), parent);
    }

    /** Gives the capabilities their saved data, and has them saved from now on. */
    public static void restore(DimensionDataStorage storage, CapabilityDispatcher capabilities) {
        if (storage == null || capabilities == null) return;
        SavedData found = read(storage);
        if (found != null && !(found instanceof Record)) {
            LOG.error("The saved data {} belongs to {}: the capabilities 1.12.2 mods attach to this world are not saved", FILE, found.getClass().getName());
            return;
        }
        var record = (Record) found;
        if (record == null) {
            // none yet, or one the game could not read (it says so in the log, and would write over it)
            if (!SavedDataFiles.keepCopy(storage, FILE)) return;
            storage.set(FILE, record = new Record(new CompoundTag()));
        }
        record.attach(capabilities);
        legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage.mcc$capabilities(storage, capabilities);
    }

    private static SavedData read(DimensionDataStorage storage) {
        SavedDataFiles.adoptForgeCapabilities(storage, FILE);
        return storage.get(new SavedData.Factory<SavedData>(() -> new Record(new CompoundTag()), (tag, registries) -> new Record(tag), null), FILE);
    }

    /**
     * One dimension's capabilities by name. Data nobody attached a capability for (a mod taken out for a while) stays as it was read: different from Forge on
     * purpose, whose next save dropped it.
     */
    private static final class Record extends SavedData {
        private final CompoundTag saved;
        private final Set<String> reported = new HashSet<>();
        private CapabilityDispatcher live;

        Record(CompoundTag saved) {
            this.saved = saved.copy();
        }

        void attach(CapabilityDispatcher capabilities) {
            live = capabilities;
            var failed = capabilities.mcc$load((legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound) NBTBase.mcc$wrap(saved.copy(), null));
            if (failed != null) LOG.error("A world capability could not read its saved data, which stays in the file", failed);
        }

        /** Always written, as in Forge: a capability does not tell when it changes. Not touched while no mod attaches any. */
        @Override
        public boolean isDirty() {
            return live != null;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            if (live != null) {
                live.mcc$forEachSaved((name, data) -> {
                    try {
                        var written = data.get();
                        if (written != null) saved.put(name, written.mcc$modern().copy());
                    } catch (RuntimeException | LinkageError e) {
                        if (reported.add(name)) LOG.error("The world capability {} could not be saved; the file keeps its last data", name, e);
                    }
                });
            }
            return tag.merge(saved);
        }
    }
}
