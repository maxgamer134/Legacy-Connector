package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager;

/**
 * The biomes of a world type before 1.7. Each type had a list of its own ({@code biomesForWorldType}) and {@code addNewBiome} and {@code removeBiome} changed
 * that of one type; 1.7 has one set of lists by climate for all. Only the default type's changes go into those, where the pack's biome placement reads.
 */
public final class TypeBiomes {
    private TypeBiomes() {}

    /** The overworld biomes of Minecraft 1.1. */
    public static final BiomeGenBase[] BASE_11 = {BiomeGenBase.desert, BiomeGenBase.forest, BiomeGenBase.extremeHills, BiomeGenBase.swampland, BiomeGenBase.plains,
            BiomeGenBase.taiga};
    /** Those since 1.2, with the jungle. */
    public static final BiomeGenBase[] BASE_12 = {BiomeGenBase.desert, BiomeGenBase.forest, BiomeGenBase.extremeHills, BiomeGenBase.swampland, BiomeGenBase.plains,
            BiomeGenBase.taiga, BiomeGenBase.jungle};

    /** What the default type's changes put into 1.7's lists. A biome those had already, as the ice plains, stays there whatever a list here says of it. */
    private static final Set<BiomeGenBase> ADDED = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    /** The list of a type, the game's until a mod changes it. */
    public static BiomeGenBase[] of(WorldType type) {
        BiomeGenBase[] own = type.mcc$biomes;
        return own != null ? own : type == WorldType.DEFAULT_1_1 ? BASE_11 : BASE_12;
    }

    /** {@code type.biomesForWorldType = biomes}. */
    public static synchronized void set(WorldType type, BiomeGenBase[] biomes) {
        List<BiomeGenBase> before = Arrays.asList(of(type));
        type.mcc$biomes = biomes;
        if (type != WorldType.DEFAULT || biomes == null) return;
        List<BiomeGenBase> now = Arrays.asList(biomes);
        for (BiomeGenBase b : new LinkedHashSet<>(before)) if (b != null && !now.contains(b) && ours(b)) {
            type.removeBiome(b);
            ADDED.remove(b);
        }
        for (BiomeGenBase b : new LinkedHashSet<>(now)) if (b != null && !before.contains(b) && !listed(b)) {
            type.addNewBiome(b);
            ADDED.add(b);
        }
    }

    /** {@code type.addNewBiome(biome)}: a list holds a biome once. */
    public static synchronized void addNewBiome(Object type, BiomeGenBase biome) {
        Set<BiomeGenBase> list = new LinkedHashSet<>(Arrays.asList(of((WorldType) type)));
        if (biome != null && list.add(biome)) set((WorldType) type, list.toArray(new BiomeGenBase[0]));
    }

    /** {@code type.removeBiome(biome)}: nothing happens to a biome that is not in the type's list. */
    public static synchronized void removeBiome(Object type, BiomeGenBase biome) {
        Set<BiomeGenBase> list = new LinkedHashSet<>(Arrays.asList(of((WorldType) type)));
        if (biome != null && list.remove(biome)) set((WorldType) type, list.toArray(new BiomeGenBase[0]));
    }

    /** Whether the lists here decide about the biome: one of the game's before 1.7, or one they added. */
    private static boolean ours(BiomeGenBase biome) {
        return ADDED.contains(biome) || Arrays.asList(BASE_12).contains(biome);
    }

    private static boolean listed(BiomeGenBase biome) {
        for (BiomeManager.BiomeType climate : BiomeManager.BiomeType.values()) {
            for (BiomeManager.BiomeEntry e : BiomeManager.getBiomes(climate)) if (e.biome == biome) return true;
        }
        return false;
    }

    /** What the biome layer of a mod's world type draws from, or null when the type has no list of its own and takes 1.7's. */
    public static BiomeGenBase[] drawn(WorldType type) {
        if (type == null || type.mcc$owner == null || type.mcc$biomes == null) return null;
        return Arrays.stream(type.mcc$biomes).filter(b -> b != null).toArray(BiomeGenBase[]::new);
    }

    /** The biomes one of the game's other types has beside the default type's: mods added them to that type alone. */
    public static List<BiomeGenBase> more(WorldType type) {
        return type == null || type.mcc$owner != null ? List.of() : without(of(type), of(WorldType.DEFAULT));
    }

    /** The biomes of the default type that one of the game's other types lacks. */
    public static List<BiomeGenBase> less(WorldType type) {
        if (type == null || type.mcc$owner != null) return List.of();
        List<BiomeGenBase> out = without(of(WorldType.DEFAULT), of(type));
        out.removeIf(b -> !ours(b));
        return out;
    }

    private static List<BiomeGenBase> without(BiomeGenBase[] list, BiomeGenBase[] other) {
        List<BiomeGenBase> out = new ArrayList<>(new LinkedHashSet<>(Arrays.asList(list)));
        out.removeAll(Arrays.asList(other));
        out.removeIf(b -> b == null);
        return out;
    }

    /** True for a biome in the list of any type. */
    public static boolean inAnyType(BiomeGenBase biome) {
        for (WorldType type : WorldType.worldTypes) {
            if (type != null && type.mcc$biomes != null && Arrays.asList(type.mcc$biomes).contains(biome)) return true;
        }
        return false;
    }
}
