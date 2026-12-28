package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayer;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeDictionary.Type;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeDictionary;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.TerrainGen;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.kylebeep.legacyconnector.core.worldgen.BiomeMapEdits;
import org.kylebeep.legacyconnector.core.worldgen.BiomeMapReader;
import org.kylebeep.legacyconnector.core.worldgen.BiomePlacement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Climate placement of 1.7.10 mod biomes for {@link BiomePlacement}: which vanilla land biome each one is modelled on (from its
 * Forge {@code BiomeDictionary} tags, the {@code BiomeManager} climate lists it is in, temperature, rainfall, height and tree
 * count) and its weight (the sum of its {@code BiomeManager} entry weights, as GenLayerBiome drew from those lists). Mod biomes in
 * no {@code BiomeManager} list never generated in a 1.7.10 default overworld (they belong to the mod's dimension or world type)
 * and are not placed, unless a coremod put them among the biome layer's special biomes ({@link #special}) or a mod's own layer
 * put them on the map ({@link #edits}).
 */
public final class LegacyBiomeClimate {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Biomes");
    private static volatile String lastLogged = "";

    private LegacyBiomeClimate() {}

    public static List<BiomePlacement.Entry> entries() {
        List<BiomePlacement.Entry> out = new ArrayList<>();
        List<String> unplaced = new ArrayList<>();
        var special = special(CoremodSitesGen::specialBiome);
        Set<String> added = new HashSet<>();
        for (BiomeGenBase b : LegacyBiomes.modBiomes()) {
            if (org.kylebeep.legacyconnector.core.worldgen.LateBiomes.isLate(b.mcc$modernId())) continue; // in its own world only
            try {
                Set<BiomeManager.BiomeType> lists = EnumSet.noneOf(BiomeManager.BiomeType.class);
                int weight = 0;
                for (BiomeManager.BiomeType type : BiomeManager.BiomeType.values()) {
                    for (BiomeManager.BiomeEntry e : BiomeManager.getBiomes(type)) {
                        if (e.biome != b) continue;
                        weight += Math.max(0, e.itemWeight);
                        lists.add(type);
                    }
                }
                Special extra = special.get(b.biomeID);
                if (extra != null) {
                    weight += Math.max(1, (int) Math.round(extra.weight));
                    lists.addAll(extra.lists);
                }
                ResourceKey<Biome> analog = weight > 0 ? analogFor(b, lists) : null;
                boolean onTheMap = false;
                for (BiomeMapEdits.Edit edit : edits()) {
                    String replaced = edit.biome() == b.biomeID ? LegacyEntitySpawns.vanillaPath(edit.replaced()) : null;
                    if (replaced == null) continue;
                    var place = ResourceKey.create(Registries.BIOME, net.minecraft.resources.Identifier.withDefaultNamespace(replaced));
                    if (place.equals(analog) || !added.add(b.biomeID + replaced)) continue;
                    out.add(new BiomePlacement.Entry(ResourceKey.create(Registries.BIOME, b.mcc$modernId()), place, edit.weight()));
                    onTheMap = true;
                }
                if (analog == null && onTheMap) continue;
                if (analog == null) {
                    unplaced.add(b.mcc$modernId().toString());
                    continue;
                }
                out.add(new BiomePlacement.Entry(ResourceKey.create(Registries.BIOME, b.mcc$modernId()), analog, weight, b.heightVariation <= 0.1F && b.rootHeight >= -0.3F && b.rootHeight <= 0.35F));
            } catch (RuntimeException | LinkageError e) {
                unplaced.add(b.mcc$modernId() + " (" + e + ")");
            }
        }
        String summary = describe(out) + "|" + unplaced;
        if (!summary.equals(lastLogged)) { // once per distinct result, not per server start or region query
            lastLogged = summary;
            if (!out.isEmpty()) LOG.info("Legacy biome climate placement (biome -> vanilla analog, weight): {}", describe(out));
            if (!unplaced.isEmpty()) LOG.info("Legacy biomes in no BiomeManager list (left to their dimension or world type): {}", unplaced);
        }
        return out;
    }

    /** Whether the biome generated in a 1.7.10 default overworld by another way than a list of {@code BiomeManager}. */
    static boolean placedOtherwise(BiomeGenBase b) {
        for (BiomeMapEdits.Edit edit : edits()) if (edit.biome() == b.biomeID && LegacyEntitySpawns.vanillaPath(edit.replaced()) != null) return true;
        return special(CoremodSitesGen::specialBiome).containsKey(b.biomeID);
    }

    private static final BiomeMapReader MAP = new BiomeMapReader(LegacyBiomeClimate::biomeMap, id -> {
        BiomeGenBase b = BiomeGenBase.mcc$biomeOrOcean(id);
        return b != null && b.mcc$isModBiome();
    });

    /** What the mods' own layers put on the default overworld's biome map ({@code InitBiomeGens}). Read once, after the mods are loaded. */
    static List<BiomeMapEdits.Edit> edits() {
        return MAP.edits();
    }

    /** Starts reading {@link #edits}, once the mods have registered everything. */
    public static void readAhead() {
        MAP.ahead();
    }

    private static BiomeMapReader.Map biomeMap() {
        if (LegacyBiomes.modBiomes().isEmpty()) return null;
        WorldType type = WorldType.DEFAULT;
        GenLayer before = GenLayer.initializeAllBiomeGenerators(1, type)[0];
        GenLayer[] own = GenLayer.initializeAllBiomeGenerators(1, type);
        GenLayer after = TerrainGen.getModdedBiomeGenerators(type, 1, own)[0];
        if (after == own[0]) return null;
        List<Object> madeOf = new ArrayList<>(after.mcc$layers());
        madeOf.add(java.util.Arrays.asList(BiomeGenBase.getBiomeGenArray().clone()));
        for (BiomeManager.BiomeType list : BiomeManager.BiomeType.values()) {
            for (BiomeManager.BiomeEntry e : BiomeManager.getBiomes(list)) java.util.Collections.addAll(madeOf, list, e.biome, e.itemWeight);
        }
        for (BiomeManager.BiomeEntry e : BiomeManager.mcc$gameDesert()) madeOf.add(e.biome);
        return new BiomeMapReader.Map(before::getInts, after::getInts, madeOf);
    }

    /** What a biome of the layer's special places weighs beside the entries of the climate lists it was drawn for. */
    static final class Special {
        double weight;
        final Set<BiomeManager.BiomeType> lists = EnumSet.noneOf(BiomeManager.BiomeType.class);
    }

    interface SpecialBiomes {
        int biome(int place, int vanilla, int special);
    }

    /**
     * The biomes coremods choose where 1.7.10's biome layer placed a special one (mesa plateau, jungle, mega taiga), by biome id. GenLayerEdge made one
     * climate cell in 13 special and gave it one of 15 numbers; GenLayerBiome then took the climate's special biome instead of drawing from its list. So a
     * biome behind one number has 1/195 of the cells while the list's entries share 12/13: as an entry it would weigh the list's total / 180.
     * ChromatiCraft's Luminous Cliffs are placed this way only (DragonAPI's special biome registry).
     */
    static java.util.Map<Integer, Special> special(SpecialBiomes chosen) {
        java.util.Map<Integer, Special> out = new java.util.HashMap<>();
        try {
            // the plateaus share the hot cells: a plain one (index 0) in 1 of 3, the forested one (index 1) in the others
            special(out, chosen, 0, BiomeGenBase.mesaPlateau.biomeID, BiomeManager.BiomeType.DESERT, 1 / 3.0D);
            special(out, chosen, 1, BiomeGenBase.mesaPlateau_F.biomeID, BiomeManager.BiomeType.DESERT, 2 / 3.0D);
            special(out, chosen, 2, BiomeGenBase.jungle.biomeID, BiomeManager.BiomeType.WARM, 1);
            special(out, chosen, 3, BiomeGenBase.megaTaiga.biomeID, BiomeManager.BiomeType.COOL, 1);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not ask for the special biomes of the biome layer: {}", e.toString());
        }
        return out;
    }

    private static void special(java.util.Map<Integer, Special> out, SpecialBiomes chosen, int place, int vanilla, BiomeManager.BiomeType type, double share) {
        int total = 0;
        for (BiomeManager.BiomeEntry e : BiomeManager.getBiomes(type)) total += Math.max(0, e.itemWeight);
        if (type == BiomeManager.BiomeType.DESERT) for (BiomeManager.BiomeEntry e : BiomeManager.mcc$gameDesert()) total += e.itemWeight;
        for (int number = 1; number <= 15; number++) {
            int id = chosen.biome(place, vanilla, number);
            if (id == vanilla) continue;
            Special s = out.computeIfAbsent(id, k -> new Special());
            s.weight += share * total / 180.0D;
            s.lists.add(type);
        }
    }

    private static String describe(List<BiomePlacement.Entry> entries) {
        StringBuilder sb = new StringBuilder();
        for (BiomePlacement.Entry e : entries) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(e.biome().identifier()).append(" -> ").append(e.analog().identifier().getPath()).append(' ').append(e.weight());
        }
        return sb.toString();
    }

    /**
     * The vanilla overworld land biome whose climate a legacy biome shares, or null for a water, shore, Nether or End biome (the
     * legacy layers left water and shores to the terrain too). Dictionary tags decide first, then temperature and rainfall, then
     * the BiomeManager climate list.
     */
    static ResourceKey<Biome> analogFor(BiomeGenBase b, Set<BiomeManager.BiomeType> lists) {
        Set<Type> t = EnumSet.noneOf(Type.class);
        try {
            for (Type type : BiomeDictionary.getTypesForBiome(b)) if (type != null) t.add(type);
        } catch (RuntimeException | LinkageError ignored) {
            // no tags: climate values only
        }
        float temp = b.temperature;
        float rain = b.rainfall;
        int trees = b.theBiomeDecorator == null ? 0 : b.theBiomeDecorator.treesPerChunk;
        boolean wooded = t.contains(Type.FOREST) || t.contains(Type.CONIFEROUS) || t.contains(Type.JUNGLE) || trees >= 2;
        boolean land = t.contains(Type.PLAINS) || t.contains(Type.FOREST) || t.contains(Type.HILLS) || t.contains(Type.MOUNTAIN);
        if (t.contains(Type.NETHER) || t.contains(Type.END)) return null;
        if (!land && (t.contains(Type.OCEAN) || t.contains(Type.RIVER) || t.contains(Type.BEACH) || b.rootHeight < -0.5F)) return null;
        if (t.contains(Type.MUSHROOM)) return Biomes.MUSHROOM_FIELDS;
        if (t.contains(Type.MESA)) return wooded || trees > 0 ? Biomes.WOODED_BADLANDS : Biomes.BADLANDS;
        if (t.contains(Type.SNOWY) || t.contains(Type.FROZEN) || temp < 0.15F || b.getEnableSnow() || (lists.contains(BiomeManager.BiomeType.ICY) && lists.size() == 1)) {
            if (t.contains(Type.MOUNTAIN)) return Biomes.GROVE;
            return wooded ? Biomes.SNOWY_TAIGA : Biomes.SNOWY_PLAINS;
        }
        if (t.contains(Type.JUNGLE) || (temp >= 0.95F && rain >= 0.8F)) return Biomes.JUNGLE;
        if (t.contains(Type.SWAMP) || (rain >= 0.85F && temp >= 0.5F && b.rootHeight <= 0.0F)) return Biomes.SWAMP;
        if (t.contains(Type.SAVANNA)) return Biomes.SAVANNA;
        boolean sandy = t.contains(Type.SANDY) || t.contains(Type.DESERT) || b.topBlock == Blocks.sand;
        if ((sandy && (t.contains(Type.HOT) || t.contains(Type.DRY))) || (temp >= 1.0F && rain <= 0.2F)) return sandy ? Biomes.DESERT : Biomes.SAVANNA;
        if (t.contains(Type.MOUNTAIN) || b.rootHeight >= 1.0F) return wooded ? Biomes.WINDSWEPT_FOREST : Biomes.WINDSWEPT_HILLS;
        if (t.contains(Type.CONIFEROUS) || (wooded && (t.contains(Type.COLD) || temp <= 0.3F))) {
            return t.contains(Type.DENSE) ? Biomes.OLD_GROWTH_SPRUCE_TAIGA : Biomes.TAIGA;
        }
        boolean treelessPlain = t.contains(Type.PLAINS) && trees == 0 && !wooded && b.heightVariation <= 0.1F && b.rootHeight >= -0.3F && b.rootHeight <= 0.35F;
        if (!treelessPlain && (t.contains(Type.SPOOKY) || (t.contains(Type.DENSE) && wooded))) return Biomes.DARK_FOREST;
        if (wooded) return Biomes.FOREST;
        if (lists.contains(BiomeManager.BiomeType.DESERT) && lists.size() == 1) return temp >= 1.0F ? Biomes.SAVANNA : Biomes.PLAINS;
        if (temp <= 0.3F || (lists.contains(BiomeManager.BiomeType.COOL) && lists.size() == 1)) return trees > 0 ? Biomes.TAIGA : Biomes.PLAINS;
        return Biomes.PLAINS;
    }
}
