package legacyconnector.v1_20_1;

import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityDispatcher;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.kylebeep.legacyconnector.core.SavedDataFiles;

/**
 * Saving of the capability providers mods attach through {@code AttachCapabilitiesEvent}, where Forge 1.20.1 kept it: {@code ForgeCaps} in the NBT of
 * entities, block entities and chunks, and {@code data/capabilities.dat} of each dimension for levels. Without it a mod's player data, or Thermal
 * Dynamics' duct grids (a level capability, #303), was gone after the world was reopened.
 */
public final class CapsSave1201 {
    private CapsSave1201() {
    }

    private static final String KEY = "ForgeCaps";
    private static final String FILE = "capabilities";
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201");
    private static volatile boolean active;

    /** Called once when 1.20.1 mods are present; until then the save hooks do nothing. */
    public static void enable(net.neoforged.bus.api.IEventBus gameBus) {
        active = true;
        org.kylebeep.legacyconnector.core.OldForgeStacks.enable();
        gameBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, CapsSave1201::onLevelLoad);
        // before every mod's listener: Forge read them while it read the chunk
        gameBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, CapsSave1201::onChunkLoad);
        gameBus.addListener(CapsSave1201::onChunkSave);
    }

    /** Adds the attached providers' data of an object to its save tag. */
    public static void save(Object object, CompoundTag tag) {
        if (!active || tag == null) return;
        CapabilityDispatcher saved = Caps1201.saved(object);
        CompoundTag absent = object instanceof net.minecraft.world.entity.Entity ? null : Caps1201.absent(object);
        if (saved == null && absent == null) return;
        CompoundTag caps = absent == null ? new CompoundTag() : absent.copy();
        if (saved != null) {
            Throwable failed = saved.mcc$save(caps);
            if (failed != null) warn("save", object, failed);
        }
        if (!caps.isEmpty()) tag.put(KEY, caps);
    }

    /** Attaches the providers of an object being loaded and gives them their saved data back. */
    public static void load(Object object, CompoundTag tag) {
        if (!active || tag == null) return;
        boolean aside = object instanceof net.minecraft.world.entity.Entity e && org.kylebeep.legacyconnector.core.AbsentModData.any(e.getPersistentData());
        if (!tag.contains(KEY, 10) && !aside) return;
        restore(object, tag.getCompound(KEY));
    }

    /** What a provider could not read is written again at the next save. */
    static void restore(Object object, CompoundTag caps) {
        try {
            Caps1201.attach(object);
            CapabilityDispatcher saved = Caps1201.saved(object);
            java.util.function.Predicate<String> installed = Caps1201.incomplete(object) ? id -> false : org.kylebeep.legacyconnector.core.AbsentModData::installed;
            if (object instanceof net.minecraft.world.entity.Entity entity) {
                // a missing mod's part is put aside: the next save writes only what has a provider
                caps = org.kylebeep.legacyconnector.core.AbsentModData.caps(entity.getPersistentData(), caps, saved == null ? java.util.Set.of() : saved.mcc$names(), installed);
            } else if (saved == null) {
                Caps1201.absent(object, org.kylebeep.legacyconnector.core.AbsentModData.unattached(caps, java.util.Set.of(), installed));
            }
            Throwable failed = saved == null ? null : saved.mcc$load(caps);
            if (failed != null) warn("load", object, failed);
        } catch (RuntimeException | LinkageError e) {
            warn("load", object, e);
        }
    }

    /** What was reported: every failure of its own is, once (one flag for all would let the first, harmless one hide another mod's lost data). */
    private static final java.util.Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Reports a failure (Forge 1.20.1 caught none of them). */
    static void warn(String what, Object object, Throwable e) {
        String subject = object instanceof net.minecraft.world.item.ItemStack stack ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()
                : object.getClass().getName();
        if (!WARNED.add(key(what, subject, e))) return;
        if (what.equals("attach")) LOG.warn("An AttachCapabilitiesEvent handler failed for {}", subject, e);
        else LOG.warn("Could not {} the attached capabilities of {}", what, subject, e);
    }

    /** The same failure: of the same kind of object, thrown at the same place. */
    static String key(String what, String subject, Throwable e) {
        StackTraceElement[] trace = e.getStackTrace();
        return what + ' ' + subject + ' ' + e.getClass().getName() + (trace.length == 0 ? "" : " " + trace[0]);
    }

    private static void onLevelLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Caps1201.attach(level);
        if (Caps1201.saved(level) == null) return;
        attachSaved(level, level.getDataStorage());
    }

    static void attachSaved(ServerLevel level, net.minecraft.world.level.storage.DimensionDataStorage storage) {
        // Forge 1.12.2's file has the same name: what it holds is 1.12.2's mods', and is put aside before this one is written over it
        SavedDataFiles.adoptForgeCapabilities(storage, org.kylebeep.legacyconnector.v1_12_2.bridge.WorldCapabilities1122.FILE);
        LevelCaps found = storage.get(new SavedData.Factory<>(() -> new LevelCaps(level), (tag, provider) -> {
            restore(level, tag);
            return new LevelCaps(level, tag);
        }), FILE);
        // the game takes a file it cannot read for a missing one, and the next save would write over it
        if (found == null) storage.set(FILE, SavedDataFiles.keepCopy(storage, FILE) ? new LevelCaps(level) : null);
    }

    private static void onChunkLoad(ChunkDataEvent.Load event) {
        if (event.getChunk() instanceof LevelChunk chunk) load(chunk, event.getData());
    }

    private static void onChunkSave(ChunkDataEvent.Save event) {
        if (event.getChunk() instanceof LevelChunk chunk && !event.getData().contains(KEY)) save(chunk, event.getData()); // there already: ChunkSerializerCaps1201Mixin
    }

    /**
     * The level's providers as saved data: always written, since the providers do not tell when they change. What a provider cannot write now, and data nobody
     * attached a provider for (a mod taken out for a while), stays as it was read; Forge's next save dropped the latter.
     */
    private static final class LevelCaps extends SavedData {
        private final ServerLevel level;
        private final CompoundTag last;

        LevelCaps(ServerLevel level) {
            this(level, new CompoundTag());
        }

        LevelCaps(ServerLevel level, CompoundTag last) {
            this.level = level;
            this.last = last.copy();
        }

        @Override
        public boolean isDirty() {
            return true;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            CapabilityDispatcher saved = Caps1201.saved(level);
            if (saved != null) {
                Throwable failed = saved.mcc$save(last);
                if (failed != null) warn("save", level, failed);
            }
            return tag.merge(last);
        }
    }
}
