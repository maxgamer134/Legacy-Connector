package org.kylebeep.legacyconnector.v1_13_2.migrate;

import java.util.function.Function;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.SavedDataStorage;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Dims1152;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyDimensionType1152;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Saved1165;

/**
 * 1.13.2's saved data calls: one storage for the world, every call naming the dimension whose {@code data} folder holds the file, and a loader that was
 * handed the name. Each dimension has its own storage now, with the same folders, so a 1.13.2 world's files are found where they are. A get answers
 * null when there is no file, as 1.13.2 did; the data's own {@code load} fills it. A client's world has no such storage: nothing is read or kept there.
 */
public final class Saved1132 {
    private Saved1132() {}

    /** {@code world.getSavedData(dimension, loader, name)}. */
    public static <T extends SavedData> T getSavedData(LevelAccessor world, LegacyDimensionType1152 dimension, Function<String, T> loader, String name) {
        ServerLevel level = level(world, dimension);
        return level == null ? null : Saved1165.get(level.getDataStorage(), () -> loader.apply(name), name);
    }

    /** {@code world.setSavedData(dimension, name, data)}. */
    public static void setSavedData(LevelAccessor world, LegacyDimensionType1152 dimension, String name, SavedData data) {
        ServerLevel level = level(world, dimension);
        if (level != null) level.getDataStorage().set(name, data);
    }

    /** {@code world.getSavedDataStorage()}. */
    public static SavedDataStorage storage(LevelAccessor world) {
        ServerLevel level = world instanceof ServerLevelAccessor server ? server.getLevel() : null;
        return level == null ? null : level.getDataStorage();
    }

    /** {@code storage.getSavedData(dimension, loader, name)}. */
    public static <T extends SavedData> T get(SavedDataStorage storage, LegacyDimensionType1152 dimension, Function<String, T> loader, String name) {
        return Saved1165.get(of(storage, dimension), () -> loader.apply(name), name);
    }

    /** {@code storage.setSavedData(dimension, name, data)}. */
    public static void set(SavedDataStorage storage, LegacyDimensionType1152 dimension, String name, SavedData data) {
        of(storage, dimension).set(name, data);
    }

    private static ServerLevel level(LevelAccessor world, LegacyDimensionType1152 dimension) {
        if (!(world instanceof ServerLevelAccessor server)) return null;
        ServerLevel own = server.getLevel();
        ServerLevel named = dimension == null ? null : Dims1152.getLevel(own.getServer(), dimension);
        return named == null ? own : named;
    }

    private static SavedDataStorage of(SavedDataStorage given, LegacyDimensionType1152 dimension) {
        var server = ServerLifecycleHooks.getCurrentServer();
        ServerLevel level = server == null || dimension == null ? null : Dims1152.getLevel(server, dimension);
        return level == null ? given : level.getDataStorage();
    }
}
