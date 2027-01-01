package legacyconnector.v1_7_10.net.minecraftforge.common;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;

/** Forge's biome type tags (FOREST, HOT, MAGICAL...), with the vanilla biomes pre-tagged as in Forge 1.7.10. */
public class BiomeDictionary {
    public enum Type {
        HOT, COLD, SPARSE, DENSE, WET, DRY, SAVANNA, CONIFEROUS, JUNGLE, SPOOKY, DEAD, LUSH, NETHER, END, MUSHROOM, MAGICAL,
        OCEAN, RIVER, WATER(OCEAN, RIVER), MESA, FOREST, PLAINS, MOUNTAIN, HILLS, SWAMP, SANDY, SNOWY, WASTELAND, BEACH,
        DESERT(SANDY), FROZEN(SNOWY);

        private final List<Type> subTags;

        Type(Type... subTags) {
            this.subTags = List.of(subTags);
        }

        /** The type of that name (any case), added to the enum when there is none: Forge's way for mods to make their own. */
        public static Type getType(String name, Type... subTypes) {
            String wanted = name.toUpperCase(java.util.Locale.ROOT);
            synchronized (BiomeDictionary.class) {
                for (Type t : values()) if (t.name().equals(wanted)) return t;
                return org.kylebeep.legacyconnector.core.LegacyEnums.add(Type.class, wanted, new Class<?>[] {Type[].class}, new Object[] {subTypes});
            }
        }
    }

    /** Sorted sets, not EnumSets: mods add types later, and an EnumSet made before that cannot be read once it holds one. */
    private static final Map<BiomeGenBase, SortedSet<Type>> TYPES = new HashMap<>();
    /** The biomes of each type in the order they got it, which is the order Forge answers them in: a mod that draws one draws the same in every start. */
    private static final Map<Type, java.util.Set<BiomeGenBase>> BY_TYPE = new HashMap<>();

    static {
        registerVanilla();
    }

    public static synchronized boolean registerBiomeType(BiomeGenBase biome, Type... types) {
        if (biome == null) return false;
        SortedSet<Type> set = TYPES.computeIfAbsent(biome, b -> new TreeSet<>());
        for (Type t : types) {
            mcc$type(biome, set, t);
            for (Type sub : t.subTags) mcc$type(biome, set, sub);
        }
        return true;
    }

    private static void mcc$type(BiomeGenBase biome, SortedSet<Type> set, Type type) {
        set.add(type);
        BY_TYPE.computeIfAbsent(type, t -> new java.util.LinkedHashSet<>()).add(biome);
    }

    public static synchronized BiomeGenBase[] getBiomesForType(Type type) {
        if (type == null) return new BiomeGenBase[0];
        java.util.Set<BiomeGenBase> out = new java.util.LinkedHashSet<>(BY_TYPE.getOrDefault(type, java.util.Set.of()));
        for (Type sub : type.subTags) out.addAll(BY_TYPE.getOrDefault(sub, java.util.Set.of())); // see has
        return out.toArray(new BiomeGenBase[0]);
    }

    public static synchronized Type[] getTypesForBiome(BiomeGenBase biome) {
        SortedSet<Type> set = TYPES.get(biome);
        if (set == null) {
            makeBestGuess(biome);
            set = TYPES.getOrDefault(biome, new TreeSet<>());
        }
        return set.toArray(new Type[0]);
    }

    public static boolean areBiomesEquivalent(BiomeGenBase a, BiomeGenBase b) {
        for (Type t : getTypesForBiome(a)) if (isBiomeOfType(b, t)) return true;
        return false;
    }

    /** As Forge's: a biome nobody registered gets the heuristic guess on first use (mod biomes, biomes the layer maps from modern ones). */
    public static synchronized boolean isBiomeOfType(BiomeGenBase biome, Type type) {
        if (biome == null) return false;
        SortedSet<Type> set = TYPES.get(biome);
        if (set == null) {
            makeBestGuess(biome);
            set = TYPES.get(biome);
        }
        return set != null && has(set, type);
    }

    /**
     * Whether a type set holds {@code type}: itself, or one of its sub types (Forge 1.7.10's {@code containsType}: a snowy taiga is FROZEN because it is
     * SNOWY, a mesa DESERT because it is SANDY). 1.5.2 and 1.6.4 had only DESERT, FROZEN and WATER for those; their taiga, FOREST and FROZEN at once, is
     * the snowy taiga.
     */
    private static boolean has(SortedSet<Type> set, Type type) {
        if (type == null) return false;
        if (set.contains(type)) return true;
        for (Type sub : type.subTags) if (set.contains(sub)) return true;
        return false;
    }

    public static synchronized boolean isBiomeRegistered(BiomeGenBase biome) {
        return TYPES.containsKey(biome);
    }

    public static boolean isBiomeRegistered(int id) {
        return isBiomeRegistered(BiomeGenBase.mcc$biomeOrOcean(id));
    }

    public static void registerAllBiomes() {
        for (BiomeGenBase b : BiomeGenBase.getBiomeGenArray()) if (b != null && !isBiomeRegistered(b)) makeBestGuess(b);
    }

    public static void registerAllBiomesAndGenerateEvents() {
        registerAllBiomes();
    }

    /** Forge's guess from the biome's trees, temperature, rainfall, heights and top block. */
    public static void makeBestGuess(BiomeGenBase biome) {
        if (biome == null) return;
        int trees = biome.theBiomeDecorator == null ? 0 : biome.theBiomeDecorator.treesPerChunk;
        boolean humid = biome.isHighHumidity();
        float heat = biome.temperature, rain = biome.rainfall, base = biome.rootHeight, variation = biome.heightVariation;
        boolean flat = variation <= 0.3F && variation >= 0.0F;
        if (trees >= 3) {
            if (humid && heat >= 0.9F) {
                registerBiomeType(biome, Type.JUNGLE);
            } else if (!humid) {
                registerBiomeType(biome, Type.FOREST);
                if (heat <= 0.2F) registerBiomeType(biome, Type.CONIFEROUS);
            }
        } else if (flat && (!humid || base >= 0.0F)) {
            registerBiomeType(biome, Type.PLAINS);
        }
        if (rain > 0.85F) registerBiomeType(biome, Type.WET);
        if (rain < 0.15F) registerBiomeType(biome, Type.DRY);
        if (heat > 0.85F) registerBiomeType(biome, Type.HOT);
        if (heat < 0.15F) registerBiomeType(biome, Type.COLD);
        if (trees > 0 && trees < 3) registerBiomeType(biome, Type.SPARSE);
        else if (trees >= 10) registerBiomeType(biome, Type.DENSE);
        if (humid && base < 0.0F && flat) registerBiomeType(biome, Type.SWAMP);
        if (base <= -0.5F) registerBiomeType(biome, variation == 0.0F ? Type.RIVER : Type.OCEAN);
        if (variation >= 0.4F && variation < 1.5F) registerBiomeType(biome, Type.HILLS);
        if (variation >= 1.5F) registerBiomeType(biome, Type.MOUNTAIN);
        if (biome.getEnableSnow()) registerBiomeType(biome, Type.SNOWY);
        var sand = legacyconnector.v1_7_10.net.minecraft.init.Blocks.sand;
        if (biome.topBlock != sand && heat >= 1.0F && rain < 0.2F) registerBiomeType(biome, Type.SAVANNA);
        if (biome.topBlock == sand) registerBiomeType(biome, Type.SANDY);
        else if (biome.topBlock == legacyconnector.v1_7_10.net.minecraft.init.Blocks.hardened_clay) registerBiomeType(biome, Type.MESA);
        else if (biome.topBlock == legacyconnector.v1_7_10.net.minecraft.init.Blocks.mycelium) registerBiomeType(biome, Type.MUSHROOM);
        if (!isBiomeRegistered(biome)) registerBiomeType(biome);
    }

    private static void registerVanilla() {
        registerBiomeType(BiomeGenBase.ocean, Type.OCEAN);
        registerBiomeType(BiomeGenBase.plains, Type.PLAINS);
        registerBiomeType(BiomeGenBase.desert, Type.HOT, Type.DRY, Type.SANDY);
        registerBiomeType(BiomeGenBase.extremeHills, Type.MOUNTAIN, Type.HILLS);
        registerBiomeType(BiomeGenBase.forest, Type.FOREST);
        registerBiomeType(BiomeGenBase.taiga, Type.COLD, Type.CONIFEROUS, Type.FOREST);
        registerBiomeType(BiomeGenBase.swampland, Type.WET, Type.SWAMP);
        registerBiomeType(BiomeGenBase.river, Type.RIVER);
        registerBiomeType(BiomeGenBase.hell, Type.NETHER, Type.HOT, Type.DRY);
        registerBiomeType(BiomeGenBase.sky, Type.END, Type.COLD, Type.DRY);
        registerBiomeType(BiomeGenBase.frozenOcean, Type.COLD, Type.OCEAN, Type.SNOWY);
        registerBiomeType(BiomeGenBase.frozenRiver, Type.COLD, Type.RIVER, Type.SNOWY);
        registerBiomeType(BiomeGenBase.icePlains, Type.COLD, Type.SNOWY, Type.WASTELAND);
        registerBiomeType(BiomeGenBase.iceMountains, Type.COLD, Type.SNOWY, Type.MOUNTAIN);
        registerBiomeType(BiomeGenBase.mushroomIsland, Type.MUSHROOM);
        registerBiomeType(BiomeGenBase.mushroomIslandShore, Type.MUSHROOM, Type.BEACH);
        registerBiomeType(BiomeGenBase.beach, Type.BEACH);
        registerBiomeType(BiomeGenBase.desertHills, Type.HOT, Type.DRY, Type.SANDY, Type.HILLS);
        registerBiomeType(BiomeGenBase.forestHills, Type.FOREST, Type.HILLS);
        registerBiomeType(BiomeGenBase.taigaHills, Type.COLD, Type.CONIFEROUS, Type.FOREST, Type.HILLS);
        registerBiomeType(BiomeGenBase.extremeHillsEdge, Type.MOUNTAIN);
        registerBiomeType(BiomeGenBase.jungle, Type.HOT, Type.WET, Type.DENSE, Type.JUNGLE);
        registerBiomeType(BiomeGenBase.jungleHills, Type.HOT, Type.WET, Type.DENSE, Type.JUNGLE, Type.HILLS);
        registerBiomeType(BiomeGenBase.jungleEdge, Type.HOT, Type.WET, Type.JUNGLE, Type.FOREST);
        registerBiomeType(BiomeGenBase.deepOcean, Type.OCEAN);
        registerBiomeType(BiomeGenBase.stoneBeach, Type.BEACH);
        registerBiomeType(BiomeGenBase.coldBeach, Type.COLD, Type.BEACH, Type.SNOWY);
        registerBiomeType(BiomeGenBase.birchForest, Type.FOREST);
        registerBiomeType(BiomeGenBase.birchForestHills, Type.FOREST, Type.HILLS);
        registerBiomeType(BiomeGenBase.roofedForest, Type.SPOOKY, Type.DENSE, Type.FOREST);
        registerBiomeType(BiomeGenBase.coldTaiga, Type.COLD, Type.CONIFEROUS, Type.FOREST, Type.SNOWY);
        registerBiomeType(BiomeGenBase.coldTaigaHills, Type.COLD, Type.CONIFEROUS, Type.FOREST, Type.SNOWY, Type.HILLS);
        registerBiomeType(BiomeGenBase.megaTaiga, Type.COLD, Type.CONIFEROUS, Type.FOREST);
        registerBiomeType(BiomeGenBase.megaTaigaHills, Type.COLD, Type.CONIFEROUS, Type.FOREST, Type.HILLS);
        registerBiomeType(BiomeGenBase.extremeHillsPlus, Type.MOUNTAIN, Type.FOREST, Type.SPARSE);
        registerBiomeType(BiomeGenBase.savanna, Type.HOT, Type.SAVANNA, Type.PLAINS, Type.SPARSE);
        registerBiomeType(BiomeGenBase.savannaPlateau, Type.HOT, Type.SAVANNA, Type.PLAINS, Type.SPARSE);
        registerBiomeType(BiomeGenBase.mesa, Type.MESA, Type.SANDY);
        registerBiomeType(BiomeGenBase.mesaPlateau_F, Type.MESA, Type.SPARSE, Type.SANDY);
        registerBiomeType(BiomeGenBase.mesaPlateau, Type.MESA, Type.SANDY);
        if (org.kylebeep.legacyconnector.core.LegacyMods.all().stream().noneMatch(org.kylebeep.legacyconnector.core.LegacyMods::isPre17)) return;
        // mods of 1.6.4 and older know these two for SANDY and SNOWY, and look for them among a biome's types
        for (BiomeGenBase b : new BiomeGenBase[] {BiomeGenBase.desert, BiomeGenBase.desertHills}) registerBiomeType(b, Type.DESERT);
        for (BiomeGenBase b : new BiomeGenBase[] {BiomeGenBase.frozenOcean, BiomeGenBase.frozenRiver, BiomeGenBase.icePlains, BiomeGenBase.iceMountains}) registerBiomeType(b, Type.FROZEN);
    }
}
