package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import java.util.function.LongFunction;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.Area;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.AreaFactory;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.BigContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.traits.AreaTransformer1;

/**
 * 1.16's {@code Layers} (MCP {@code LayerUtil}): the helpers mods' layer stacks use (zoom, ocean tests, biome categories). 1.16's vanilla
 * overworld stack ({@code getDefaultLayer}) is not here: 1.21.1's overworld is not made of layers.
 */
public class Layers {
    private static final Int2IntOpenHashMap CATEGORIES = new Int2IntOpenHashMap();

    public enum Category {
        NONE, TAIGA, EXTREME_HILLS, JUNGLE, MESA, BADLANDS_PLATEAU, PLAINS, SAVANNA, ICY, BEACH, FOREST, OCEAN, DESERT, RIVER, SWAMP, MUSHROOM
    }

    static {
        register(Category.BEACH, 16, 26);
        register(Category.DESERT, 2, 17, 130);
        register(Category.EXTREME_HILLS, 131, 162, 20, 3, 34);
        register(Category.FOREST, 27, 28, 29, 157, 132, 4, 155, 156, 18);
        register(Category.ICY, 140, 13, 12);
        register(Category.JUNGLE, 168, 169, 21, 23, 22, 149, 151);
        register(Category.MESA, 37, 165, 167, 166);
        register(Category.BADLANDS_PLATEAU, 39, 38);
        register(Category.MUSHROOM, 14, 15);
        register(Category.NONE, 25);
        register(Category.OCEAN, 46, 49, 50, 48, 24, 47, 10, 45, 0, 44);
        register(Category.PLAINS, 1, 129);
        register(Category.RIVER, 11, 7);
        register(Category.SAVANNA, 35, 36, 163, 164);
        register(Category.SWAMP, 6, 134);
        register(Category.TAIGA, 160, 161, 32, 33, 30, 31, 158, 5, 19, 133);
    }

    private static void register(Category category, int... ids) {
        for (int id : ids) CATEGORIES.put(id, category.ordinal());
    }

    public static <T extends Area, C extends BigContext<T>> AreaFactory<T> zoom(long seed, AreaTransformer1 layer, AreaFactory<T> parent, int count,
            LongFunction<C> context) {
        AreaFactory<T> factory = parent;
        for (int i = 0; i < count; ++i) factory = layer.run(context.apply(seed + i), factory);
        return factory;
    }

    public static boolean isSame(int a, int b) {
        if (a == b) return true;
        return CATEGORIES.get(a) == CATEGORIES.get(b);
    }

    public static boolean isOcean(int id) {
        return id == 44 || id == 45 || id == 0 || id == 46 || id == 10 || id == 47 || id == 48 || id == 24 || id == 49 || id == 50;
    }

    public static boolean isShallowOcean(int id) {
        return id == 44 || id == 45 || id == 0 || id == 46 || id == 10;
    }
}
