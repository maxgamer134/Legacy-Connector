package org.kylebeep.legacyconnector.compat.forestry.genetics;

import forestry.api.IForestryApi;
import forestry.api.arboriculture.ForestryFruits;
import forestry.api.arboriculture.ForestryTreeSpecies;
import forestry.api.arboriculture.ITreeSpecies;
import forestry.api.arboriculture.genetics.ITreeSpeciesType;
import forestry.api.core.genetics.ForestrySpeciesTypes;
import forestry.api.core.genetics.IGenome;
import forestry.api.core.genetics.alleles.Allele;
import forestry.api.core.genetics.alleles.AllelePair;
import forestry.api.core.genetics.alleles.ChromosomeFactory;
import forestry.api.core.genetics.alleles.IChromosome;
import forestry.api.core.genetics.alleles.TreeChromosomes;
import com.mojang.serialization.Codec;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleFruit;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleLeafEffect;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpecies;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITree;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleBoolean;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleFloat;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleInteger;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutation;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView;

/**
 * Forestry 4's trees and Forestry CE's, each as the other. Three of Forestry 4's chromosomes CE has no more (growth, plant type, territory): its trees get them
 * back as chromosomes of this layer's, whose value is the allele's old name, or nothing for the one Forestry 4 gave the species. A sapling nobody changed
 * is then the same item as one of CE's own.
 */
public final class ModernTrees {
    private ModernTrees() {}

    public static final IChromosome<String> GROWTH = own("growth"), PLANT = own("plant"), TERRITORY = own("territory");

    private static final Map<ResourceLocation, IAlleleTreeSpecies> SPECIES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, IAllele> FRUITS = new ConcurrentHashMap<>(), EFFECTS = new ConcurrentHashMap<>();
    private static volatile Map<ResourceLocation, IAlleleTreeSpecies> ownById = Map.of();
    private static volatile int ownByIdSize = -1;

    private static IChromosome<String> own(String name) {
        return ChromosomeFactory.valueChromosome(ResourceLocation.fromNamespaceAndPath("legacyconnector", name), Codec.STRING,
                v -> v.isEmpty() ? "default" : v.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_"));
    }

    // ---- chromosomes ----

    static IChromosome<?> modern(EnumTreeChromosome c) {
        return switch (c) {
            case SPECIES -> TreeChromosomes.SPECIES;
            case GROWTH -> GROWTH;
            case HEIGHT -> TreeChromosomes.HEIGHT;
            case FERTILITY -> TreeChromosomes.SAPLINGS;
            case FRUITS -> TreeChromosomes.FRUIT;
            case YIELD -> TreeChromosomes.YIELD;
            case PLANT -> PLANT;
            case SAPPINESS -> TreeChromosomes.SAPPINESS;
            case TERRITORY -> TERRITORY;
            case EFFECT -> TreeChromosomes.EFFECT;
            case MATURATION -> TreeChromosomes.MATURATION;
            case GIRTH -> TreeChromosomes.GIRTH;
            case FIREPROOF -> TreeChromosomes.FIREPROOF;
        };
    }

    /** The modern value of a legacy allele on this chromosome, or null if it has none. */
    static Object modernValue(EnumTreeChromosome c, IAllele a) {
        if (a == null) return null;
        return switch (c) {
            case SPECIES -> a instanceof IAlleleTreeSpecies ? speciesId(a) : null;
            case HEIGHT, FERTILITY, YIELD, SAPPINESS -> a instanceof IAlleleFloat f ? (Object) f.getValue() : null;
            case MATURATION, GIRTH -> a instanceof IAlleleInteger i ? (Object) i.getValue() : null;
            case FIREPROOF -> a instanceof IAlleleBoolean b ? (Object) b.getValue() : null;
            case FRUITS -> a instanceof IAlleleFruit ? fruitId(a) : null;
            case EFFECT -> a instanceof IAlleleLeafEffect ? effectId(a) : null;
            case GROWTH, PLANT, TERRITORY -> a.getUID();
        };
    }

    private static IAllele legacy(EnumTreeChromosome c, Allele<?> a, ResourceLocation species) {
        Object v = a.value();
        return switch (c) {
            case SPECIES -> speciesFor((ResourceLocation) v);
            case FRUITS -> fruitFor((ResourceLocation) v);
            case EFFECT -> effectFor((ResourceLocation) v);
            case GROWTH, PLANT, TERRITORY -> {
                IAllele known = ((String) v).isEmpty() ? null : LegacyAlleles.registry().getAllele((String) v);
                yield known != null && TreeGenome.fits(c, known) ? known : LegacyAlleles.registry().getAllele(TreeTable.allele(species, c));
            }
            default -> valueAllele(c, v, a.dominant());
        };
    }

    private static synchronized IAllele valueAllele(EnumTreeChromosome c, Object value, boolean dominant) {
        AlleleRegistry reg = LegacyAlleles.registry();
        IAllele found = reg.find(c, x -> same(value, modernValue(c, x)) && x.isDominant() == dominant);
        if (found == null) found = reg.find(c, x -> same(value, modernValue(c, x)));
        if (found != null) return found;
        String name = String.valueOf(value).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
        found = value instanceof Float f ? new LegacyAlleles.FloatAllele("legacyconnector", "tree" + c.getName(), name, f, dominant)
                : value instanceof Integer i ? new LegacyAlleles.IntAllele("legacyconnector", "tree" + c.getName(), name, i, dominant) : null;
        if (found != null) reg.registerAllele(found, new IChromosomeType[] {c});
        return found;
    }

    private static boolean same(Object a, Object b) {
        return a instanceof Float f && b instanceof Float g ? Math.abs(f - g) < 1.0e-4f : a != null && a.equals(b);
    }

    // ---- species, fruits, effects ----

    /** Every species and fruit Forestry CE defines under Forestry 4's name for it, or for a new one the name it would have had. */
    public static void registerAliases(AlleleRegistry reg) {
        for (TreeTable.Row row : TreeTable.BY_NAME.values()) alias(row.modern());
        for (ResourceLocation id : ModernGenomes.constants(ForestryTreeSpecies.class).keySet()) alias(id);
        for (ResourceLocation id : ModernGenomes.constants(ForestryFruits.class).keySet()) fruitFor(id);
    }

    /** The id a species has in Forestry CE: an alias's own, or that of the data made of it. */
    static ResourceLocation speciesId(IAllele a) {
        return a instanceof TreeSpecies.Alias alias ? alias.modern : TreeData.speciesId(a.getUID());
    }

    /** The legacy species for a modern id: the one a mod made it of, else an alias. */
    static IAlleleTreeSpecies speciesFor(ResourceLocation id) {
        if (id == null) return null;
        IAlleleTreeSpecies known = SPECIES.get(id);
        if (known == null) known = own(id);
        return known != null ? known : alias(id);
    }

    /** The species a legacy mod made; null for one of Forestry CE's or of a mod for it. */
    static IAlleleTreeSpecies own(ResourceLocation id) {
        Collection<?> all = LegacyAlleles.registry().getRegisteredAlleles(EnumTreeChromosome.SPECIES);
        if (all.size() != ownByIdSize) {
            Map<ResourceLocation, IAlleleTreeSpecies> made = new HashMap<>();
            int size = all.size();
            for (IAlleleTreeSpecies s : TreeRoot.legacySpecies()) made.putIfAbsent(speciesId(s), s);
            ownById = made;
            ownByIdSize = size;
        }
        return ownById.get(id);
    }

    private static synchronized IAlleleTreeSpecies alias(ResourceLocation id) {
        IAlleleTreeSpecies known = SPECIES.get(id);
        if (known != null) return known;
        TreeTable.Row row = TreeTable.BY_MODERN.get(id);
        String uid = row != null ? row.uid() : ModernGenomes.legacyUid(id, "tree");
        // Forestry CE has given some of the old names to other trees: its cherry is the vanilla one
        if (row == null && id.getNamespace().equals("forestry") && TreeTable.BY_NAME.containsKey(uid.substring("forestry.tree".length()))) uid += "Modern";
        TreeSpecies.Alias alias = new TreeSpecies.Alias(uid, id, row, TreeRoot.branch(row, id));
        SPECIES.put(id, alias);
        LegacyAlleles.registry().registerAllele(alias, new IChromosomeType[] {EnumTreeChromosome.SPECIES});
        return alias;
    }

    static ResourceLocation fruitId(IAllele a) {
        return a instanceof TreeAlleles.Fruit f ? f.modern : TreeData.fruitId(a.getUID());
    }

    static synchronized IAllele fruitFor(ResourceLocation id) {
        IAllele known = FRUITS.get(id);
        if (known != null) return known;
        known = LegacyAlleles.registry().find(EnumTreeChromosome.FRUITS, x -> id.equals(fruitId(x)));
        if (known == null) known = TreeAlleles.fruit(LegacyAlleles.registry(), id);
        FRUITS.put(id, known);
        return known;
    }

    static ResourceLocation effectId(IAllele a) {
        return a instanceof TreeAlleles.Effect e ? e.modern : TreeData.effectId(a.getUID());
    }

    static synchronized IAllele effectFor(ResourceLocation id) {
        IAllele known = EFFECTS.get(id);
        if (known != null) return known;
        known = LegacyAlleles.registry().find(EnumTreeChromosome.EFFECT, x -> id.equals(effectId(x)));
        if (known == null) {
            String path = id.getPath().replace("tree_effect_", "");
            known = new TreeAlleles.Effect(ModernGenomes.legacyUid(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), path), "leaves"), id);
            LegacyAlleles.registry().registerAllele(known, new IChromosomeType[] {EnumTreeChromosome.EFFECT});
        }
        EFFECTS.put(id, known);
        return known;
    }

    /** A name of Forestry 4's kind that no mod has registered: a tree, fruit or leaf effect a mod for Forestry CE added. */
    static IAllele named(String uid) {
        int dot = uid.indexOf('.');
        ITreeSpeciesType type = dot <= 0 ? null : type();
        if (type == null) return null;
        String ns = uid.substring(0, dot).toLowerCase(Locale.ROOT), rest = uid.substring(dot + 1);
        if (rest.startsWith("tree") && rest.length() > 4) {
            ResourceLocation id = ResourceLocation.tryBuild(ns, ModernGenomes.snake(rest.substring(4)));
            return id != null && type.getSpeciesSafe(id) != null ? speciesFor(id) : null;
        }
        boolean fruit = rest.startsWith("fruit") && rest.length() > 5;
        if (!fruit && !(rest.startsWith("leaves") && rest.length() > 6)) return null;
        ResourceLocation id = ResourceLocation.tryBuild(ns, (fruit ? "fruit_" : "tree_effect_") + ModernGenomes.snake(rest.substring(fruit ? 5 : 6)));
        if (id == null) return null;
        try {
            if (fruit) return type.getFruitSafe(id) == null ? null : fruitFor(id);
            return type.getTreeEffect(id) == null ? null : effectFor(id);
        } catch (RuntimeException unknown) {
            return null;
        }
    }

    // ---- genomes and individuals ----

    /** Null as long as Forestry CE has not made its types. */
    public static ITreeSpeciesType type() {
        try {
            return IForestryApi.INSTANCE.getGeneticManager().getSpeciesType(ForestrySpeciesTypes.TREE, ITreeSpeciesType.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static ITreeSpecies speciesOf(legacyconnector.v1_7_10.forestry.api.genetics.IGenome genome, ITreeSpeciesType t) {
        IAllele active = genome == null ? null : genome.getActiveAllele(EnumTreeChromosome.SPECIES);
        ITreeSpecies s = active == null ? null : t.getSpeciesSafe(speciesId(active));
        return s != null ? s : t.getDefaultSpecies();
    }

    /** The alleles of a legacy genome, with the species' own for what it leaves out. */
    static Map<IChromosome<?>, AllelePair<?>> pairs(legacyconnector.v1_7_10.forestry.api.genetics.IGenome genome, ITreeSpecies species) {
        Map<IChromosome<?>, AllelePair<?>> out = new LinkedHashMap<>(species.getDefaultGenome().getChromosomes());
        if (genome == null) return out;
        for (EnumTreeChromosome c : TreeGenome.TYPES) {
            IChromosome<?> mc = modern(c);
            AllelePair<?> normal = out.get(mc);
            IAllele first = genome.getActiveAllele(c), second = genome.getInactiveAllele(c);
            Object a = modernValue(c, first), b = modernValue(c, second);
            if (normal == null || a == null || c == EnumTreeChromosome.SPECIES) continue;
            if (b == null) {
                b = a;
                second = first;
            }
            if (TreeAlleles.OWN.contains(c)) {
                String usual = normal.active().value().equals("") ? TreeTable.allele(species.id(), c) : (String) normal.active().value();
                if (a.equals(usual) && b.equals(usual)) continue;
                out.put(mc, AllelePair.create(Allele.of(a, first.isDominant()), Allele.of(b, second.isDominant())));
            } else {
                out.put(mc, AllelePair.create(allele(a, first, normal.active()), allele(b, second, normal.active())));
            }
        }
        IAllele inactive = genome.getInactiveAllele(EnumTreeChromosome.SPECIES);
        ITreeSpecies second = inactive == null ? null : species.getType().getSpeciesSafe(speciesId(inactive));
        if (second != null && second != species)
            out.put(TreeChromosomes.SPECIES, AllelePair.create(Allele.of(species.id(), species.isDominant()), Allele.of(second.id(), second.isDominant())));
        return out;
    }

    /** One of Forestry's own values that the species has anyway is the species' allele, so that both are the same item. */
    private static Allele<Object> allele(Object value, IAllele legacy, Allele<?> normal) {
        if (legacy.getUID().startsWith("forestry.") && same(value, normal.value())) {
            @SuppressWarnings("unchecked") Allele<Object> out = (Allele<Object>) normal;
            return out;
        }
        return Allele.of(value, legacy.isDominant());
    }

    static IGenome toModernGenome(legacyconnector.v1_7_10.forestry.api.genetics.IGenome genome) {
        ITreeSpecies s = speciesOf(genome, type());
        return s.createIndividualFromPairs(pairs(genome, s)).getGenome();
    }

    public static forestry.api.arboriculture.genetics.ITree toModern(ITree legacy) {
        ITreeSpecies s = speciesOf(legacy.getGenome(), type());
        forestry.api.arboriculture.genetics.ITree tree = s.createIndividualFromPairs(pairs(legacy.getGenome(), s));
        if (legacy.getMate() != null) tree.setMate(toModernGenome(legacy.getMate()));
        if (legacy.isAnalyzed()) tree.analyze();
        return tree;
    }

    static TreeGenome toLegacyGenome(IGenome g) {
        var out = new legacyconnector.v1_7_10.forestry.api.genetics.IChromosome[TreeGenome.TYPES.length];
        ResourceLocation species = g.getActiveValue(TreeChromosomes.SPECIES);
        for (EnumTreeChromosome c : TreeGenome.TYPES) {
            IChromosome<?> mc = modern(c);
            IAllele a, b;
            if (g.getKaryotype().contains(mc)) {
                AllelePair<?> p = g.getAllelePair(mc);
                a = legacy(c, p.active(), species);
                b = legacy(c, p.inactive(), species);
            } else {
                a = b = LegacyAlleles.registry().getAllele(TreeTable.allele(species, c));
            }
            if (a != null) out[c.ordinal()] = new Genome.Chromosome(a, b);
        }
        return new TreeGenome(out);
    }

    public static TreeIndividual toLegacy(forestry.api.arboriculture.genetics.ITree m) {
        TreeIndividual out = new TreeIndividual(toLegacyGenome(m.getGenome()), m.getMateOptional().map(ModernTrees::toLegacyGenome).orElse(null));
        out.analyzed = m.isAnalyzed();
        return out;
    }

    // ---- mutations ----

    /** Forestry CE's mutation of the same two species with the same result; null if it has none. */
    static forestry.api.core.genetics.IMutation<ITreeSpecies> mutation(IMutation m) {
        ITreeSpeciesType t = type();
        if (t == null || m == null || !OwnCondition.usable(m)) return null;
        ITreeSpecies first = t.getSpeciesSafe(speciesId(m.getAllele0())), second = t.getSpeciesSafe(speciesId(m.getAllele1())),
                result = t.getSpeciesSafe(speciesId(m.getTemplate()[0]));
        if (first == null || second == null || result == null) return null;
        for (var found : t.getMutations().getCombinations(first, second)) if (found.getResult() == result) return found;
        return null;
    }

    /** All that Forestry CE knows, those made of a legacy mod's among them; none before a world's data is there. */
    static List<forestry.api.core.genetics.IMutation<ITreeSpecies>> mutations() {
        ITreeSpeciesType t = type();
        var manager = t == null ? null : t.getMutations();
        return manager == null ? List.of() : manager.getAllMutations();
    }

    static BlockGetter getter(IBlockAccess world) {
        BlockGetter out = world instanceof World w ? w.mcc$access() : world instanceof BlockAccessView v ? v.getter() : null;
        return out == null ? EmptyBlockGetter.INSTANCE : out;
    }
}
