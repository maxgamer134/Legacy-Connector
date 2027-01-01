package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IClassification;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutation;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.LegacyMods;

/** The trees of legacy mods as the data Forestry CE reads trees from, like {@link SpeciesData} for bees; how they grow is code ({@link TreeGeneration}). */
final class TreeData {
    private TreeData() {}

    private static final String NO_GENUS = "arbor";

    // ---- ids ----

    private static ResourceLocation id(String uid, String prefix, String kind) {
        String[] p = SpeciesData.split(uid, prefix);
        return ResourceLocation.fromNamespaceAndPath(p[0], (LegacyMods.sharedWithModernMod(p[0]) ? "legacy_" : "") + kind + p[1]);
    }

    /** {@code extratrees.treeSitkaSpruce} is {@code extratrees:sitka_spruce}; {@code species} is the other prefix mods used. */
    static ResourceLocation speciesId(String uid) {
        String name = uid.substring(uid.indexOf('.') + 1);
        return id(uid, name.startsWith("species") ? "species" : "tree", "");
    }

    static ResourceLocation fruitId(String uid) {
        return id(uid, "fruit", "fruit_");
    }

    static ResourceLocation effectId(String uid) {
        return id(uid, "leaves", "tree_effect_");
    }

    // ---- species ----

    static void species(Map<String, Supplier<byte[]>> out) {
        Map<String, IAlleleTreeSpecies> genera = new LinkedHashMap<>();
        for (IAlleleTreeSpecies s : TreeRoot.legacySpecies()) {
            try {
                ResourceLocation id = ModernTrees.speciesId(s);
                out.put("data/" + id.getNamespace() + "/tree_species/" + id.getPath() + ".json", SpeciesData.bytes(speciesJson(s)));
                genera.putIfAbsent(genus(s), s);
            } catch (RuntimeException e) {
                AlleleRegistry.LOG.warn("Legacy tree species {} not written as modern data: {}", s.getUID(), e.toString());
            }
        }
        genera.forEach((genus, s) -> {
            if (SpeciesData.modernTaxon(genus)) return;
            JsonObject t = new JsonObject();
            t.addProperty("parent", family(s.getBranch()));
            t.addProperty("name", genus);
            t.addProperty("rank", "genus");
            out.put("data/" + ModernTrees.speciesId(s).getNamespace() + "/taxon/" + genus + ".json", SpeciesData.bytes(t));
        });
    }

    static String genus(IAlleleTreeSpecies s) {
        return s.getBranch() == null ? NO_GENUS : SpeciesData.genusName(s.getBranch());
    }

    /** The nearest group above that Forestry CE has as well. */
    private static String family(IClassification genus) {
        for (IClassification c = genus == null ? null : genus.getParent(); c != null; c = c.getParent()) {
            String name = SpeciesData.genusName(c);
            if (SpeciesData.modernTaxon(name)) return name;
        }
        return "plantae";
    }

    static JsonObject speciesJson(IAlleleTreeSpecies s) {
        JsonObject o = new JsonObject();
        o.addProperty("genus", genus(s));
        String binomial = s.getBinomial();
        o.addProperty("species", binomial == null || binomial.isBlank() ? ModernTrees.speciesId(s).getPath() : binomial.toLowerCase(Locale.ROOT));
        o.addProperty("dominant", s.isDominant());
        o.addProperty("glint", s.hasEffect());
        o.addProperty("secret", s.isSecret());
        o.addProperty("complexity", Math.max(1, s.getComplexity()));
        if (s.getAuthority() != null) o.addProperty("authority", s.getAuthority());
        o.addProperty("escritoire_color", s.getLeafColour(false) & 0xffffff);
        o.addProperty("temperature", Mutations.temperatureName(s.getTemperature()));
        o.addProperty("humidity", s.getHumidity().name().toLowerCase(Locale.ROOT));
        JsonObject genome = new JsonObject();
        IAllele[] template = TreeRoot.template(s);
        for (EnumTreeChromosome c : TreeGenome.TYPES) {
            Object v = c == EnumTreeChromosome.SPECIES ? null : ModernTrees.modernValue(c, template[c.ordinal()]);
            if (v == null) continue;
            JsonObject a = new JsonObject();
            a.add("value", v instanceof String text ? new JsonPrimitive(text) : SpeciesData.value(v));
            a.addProperty("dominant", template[c.ordinal()].isDominant());
            genome.add(ModernTrees.modern(c).id().toString(), a);
        }
        o.add("genome", genome);
        return o;
    }

    // ---- mutations ----

    /** How many conditions had to be left out. */
    static int mutations(Map<String, Supplier<byte[]>> out) {
        int n = 0, dropped = 0;
        List<IMutation> all = TreeRoot.INSTANCE == null ? List.of() : List.copyOf(TreeRoot.INSTANCE.mutations());
        List<String> names = OwnCondition.names(all);
        for (int i = 0; i < all.size(); i++) {
            IMutation m = all.get(i);
            if (!OwnCondition.usable(m)) continue;
            ResourceLocation result = ModernTrees.speciesId(m.getTemplate()[0]);
            JsonObject o = new JsonObject();
            o.addProperty("type", "forestry:tree_mutation");
            o.addProperty("first", ModernTrees.speciesId(m.getAllele0()).toString());
            o.addProperty("second", ModernTrees.speciesId(m.getAllele1()).toString());
            o.addProperty("result", result.toString());
            o.addProperty("chance", Math.min(1.0f, m.getBaseChance() / 100.0f));
            JsonArray conditions = OwnCondition.conditions(m, names.get(i));
            if (!OwnCondition.registered()) dropped += SpeciesData.own(conditions);
            o.add("conditions", conditions);
            String path = "tree_mutation/legacy_" + n++;
            o.addProperty("id", result.getNamespace() + ":" + path);
            out.put("data/" + result.getNamespace() + "/recipe/" + path + ".json", SpeciesData.bytes(o));
        }
        return dropped;
    }

    static void lang(JsonObject lang) {
        for (IAlleleTreeSpecies s : TreeRoot.legacySpecies()) {
            ResourceLocation id = ModernTrees.speciesId(s);
            String key = "allele.forestry.tree_species." + (id.getNamespace().equals("forestry") ? "" : id.getNamespace() + ".") + id.getPath();
            lang.addProperty(key, s.getName());
            String description = s.getDescription();
            if (description != null && !description.isBlank()) lang.addProperty(key + ".desc", description);
        }
    }
}
