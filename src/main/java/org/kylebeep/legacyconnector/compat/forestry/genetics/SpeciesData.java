package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import forestry.api.apiculture.ForestryActivityTypes;
import forestry.api.core.ToleranceType;
import forestry.api.core.genetics.alleles.IChromosome;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.forestry.api.apiculture.BeeManager;
import legacyconnector.v1_7_10.forestry.api.apiculture.EnumBeeChromosome;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IClassification;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutation;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutationCondition;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.neoforged.fml.ModList;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;

/**
 * Modern Forestry reads bee species, genera and mutations only from data, so the species and mutations legacy mods register in code are written
 * as that data every time packs load: {@code data/<ns>/bee_species/<path>.json}, {@code data/<ns>/taxon/<genus>.json} for genera modern
 * Forestry lacks, {@code data/<ns>/recipe/bee_mutation/legacy_<n>.json}, and the species names as translations.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class SpeciesData {
    private SpeciesData() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    // ---- ids ----

    static String[] split(String uid, String prefix) {
        int dot = uid.indexOf('.');
        String ns = dot > 0 ? uid.substring(0, dot) : "legacyconnector";
        String rest = dot > 0 ? uid.substring(dot + 1) : uid;
        if (rest.startsWith(prefix) && rest.length() > prefix.length()) rest = rest.substring(prefix.length());
        ns = ns.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
        String path = ModernGenomes.snake(rest).replace('.', '_').replaceAll("_+", "_");
        if (path.startsWith("_")) path = path.substring(1);
        return new String[] {ns, path};
    }

    /** The id a legacy species gets ({@code magicbees.speciesMystical} is {@code magicbees:mystical}; {@code legacy_} when a modern mod owns the namespace). */
    public static ResourceLocation idFor(String uid, String unused) {
        String[] p = split(uid, "species");
        String path = LegacyMods.sharedWithModernMod(p[0]) ? "legacy_" + p[1] : p[1];
        return ResourceLocation.fromNamespaceAndPath(p[0], path);
    }

    public static ResourceLocation effectId(String uid) {
        String[] p = split(uid, "effect");
        String path = (LegacyMods.sharedWithModernMod(p[0]) ? "legacy_" : "") + "bee_effect_" + p[1];
        return ResourceLocation.fromNamespaceAndPath(p[0], path);
    }

    public static ResourceLocation flowerTypeId(String type) {
        String t = type == null ? "none" : type.startsWith("flowers") && type.length() > 7 ? type.substring(7) : type;
        if (t.contains(":")) {
            ResourceLocation id = ResourceLocation.tryParse(t.toLowerCase(Locale.ROOT));
            if (id != null) return id;
        }
        return ResourceLocation.fromNamespaceAndPath("legacyconnector", "flower_type_" + ModernGenomes.snake(t).replaceAll("[^a-z0-9_]", "_"));
    }

    /** Each legacy species keeps its own jubilance (its own isJubilant), registered under this id. */
    public static ResourceLocation jubilanceId(String speciesUid) {
        ResourceLocation s = idFor(speciesUid, "");
        return ResourceLocation.fromNamespaceAndPath(s.getNamespace(), "legacy_jubilance/" + s.getPath());
    }

    public static String genusName(IClassification branch) {
        if (branch == null) return "apis";
        String s = branch.getScientific();
        if (s == null || s.isBlank()) s = branch.getUID().substring(branch.getUID().lastIndexOf('.') + 1);
        String n = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
        return n.isEmpty() ? "apis" : n;
    }

    // ---- generation ----

    static Supplier<byte[]> bytes(JsonElement json) {
        byte[] b = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
        return () -> b;
    }

    /** Species, genera and translations (the main pack). */
    public static final GeneratedPack.Contributor DATA = (type, out) -> {
        if (!org.kylebeep.legacyconnector.compat.forestry.ForestryBridge.active()) return;
        if (type == PackType.SERVER_DATA) {
            species(out);
            TreeData.species(out);
        }
        else lang(out);
    };

    /** Mutations (the recipe pack, so a data pack can replace one by id). */
    public static final GeneratedPack.Contributor MUTATIONS = (type, out) -> {
        if (type == PackType.SERVER_DATA && org.kylebeep.legacyconnector.compat.forestry.ForestryBridge.active()) mutations(out);
    };

    private static void species(Map<String, Supplier<byte[]>> out) {
        Set<String> genera = new LinkedHashSet<>();
        Map<String, String> genusNs = new LinkedHashMap<>();
        for (IAlleleBeeSpecies s : BeeRoot.legacySpecies()) {
            try {
                ResourceLocation id = ModernGenomes.speciesId(s);
                JsonObject json = speciesJson(s);
                String genus = json.get("genus").getAsString();
                genera.add(genus);
                genusNs.putIfAbsent(genus, id.getNamespace());
                out.put("data/" + id.getNamespace() + "/bee_species/" + id.getPath() + ".json", bytes(json));
            } catch (RuntimeException e) {
                AlleleRegistry.LOG.warn("Legacy bee species {} not written as modern data: {}", s.getUID(), e.toString());
            }
        }
        for (String genus : genera) {
            if (modernTaxon(genus)) continue;
            JsonObject t = new JsonObject();
            t.addProperty("parent", "apidae");
            t.addProperty("name", genus);
            t.addProperty("rank", "genus");
            out.put("data/" + genusNs.get(genus) + "/taxon/" + genus + ".json", bytes(t));
        }
    }

    /** Whether a loaded mod already defines this taxon in its data ({@code data/<modid>/taxon/<name>.json}). */
    static boolean modernTaxon(String name) {
        try {
            for (var info : ModList.get().getModFiles()) {
                for (var mod : info.getMods()) {
                    if (java.nio.file.Files.exists(info.getFile().findResource("data", mod.getModId(), "taxon", name + ".json"))) return true;
                }
            }
        } catch (RuntimeException ignored) {
            // no mod list (tests): assume a new genus
        }
        return false;
    }

    static JsonObject speciesJson(IAlleleBeeSpecies s) {
        JsonObject o = new JsonObject();
        o.addProperty("genus", genusName(s.getBranch()));
        String binomial = s.getBinomial();
        o.addProperty("species", binomial == null || binomial.isBlank() ? ModernGenomes.speciesId(s).getPath() : binomial.toLowerCase(Locale.ROOT));
        o.addProperty("dominant", s.isDominant());
        o.addProperty("glint", s.hasEffect());
        o.addProperty("secret", s.isSecret());
        o.addProperty("complexity", Math.max(1, s.getComplexity()));
        if (s.getAuthority() != null) o.addProperty("authority", s.getAuthority());
        o.addProperty("escritoire_color", s.getIconColour(0) & 0xffffff);
        o.addProperty("temperature", Mutations.temperatureName(s.getTemperature()));
        o.addProperty("humidity", s.getHumidity().name().toLowerCase(Locale.ROOT));
        // Forestry 4.x tinted the bee's outline with the first colour and its body with the second
        o.addProperty("outline", s.getIconColour(0) & 0xffffff);
        o.addProperty("body", s.getIconColour(1) & 0xffffff);
        o.add("products", products(s.getProductChances()));
        o.add("specialties", products(s.getSpecialtyChances()));
        o.addProperty("jubilance", jubilanceId(s.getUID()).toString());
        o.add("genome", genome(s));
        return o;
    }

    private static JsonArray products(Map chances) {
        JsonArray a = new JsonArray();
        if (chances == null) return a;
        for (Object e : chances.entrySet()) {
            Map.Entry entry = (Map.Entry) e;
            if (!(entry.getKey() instanceof ItemStack stack) || !(entry.getValue() instanceof Number chance)) continue;
            net.minecraft.world.item.ItemStack m = stack.mcc$modern();
            if (m == null || m.isEmpty()) continue;
            // Forestry 4.x chances were fractions already (0.3f = 30%); some mods gave percentages
            float c = chance.floatValue();
            a.add(org.kylebeep.legacyconnector.compat.forestry.ForestryRecipes.productJson(stack, c > 1.0f ? c / 100.0f : c));
        }
        return a;
    }

    private static JsonObject genome(IAlleleBeeSpecies s) {
        IAllele[] t = BeeManager.beeRoot.getTemplate(s.getUID());
        if (t == null) t = BeeManager.beeRoot.getDefaultTemplate();
        JsonObject g = new JsonObject();
        for (EnumBeeChromosome c : EnumBeeChromosome.VALUES) {
            IChromosome<?> mc = ModernGenomes.modern(c);
            if (mc == null || c == EnumBeeChromosome.SPECIES || c.ordinal() >= t.length || t[c.ordinal()] == null) continue;
            Object v = ModernGenomes.modernValue(c, t[c.ordinal()]);
            if (c == EnumBeeChromosome.NOCTURNAL && s.isNocturnal() && ForestryActivityTypes.DIURNAL.equals(v)) v = ForestryActivityTypes.NOCTURNAL;
            JsonElement value = value(v);
            if (value == null) continue;
            JsonObject a = new JsonObject();
            a.add("value", value);
            a.addProperty("dominant", t[c.ordinal()].isDominant());
            g.add(mc.id().toString(), a);
        }
        return g;
    }

    static JsonElement value(Object v) {
        if (v instanceof Number n) return new JsonPrimitive(n);
        if (v instanceof Boolean b) return new JsonPrimitive(b);
        if (v instanceof ResourceLocation r) return new JsonPrimitive(r.toString());
        if (v instanceof ToleranceType t) return new JsonPrimitive(t.name());
        if (v instanceof Vec3i p) {
            JsonArray a = new JsonArray();
            a.add(p.getX());
            a.add(p.getY());
            a.add(p.getZ());
            return a;
        }
        return null;
    }

    private static void mutations(Map<String, Supplier<byte[]>> out) {
        if (!(BeeManager.beeRoot instanceof BeeRoot root)) return;
        int n = 0, dropped = 0;
        List<IMutation> all = List.copyOf(root.mutations());
        List<String> names = OwnCondition.names(all);
        for (int i = 0; i < all.size(); i++) {
            IMutation m = all.get(i);
            IAllele[] t = m.getTemplate();
            if (m.getAllele0() == null || m.getAllele1() == null || t == null || t.length == 0 || t[0] == null) continue;
            ResourceLocation result = ModernGenomes.speciesId(t[0]);
            JsonObject o = new JsonObject();
            o.addProperty("type", "forestry:bee_mutation");
            o.addProperty("first", ModernGenomes.speciesId(m.getAllele0()).toString());
            o.addProperty("second", ModernGenomes.speciesId(m.getAllele1()).toString());
            o.addProperty("result", result.toString());
            o.addProperty("chance", Math.min(1.0f, m.getBaseChance() / 100.0f));
            JsonArray conds = OwnCondition.conditions(m, names.get(i));
            if (!OwnCondition.registered()) dropped += own(conds);
            o.add("conditions", conds);
            String path = "bee_mutation/legacy_" + (n++);
            // Forestry CE's recipe codecs read their own id from the file (as its data generator writes it)
            o.addProperty("id", result.getNamespace() + ":" + path);
            out.put("data/" + result.getNamespace() + "/recipe/" + path + ".json", bytes(o));
        }
        dropped += TreeData.mutations(out);
        if (dropped > 0) AlleleRegistry.LOG.info("{} legacy mutation conditions have no modern data form; they still apply to legacy callers", dropped);
    }

    /** Takes the mods' own conditions out, for a start at which nothing could register their type. */
    static int own(JsonArray conditions) {
        int n = 0;
        for (var it = conditions.iterator(); it.hasNext();) {
            if (!it.next().getAsJsonObject().get("type").getAsString().equals(OwnCondition.ID.toString())) continue;
            it.remove();
            n++;
        }
        return n;
    }

    private static void lang(Map<String, Supplier<byte[]>> out) {
        JsonObject lang = new JsonObject();
        for (IAlleleBeeSpecies s : BeeRoot.legacySpecies()) {
            ResourceLocation id = ModernGenomes.speciesId(s);
            String key = "allele.forestry.bee_species." + (id.getNamespace().equals("forestry") ? "" : id.getNamespace() + ".") + id.getPath();
            lang.addProperty(key, s.getName());
            String desc = s.getDescription();
            if (desc != null && !desc.isBlank()) lang.addProperty(key + ".desc", desc);
        }
        TreeData.lang(lang);
        if (lang.size() > 0) out.put("assets/legacyconnector_forestry/lang/en_us.json", bytes(lang));
    }
}
