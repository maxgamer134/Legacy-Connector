package org.kylebeep.legacyconnector.v1_18_2.world;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

/**
 * Forge 1.18.2's {@code BiomeDictionary} (Forge 41 replaced it with biome tags): the loader renames the class to this one. A biome has a type when it
 * is in one of the type's biome tags (the common {@code c:} tags, which carry the dictionary's names since 1.19, and vanilla's {@code minecraft:is_*})
 * or when a mod added the type with {@link #addTypes}.
 */
public final class BiomeDictionary1182 {
    private static final Map<ResourceKey<Biome>, Set<Type>> ADDED = new ConcurrentHashMap<>();

    public BiomeDictionary1182() {}

    public static void init() {}

    public static void addTypes(ResourceKey<Biome> biome, Type... types) {
        Set<Type> set = ADDED.computeIfAbsent(biome, k -> ConcurrentHashMap.newKeySet());
        for (Type t : types) {
            set.add(t);
            set.addAll(t.subTypes);
        }
    }

    public static Set<ResourceKey<Biome>> getBiomes(Type type) {
        Set<ResourceKey<Biome>> out = new HashSet<>();
        for (ResourceKey<Biome> key : Biomes1182.keys()) {
            if (hasType(key, type)) out.add(key);
        }
        ADDED.forEach((k, v) -> {
            if (v.contains(type)) out.add(k);
        });
        return Collections.unmodifiableSet(out);
    }

    public static Set<Type> getTypes(ResourceKey<Biome> biome) {
        Set<Type> out = new HashSet<>(ADDED.getOrDefault(biome, Set.of()));
        Holder<Biome> holder = Biomes1182.holder(biome);
        if (holder != null) {
            for (Type t : Type.BY_NAME.values()) {
                if (t.in(holder)) out.add(t);
            }
        }
        return Collections.unmodifiableSet(out);
    }

    public static boolean areSimilar(ResourceKey<Biome> a, ResourceKey<Biome> b) {
        Set<Type> types = getTypes(b);
        for (Type t : getTypes(a)) {
            if (types.contains(t)) return true;
        }
        return false;
    }

    public static boolean hasType(ResourceKey<Biome> biome, Type type) {
        if (ADDED.getOrDefault(biome, Set.of()).contains(type)) return true;
        Holder<Biome> holder = Biomes1182.holder(biome);
        return holder != null && type.in(holder);
    }

    public static boolean hasAnyType(ResourceKey<Biome> biome) {
        return !getTypes(biome).isEmpty();
    }

    /** A dictionary type: its name, the biome tags that mean it, and the sub types adding it brings along. */
    public static final class Type {
        private static final Map<String, Type> BY_NAME = new LinkedHashMap<>();

        public static final Type HOT = new Type("HOT", "c:is_hot");
        public static final Type COLD = new Type("COLD", "c:is_cold");
        public static final Type SPARSE = new Type("SPARSE", "c:is_sparse_vegetation");
        public static final Type DENSE = new Type("DENSE", "c:is_dense_vegetation");
        public static final Type WET = new Type("WET", "c:is_wet");
        public static final Type DRY = new Type("DRY", "c:is_dry");
        public static final Type SAVANNA = new Type("SAVANNA", "minecraft:is_savanna", "c:is_savanna");
        public static final Type CONIFEROUS = new Type("CONIFEROUS", "c:is_tree/coniferous", "minecraft:is_taiga", "c:is_taiga");
        public static final Type JUNGLE = new Type("JUNGLE", "minecraft:is_jungle", "c:is_jungle");
        public static final Type SPOOKY = new Type("SPOOKY", "c:is_spooky");
        public static final Type DEAD = new Type("DEAD", "c:is_dead");
        public static final Type LUSH = new Type("LUSH", "c:is_lush");
        public static final Type MUSHROOM = new Type("MUSHROOM", "c:is_mushroom");
        public static final Type MAGICAL = new Type("MAGICAL", "c:is_magical");
        public static final Type RARE = new Type("RARE", "c:is_rare");
        public static final Type PLATEAU = new Type("PLATEAU", "c:is_plateau");
        public static final Type MODIFIED = new Type("MODIFIED", "c:is_modified");
        public static final Type OCEAN = new Type("OCEAN", "minecraft:is_ocean", "c:is_ocean");
        public static final Type RIVER = new Type("RIVER", "minecraft:is_river", "c:is_river");
        public static final Type WATER = new Type("WATER", "c:is_aquatic", "minecraft:is_ocean", "minecraft:is_river");
        public static final Type MESA = new Type("MESA", "minecraft:is_badlands", "c:is_badlands");
        public static final Type FOREST = new Type("FOREST", "minecraft:is_forest", "c:is_forest");
        public static final Type PLAINS = new Type("PLAINS", "c:is_plains");
        public static final Type HILLS = new Type("HILLS", "minecraft:is_hill", "c:is_hill", "c:is_windswept");
        public static final Type SWAMP = new Type("SWAMP", "c:is_swamp");
        public static final Type SANDY = new Type("SANDY", "c:is_sandy", "c:is_desert");
        public static final Type SNOWY = new Type("SNOWY", "c:is_snowy", "c:is_icy");
        public static final Type WASTELAND = new Type("WASTELAND", "c:is_wasteland");
        public static final Type BEACH = new Type("BEACH", "minecraft:is_beach", "c:is_beach");
        public static final Type VOID = new Type("VOID", "c:is_void");
        public static final Type UNDERGROUND = new Type("UNDERGROUND", "c:is_underground", "c:is_cave");
        public static final Type PEAK = new Type("PEAK", "c:is_mountain/peak");
        public static final Type SLOPE = new Type("SLOPE", "c:is_mountain/slope");
        public static final Type MOUNTAIN = new Type("MOUNTAIN", "minecraft:is_mountain", "c:is_mountain");
        public static final Type OVERWORLD = new Type("OVERWORLD", "minecraft:is_overworld", "c:is_overworld");
        public static final Type NETHER = new Type("NETHER", "minecraft:is_nether", "c:is_nether");
        public static final Type END = new Type("END", "minecraft:is_end", "c:is_end");

        private final String name;
        private final List<TagKey<Biome>> tags = new ArrayList<>();
        private final List<Type> subTypes;

        private Type(String name, String... tags) {
            this(name, List.of(), tags);
        }

        private Type(String name, List<Type> subTypes, String... tags) {
            this.name = name;
            this.subTypes = subTypes;
            for (String t : tags) this.tags.add(TagKey.create(Registries.BIOME, Identifier.parse(t)));
            // a type a mod creates is also a tag of the common namespace, so tag data written for it applies
            if (tags.length == 0) this.tags.add(TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("c", tagPath(name))));
            BY_NAME.put(name, this);
        }

        /**
         * The common tag path of a mod's own type: {@code is_<name>}. Forge took any string as a type name (a mod that builds one from an
         * object's default {@code toString()} has {@code .} and {@code @} in it), so characters a tag path cannot hold become {@code _}.
         */
        static String tagPath(String name) {
            String lower = name.toLowerCase(Locale.ROOT);
            StringBuilder out = new StringBuilder("is_");
            for (int i = 0; i < lower.length(); i++) {
                char c = lower.charAt(i);
                out.append(Identifier.validPathChar(c) ? c : '_');
            }
            return out.toString();
        }

        boolean in(Holder<Biome> biome) {
            for (TagKey<Biome> tag : tags) {
                if (biome.is(tag)) return true;
            }
            return false;
        }

        public String getName() {
            return name;
        }

        @Override
        public String toString() {
            return name;
        }

        public static synchronized Type getType(String name, Type... subTypes) {
            name = name.toUpperCase(Locale.ROOT);
            Type t = BY_NAME.get(name);
            return t != null ? t : new Type(name, List.of(subTypes));
        }

        public static boolean hasType(String name) {
            return BY_NAME.containsKey(name.toUpperCase(Locale.ROOT));
        }

        public static Collection<Type> getAll() {
            return Collections.unmodifiableCollection(BY_NAME.values());
        }

        public static Type fromVanilla(BiomeCategory1182 category) {
            return switch (category) {
                case TAIGA -> CONIFEROUS;
                case EXTREME_HILLS -> HILLS;
                case JUNGLE -> JUNGLE;
                case MESA -> MESA;
                case PLAINS -> PLAINS;
                case SAVANNA -> SAVANNA;
                case ICY -> SNOWY;
                case THEEND -> END;
                case BEACH -> BEACH;
                case FOREST -> FOREST;
                case OCEAN -> OCEAN;
                case DESERT -> SANDY;
                case RIVER -> RIVER;
                case SWAMP -> SWAMP;
                case MUSHROOM -> MUSHROOM;
                case NETHER -> NETHER;
                case UNDERGROUND -> UNDERGROUND;
                case MOUNTAIN -> MOUNTAIN;
                default -> null;
            };
        }
    }
}
