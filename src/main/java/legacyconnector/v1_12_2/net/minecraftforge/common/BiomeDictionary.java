package legacyconnector.v1_12_2.net.minecraftforge.common;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;

/** Biome tags: which types a biome has. */
public class BiomeDictionary {
    private static final Map<Biome, Set<Type>> TYPES = new LinkedHashMap<>();
    /**
     * Forge's own index (registry name -> {@link BiomeInfo}), which mods reach by reflection to remove types: each entry's {@code types} is the
     * live type set of {@link #TYPES}.
     */
    private static final Map<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, BiomeInfo> biomeInfoMap = new HashMap<>();

    /** Forge's per-biome record. */
    private static class BiomeInfo {
        private final Set<Type> types;
        private final Set<Type> typesUn;

        BiomeInfo(Set<Type> types) {
            this.types = types;
            this.typesUn = Collections.unmodifiableSet(types);
        }
    }

    /** The one view of each biome's types that {@link #getTypes} hands out (Forge: {@code BiomeInfo.typesUn}). */
    private static final Map<Biome, Set<Type>> VIEWS = new HashMap<>();

    private static Set<Type> typesOf(Biome biome) {
        Set<Type> set = TYPES.computeIfAbsent(biome, k -> new LinkedHashSet<>());
        var rn = biome.getRegistryName();
        if (rn != null) { // a biome may be asked before it has its name
            BiomeInfo info = biomeInfoMap.get(rn);
            if (info == null || info.types != set) biomeInfoMap.put(rn, new BiomeInfo(set));
        }
        return set;
    }

    /** A biome type (HOT, FOREST, ...); mods can create their own. A class in Forge 1.12.2, an enum until 1.10.2: an enum here, which serves both. */
    public enum Type {
        HOT, COLD, SPARSE, DENSE, WET, DRY, SAVANNA, CONIFEROUS, JUNGLE, SPOOKY, DEAD, LUSH, NETHER, END, MUSHROOM, MAGICAL, RARE, OCEAN, RIVER,
        WATER(OCEAN, RIVER), MESA, FOREST, PLAINS, MOUNTAIN, HILLS, SWAMP, SANDY, SNOWY, WASTELAND, BEACH, VOID;

        private static final Map<String, Type> byName = new HashMap<>();
        /** The narrower types: a biome of one of them is of this type too. */
        private final java.util.List<Type> subTypes;

        static {
            for (Type type : values()) byName.put(type.name(), type);
        }

        Type(Type... subTypes) {
            this.subTypes = subTypes == null ? java.util.List.of() : new java.util.ArrayList<>(java.util.Arrays.asList(subTypes));
        }

        public String getName() {
            return name();
        }

        /** The type of that name in any case, made with these narrower types when it is new. */
        public static synchronized Type getType(String name, Type... subTypes) {
            return byName.computeIfAbsent(name.toUpperCase(java.util.Locale.ROOT), n -> org.kylebeep.legacyconnector.core.LegacyEnums.add(Type.class, n,
                    new Class<?>[] {Type[].class}, new Object[] {subTypes}));
        }

        public static Type fromVanilla(String name) {
            return getType(name);
        }

        /** Every type, vanilla's and the ones mods added, in the order they were made. */
        public static java.util.Collection<Type> getAll() {
            return Collections.unmodifiableList(java.util.Arrays.asList(values()));
        }
    }

    public static synchronized void addTypes(Biome biome, Type... types) {
        var rn = biome.getRegistryName();
        if (rn != null && "minecraft".equals(rn.getNamespace())) ensureTypes(biome);
        else SETTLED.add(biome); // typed by its mod: no guess on top
        mcc$add(typesOf(biome), types);
    }

    /** Adds the types and every wider one ({@code WATER} for an ocean). */
    private static void mcc$add(Set<Type> to, Type... types) {
        java.util.Collections.addAll(to, types);
        var open = new java.util.ArrayDeque<Type>(java.util.Arrays.asList(types));
        var all = Type.getAll();
        while (!open.isEmpty()) {
            Type type = open.remove();
            for (Type wider : all) if (wider.subTypes.contains(type) && to.add(wider)) open.add(wider);
        }
    }

    public static synchronized Set<Type> getTypes(Biome biome) {
        ensureTypes(biome);
        if (biome == null) return Collections.emptySet();
        // live, also for a biome without a type yet: a mod keeps it and sees what is added later
        return VIEWS.computeIfAbsent(biome, k -> Collections.unmodifiableSet(typesOf(k)));
    }

    public static synchronized Set<Biome> getBiomes(Type type) {
        ensureAll();
        Set<Biome> out = new LinkedHashSet<>();
        for (var e : TYPES.entrySet()) if (e.getValue().contains(type)) out.add(e.getKey());
        return out;
    }

    public static synchronized boolean hasType(Biome biome, Type type) {
        ensureTypes(biome);
        return TYPES.getOrDefault(biome, Collections.emptySet()).contains(type);
    }

    public static boolean isBiomeOfType(Biome biome, Type type) {
        return hasType(biome, type);
    }

    public static synchronized boolean areSimilar(Biome a, Biome b) {
        ensureTypes(a);
        ensureTypes(b);
        Set<Type> ta = TYPES.getOrDefault(a, Collections.emptySet());
        Set<Type> tb = TYPES.getOrDefault(b, Collections.emptySet());
        for (Type t : ta) if (tb.contains(t)) return true;
        return false;
    }

    /** Forge 1.12.2: whether the biome has any type at all. */
    public static synchronized boolean hasAnyType(Biome biome) {
        ensureTypes(biome);
        return !TYPES.getOrDefault(biome, Collections.emptySet()).isEmpty();
    }

    public static synchronized boolean hasType(Biome biome) {
        ensureTypes(biome);
        return !TYPES.getOrDefault(biome, Collections.emptySet()).isEmpty();
    }

    /** The biomes whose types were settled (vanilla table or best guess), so each is typed once. */
    private static final java.util.Set<Biome> SETTLED = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private static boolean settling;

    /**
     * Forge typed the vanilla biomes when it loaded and guessed the types of every other biome nobody typed the first time they were asked
     * ({@code getTypes} and the queries around it). The shim's biomes (the 1.12 vanilla ones and the mods') are typed here the same way, on first
     * use: a mod that adds its spawns "to every biome with the type X" (iterating {@code Biome.REGISTRY}) finds them.
     */
    private static void ensureTypes(Biome biome) {
        // asked before it has its name: neither vanilla's table nor the guess can be used yet, the next question settles it
        if (biome == null || settling || biome.getRegistryName() == null || !SETTLED.add(biome)) return;
        settling = true;
        try {
            var name = biome.getRegistryName();
            Type[] vanilla = name != null && "minecraft".equals(name.getNamespace()) ? VANILLA.get(name.getPath()) : null;
            if (vanilla != null) mcc$add(typesOf(biome), vanilla);
            else if (TYPES.getOrDefault(biome, Collections.emptySet()).isEmpty() && name != null && !"minecraft".equals(name.getNamespace())) {
                try {
                    makeBestGuess(biome);
                } catch (RuntimeException | LinkageError e) {
                    // a biome whose properties cannot be read stays untyped
                }
            }
        } finally {
            settling = false;
        }
    }

    private static void ensureAll() {
        for (Biome b : Biome.REGISTRY) ensureTypes(b);
    }

    /** Forge 1.12.2's types of the vanilla biomes, by the shim's names (the lower-case field names of {@code Biomes}). */
    private static final Map<String, Type[]> VANILLA = new HashMap<>();

    private static void v(String names, Type... types) {
        for (String n : names.split(",")) VANILLA.put(n.trim(), types);
    }

    static {
        Type h = Type.HOT, c = Type.COLD, w = Type.WET, d = Type.DRY, sn = Type.SNOWY, sa = Type.SANDY, f = Type.FOREST, co = Type.CONIFEROUS,
                hl = Type.HILLS, m = Type.MOUNTAIN, sp = Type.SPARSE, de = Type.DENSE, ra = Type.RARE, ju = Type.JUNGLE, sv = Type.SAVANNA,
                pl = Type.PLAINS, me = Type.MESA, ma = Type.MAGICAL, spk = Type.SPOOKY, sw = Type.SWAMP;
        v("ocean,deep_ocean,default", Type.OCEAN);
        v("frozen_ocean", c, Type.OCEAN, sn);
        v("plains", pl);
        v("desert", h, d, sa);
        v("desert_hills", h, d, sa, hl);
        v("extreme_hills", m, hl);
        v("smaller_extreme_hills", m);
        v("extreme_hills_with_trees", m, f, sp);
        v("forest", f);
        v("forest_hills", f, hl);
        v("taiga", c, co, f);
        v("taiga_hills", c, co, f, hl);
        v("swampland", w, sw);
        v("river", Type.RIVER);
        v("frozen_river", c, Type.RIVER, sn);
        v("hell", Type.NETHER, h, d);
        v("sky", Type.END, c, d);
        v("void", Type.VOID);
        v("ice_flats", c, sn, Type.WASTELAND);
        v("ice_mountains", c, sn, m);
        v("mushroom_island", Type.MUSHROOM);
        v("mushroom_island_shore", Type.BEACH, Type.MUSHROOM);
        v("beaches,stone_beach", Type.BEACH);
        v("cold_beach", c, Type.BEACH, sn);
        v("jungle", h, w, de, ju);
        v("jungle_hills", h, w, de, ju, hl);
        v("jungle_edge", h, w, ju, f);
        v("birch_forest", f);
        v("birch_forest_hills", f, hl);
        v("roofed_forest", spk, de, f);
        v("taiga_cold", c, co, f, sn);
        v("taiga_cold_hills", c, co, f, sn, hl);
        v("redwood_taiga", c, co, f);
        v("redwood_taiga_hills", c, co, f, hl);
        v("savanna", h, sv, pl, sp);
        v("savanna_rock", h, sv, hl, sp);
        v("mesa", me, sa);
        v("mesa_rock", me, sp, sa);
        v("mesa_clear_rock", me, sa);
        v("mutated_plains", pl, ma, ra);
        v("mutated_desert", h, d, sa, ra);
        v("mutated_extreme_hills", m, sp, ra);
        v("mutated_extreme_hills_with_trees", m, sp, ra);
        v("mutated_forest", f, ma, ra);
        v("mutated_taiga", c, co, f, ra);
        v("mutated_taiga_cold", c, co, f, sn, ra);
        v("mutated_swampland", w, sw, ra);
        v("mutated_ice_flats", c, sn, hl, ra);
        v("mutated_jungle", h, w, de, ju, ra);
        v("mutated_jungle_edge", h, sp, ju, f, ra);
        v("mutated_birch_forest,mutated_birch_forest_hills", f, de, hl, ra);
        v("mutated_roofed_forest", spk, de, f, m, ra);
        v("mutated_redwood_taiga,mutated_redwood_taiga_hills", c, co, f, m, ra);
        v("mutated_savanna,mutated_savanna_rock", h, d, sp, sv, m, ra);
        v("mutated_mesa,mutated_mesa_rock,mutated_mesa_clear_rock", me, sa, ra);
    }

    private static String mcc$blockPath(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        if (state == null || state.getBlock() == null || state.getBlock().getRegistryName() == null) return "";
        var name = state.getBlock().getRegistryName();
        return "minecraft".equals(name.getNamespace()) ? name.getPath() : "";
    }

    /**
     * Forge's guess of a biome's types from its properties (for biomes nobody typed): trees, height, rainfall, temperature, snow and
     * surface blocks.
     */
    public static synchronized void makeBestGuess(Biome biome) {
        if (biome == null) return;
        int trees = biome.decorator == null ? 0 : biome.decorator.treesPerChunk;
        float temp = biome.getDefaultTemperature();
        float rain = biome.getRainfall();
        float base = biome.getBaseHeight();
        float variation = biome.getHeightVariation();
        if (trees >= 3) {
            if (biome.isHighHumidity() && temp >= 0.9F) addTypes(biome, Type.JUNGLE);
            else if (!biome.isHighHumidity()) {
                addTypes(biome, Type.FOREST);
                if (temp <= 0.2F) addTypes(biome, Type.CONIFEROUS);
            }
        } else if (variation <= 0.3F && variation >= 0.0F) {
            if (!biome.isHighHumidity() || base >= 0.0F) addTypes(biome, Type.PLAINS);
        }
        if (rain > 0.85F) addTypes(biome, Type.WET);
        if (rain < 0.15F) addTypes(biome, Type.DRY);
        if (temp > 0.85F) addTypes(biome, Type.HOT);
        if (temp < 0.15F) addTypes(biome, Type.COLD);
        if (trees > 0 && trees < 3) addTypes(biome, Type.SPARSE);
        else if (trees >= 10) addTypes(biome, Type.DENSE);
        if (biome.isHighHumidity() && base < 0.0F && variation <= 0.3F && variation >= 0.0F) addTypes(biome, Type.SWAMP);
        if (base <= -0.5F) addTypes(biome, variation == 0.0F ? Type.RIVER : Type.OCEAN);
        if (variation >= 0.4F && variation < 1.5F) addTypes(biome, Type.HILLS);
        if (variation >= 1.5F) addTypes(biome, Type.MOUNTAIN);
        if (biome.getEnableSnow()) addTypes(biome, Type.SNOWY);
        String top = mcc$blockPath(biome.topBlock);
        if (!top.equals("sand") && temp >= 1.0F && rain < 0.2F) addTypes(biome, Type.SAVANNA);
        if (top.equals("sand")) addTypes(biome, Type.SANDY);
        else if (top.equals("mycelium")) addTypes(biome, Type.MUSHROOM);
        if (mcc$blockPath(biome.fillerBlock).equals("hardened_clay")) addTypes(biome, Type.MESA);
    }
}
