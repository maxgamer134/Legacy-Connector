package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.lang.invoke.MethodHandle;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat;

/**
 * 1.16's {@code WorldSavedData}: built with its file name, filled by its own {@code load(CompoundTag)} after the storage made it from a supplier
 * ({@code computeIfAbsent(Supplier, String)}, {@code get(Supplier, String)}), and stored under its own name ({@code set(data)}). 1.17 builds it without a
 * name, from a loader function. The loader drops the name from the constructor and keeps it here (post hook {@link #named}); the storage calls make a
 * loader that calls the mod's {@code load}, and go through the 1.20.1 layer's helpers to 1.21.1's {@code SavedData.Factory}.
 */
public final class Saved1165 {
    private Saved1165() {}

    private static final Map<Object, String> NAMES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Class<?>, MethodHandle> LOADS = new ConcurrentHashMap<>();

    /** After {@code super(name)}: the name the 1.16 data was built with. */
    public static void named(Object data, Object name) {
        if (name instanceof String s) NAMES.put(data, s);
    }

    public static <T extends SavedData> T computeIfAbsent(SavedDataStorage storage, Supplier<T> factory, String name) {
        return MiscCompat.computeIfAbsent(storage, loader(factory), factory, name);
    }

    public static <T extends SavedData> T get(SavedDataStorage storage, Supplier<T> factory, String name) {
        return RoundCompat.getSavedData(storage, loader(factory), name);
    }

    /** {@code set(data)}: stored under the name it was built with. */
    public static void set(SavedDataStorage storage, SavedData data) {
        String name = NAMES.get(data);
        if (name == null) throw new IllegalStateException("Saved data without the name it was built with: " + data.getClass().getName());
        storage.set(name, data);
    }

    private static <T extends SavedData> Function<CompoundTag, T> loader(Supplier<T> factory) {
        return tag -> {
            T data = factory.get();
            load(data, tag);
            return data;
        };
    }

    /**
     * {@code data.load(tag)} called on a saved data (1.16's {@code WorldSavedData.load}, which 1.21.1's {@code SavedData} lacks): the data's own
     * {@code load} (mods reload their data from a sync packet or an import).
     */
    public static void loadData(SavedData data, CompoundTag tag) {
        load(data, tag);
    }

    /**
     * 1.16's {@code readTagFromDisk(name, version)} read a mod's file through the one generic SAVED_DATA fix type, whose fixes target vanilla's saved-data
     * layouts. 1.21.1 split that type per vanilla file and reads a file unfixed when given none, which is how a mod's own file reads here.
     */
    public static DataFixTypes noFix() {
        return null;
    }

    /**
     * {@code data.getId()}: the name the data is saved under. A mod's data was built with it ({@link #named}); data the game made (maps, raids) is
     * looked up by its value in the server's storages, as 1.16 kept the name in the data itself. Null when no storage holds it (1.16 had no such data).
     */
    public static String getId(SavedData data) {
        String name = NAMES.get(data);
        if (name != null) return name;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        for (var level : server.getAllLevels()) {
            for (Map.Entry<String, SavedData> e : cache(level.getDataStorage()).entrySet()) {
                if (e.getValue() == data) return e.getKey();
            }
        }
        return null;
    }

    private static volatile java.lang.reflect.Field cacheField;

    @SuppressWarnings("unchecked")
    private static Map<String, SavedData> cache(SavedDataStorage storage) {
        try {
            java.lang.reflect.Field f = cacheField;
            if (f == null) {
                for (java.lang.reflect.Field c : SavedDataStorage.class.getDeclaredFields()) {
                    if (Map.class.isAssignableFrom(c.getType()) && !java.lang.reflect.Modifier.isStatic(c.getModifiers())) {
                        c.setAccessible(true);
                        f = cacheField = c;
                        break;
                    }
                }
            }
            return f == null ? Map.of() : (Map<String, SavedData>) f.get(storage);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return Map.of();
        }
    }

    /** The mod's {@code load(CompoundTag)} (1.16's abstract {@code WorldSavedData.load}; 1.21.1's {@code SavedData} has no such method). */
    private static void load(Object data, CompoundTag tag) {
        MethodHandle m = LOADS.computeIfAbsent(data.getClass(), c -> {
            OwnMethods1201.Own own = OwnMethods1201.nearest(c, k -> true, "load", void.class, CompoundTag.class);
            if (own == null) throw new IllegalStateException("Saved data class without load(CompoundTag): " + c.getName());
            return own.handle();
        });
        try {
            m.invoke(data, tag);
        } catch (Throwable e) {
            throw new IllegalStateException("Could not load saved data " + data.getClass().getName(), e);
        }
    }
}
