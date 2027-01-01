package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * 1.16's {@code MapData} as a base class. 1.17 made the map's constructor private and its centre, scale and flags final, so a mod's own map data
 * ({@code class X extends MapData { X(String name) { super(name); } }}) and its {@code setOrigin}/{@code load} had nothing to call. The layer's access
 * transformer opens the constructor and drops {@code final} from those fields (as 1.16 had them), so the 1.16 calls run on the 1.21.1 class itself:
 * the mod's subclass is still a {@code MapItemSavedData}, kept by name in the level's data storage like any 1.16 saved data ({@link Saved1165}).
 */
public final class MapData1165 {
    private MapData1165() {}

    /**
     * A 1.16 map item that overrides Forge's {@code getCustomMapData(stack, world)} (its own map data, kept under its own name): 1.16's
     * {@code FilledMapItem.inventoryTick} took the map from it, so the mod's map was updated and sent while held. 1.21.1 reads the vanilla map of the
     * stack's id; the item marked with this (forward stage A1 bridge) is asked instead ({@code MapItemCustomData1165Mixin}).
     */
    public interface CustomMapData {
        MapItemSavedData getCustomMapData(net.minecraft.world.item.ItemStack stack, Level level);
    }

    /** {@code item.getCustomMapData(stack, level)} called on a map item: its own, or the vanilla map of the stack. */
    public static MapItemSavedData customMapData(net.minecraft.world.item.MapItem item, net.minecraft.world.item.ItemStack stack, Level level) {
        return item instanceof CustomMapData own ? own.getCustomMapData(stack, level) : defaultMapData(item, stack, level);
    }

    /** 1.16's own {@code getCustomMapData(stack, world)} (a subclass's super call): the vanilla map of the stack's id. */
    public static MapItemSavedData defaultMapData(net.minecraft.world.item.MapItem item, net.minecraft.world.item.ItemStack stack, Level level) {
        return net.minecraft.world.item.MapItem.getSavedData(stack, level);
    }

    /** 1.16's {@code new MapData(name)} left every field at its default: centre 0, scale 0, no dimension, no tracking, not locked. */
    public static int noCentre() {
        return 0;
    }

    public static byte noScale() {
        return 0;
    }

    public static ResourceKey<Level> noDimension() {
        return null;
    }

    /** 1.16's {@code MapData.setOrigin(x, z, scale)}: the centre of the map grid cell holding (x, z) at that scale. */
    public static void setOrigin(MapItemSavedData data, double x, double z, int scale) {
        int size = 128 * (1 << scale);
        int cellX = Mth.floor((x + 64.0D) / size);
        int cellZ = Mth.floor((z + 64.0D) / size);
        data.centerX = cellX * size + size / 2 - 64;
        data.centerZ = cellZ * size + size / 2 - 64;
    }

    /**
     * 1.16's {@code MapData.setProperties(x, z, scale, trackingPosition, unlimitedTracking, dimension)}, how a new map was filled ({@code new X(name)}
     * then this; 1.17 made the map through {@code createFresh} instead): the scale, the grid centre at that scale, the dimension and the flags.
     */
    public static void setProperties(MapItemSavedData data, int x, int z, int scale, boolean trackingPosition, boolean unlimitedTracking,
            ResourceKey<Level> dimension) {
        data.scale = (byte) scale;
        setOrigin(data, x, z, data.scale);
        data.dimension = dimension;
        data.trackingPosition = trackingPosition;
        data.unlimitedTracking = unlimitedTracking;
        data.setDirty();
    }

    /**
     * 1.16's {@code MapData.load(tag)} on the map itself (a subclass's {@code super.load(tag)}): 1.21.1 reads the same keys into a new map
     * ({@code MapItemSavedData.load(tag, registries)}); its state is copied into this one.
     */
    public static void load(MapItemSavedData data, CompoundTag tag) {
        MapItemSavedData read = MapItemSavedData.load(tag, registries());
        data.dimension = read.dimension;
        data.centerX = read.centerX;
        data.centerZ = read.centerZ;
        data.scale = read.scale;
        data.trackingPosition = read.trackingPosition;
        data.unlimitedTracking = read.unlimitedTracking;
        data.locked = read.locked;
        data.colors = read.colors;
        data.bannerMarkers.clear();
        data.bannerMarkers.putAll(read.bannerMarkers);
        data.frameMarkers.clear();
        data.frameMarkers.putAll(read.frameMarkers);
        data.decorations.clear();
        data.decorations.putAll(read.decorations);
        data.trackedDecorationCount = read.trackedDecorationCount;
    }

    /** The world's (on a server's player those the server sent), else the built-in ones. */
    static HolderLookup.Provider registries() {
        var world = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.worldAccess();
        return world != null ? world : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    /** {@code level.setMapData(data)}: under the name the data has. */
    public static void setMapData(net.minecraft.world.level.Level level, MapItemSavedData data) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.Round10Compat.setMapData(level, Saved1165.getId(data), data);
    }
}
