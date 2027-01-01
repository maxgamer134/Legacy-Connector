package org.kylebeep.legacyconnector.compat.forestry.genetics;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleHandler;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;
import legacyconnector.v1_7_10.forestry.api.genetics.IClassification;
import legacyconnector.v1_7_10.forestry.api.genetics.IFruitFamily;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutation;
import legacyconnector.v1_7_10.forestry.api.genetics.ISpeciesRoot;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.compat.forestry.base.IAlleleRegistryBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IClassificationBase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@code AlleleManager.alleleRegistry}: every allele the legacy mods and the built-in set register, by UID and by chromosome, the species roots
 * (bees, trees, butterflies), classifications, fruit families and the blacklist; behaviour as Forestry 4.x's AlleleRegistry.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class AlleleRegistry extends IAlleleRegistryBase {
    public static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forestry");
    private final Map<String, IAllele> alleles = new LinkedHashMap<>();
    private final Map<IChromosomeType, Collection<IAllele>> byType = new HashMap<>();
    private final Map<IAllele, Set<IChromosomeType>> typesOf = new HashMap<>();
    private final Map<String, IAllele> deprecated = new LinkedHashMap<>();
    private final Map<String, ISpeciesRoot> roots = new LinkedHashMap<>();
    private final Map<String, IClassification> classifications = new LinkedHashMap<>();
    private final Map<String, IFruitFamily> fruitFamilies = new LinkedHashMap<>();
    private final List<IAlleleHandler> handlers = new ArrayList<>();
    private final Set<String> blacklist = new HashSet<>();

    public AlleleRegistry() {
        // Forestry 4.x's AlleleRegistry made the top of the tree itself; the roots add the rest (order, family)
        IClassification archaea = createAndRegisterClassification(IClassification.EnumClassLevel.DOMAIN, "archaea", "Archaea");
        IClassification bacteria = createAndRegisterClassification(IClassification.EnumClassLevel.DOMAIN, "bacteria", "Bacteria");
        IClassification eukarya = createAndRegisterClassification(IClassification.EnumClassLevel.DOMAIN, "eukarya", "Eukarya");
        createAndRegisterClassification(IClassification.EnumClassLevel.KINGDOM, "animalia", "Animalia");
        createAndRegisterClassification(IClassification.EnumClassLevel.KINGDOM, "plantae", "Plantae");
        createAndRegisterClassification(IClassification.EnumClassLevel.KINGDOM, "fungi", "Fungi");
        createAndRegisterClassification(IClassification.EnumClassLevel.KINGDOM, "protista", "Protista");
        eukarya.addMemberGroup(getClassification("kingdom.animalia"));
        eukarya.addMemberGroup(getClassification("kingdom.plantae"));
        eukarya.addMemberGroup(getClassification("kingdom.fungi"));
        eukarya.addMemberGroup(getClassification("kingdom.protista"));
        IClassification arthropoda = createAndRegisterClassification(IClassification.EnumClassLevel.PHYLUM, "arthropoda", "Arthropoda");
        getClassification("kingdom.animalia").addMemberGroup(arthropoda);
        IClassification insecta = createAndRegisterClassification(IClassification.EnumClassLevel.CLASS, "insecta", "Insecta");
        arthropoda.addMemberGroup(insecta);
        if (archaea == null || bacteria == null) throw new IllegalStateException();
    }

    // ---- species roots ----

    @Override public void registerSpeciesRoot(ISpeciesRoot root) { roots.put(root.getUID(), root); }
    @Override public Map getSpeciesRoot() { return Collections.unmodifiableMap(roots); }
    @Override public ISpeciesRoot getSpeciesRoot(String uid) { return roots.get(uid); }

    @Override
    public ISpeciesRoot getSpeciesRoot(ItemStack stack) {
        if (stack == null) return null;
        for (ISpeciesRoot root : roots.values()) if (root.isMember(stack)) return root;
        return null;
    }

    @Override
    public ISpeciesRoot getSpeciesRoot(Class clss) {
        if (clss == null) return null;
        for (ISpeciesRoot root : roots.values()) {
            Class member = root.getMemberClass();
            if (member != null && member.isAssignableFrom(clss)) return root;
        }
        return null;
    }

    @Override public boolean isIndividual(ItemStack stack) { return getSpeciesRoot(stack) != null; }

    @Override
    public IIndividual getIndividual(ItemStack stack) {
        ISpeciesRoot root = getSpeciesRoot(stack);
        return root == null ? null : root.getMember(stack);
    }

    // ---- alleles ----

    @Override public Map getRegisteredAlleles() { return Collections.unmodifiableMap(alleles); }

    @Override
    public void registerAllele(IAllele allele) {
        registerAllele(allele, new IChromosomeType[0]);
    }

    @Override
    public void registerAllele(IAllele allele, IChromosomeType[] types) {
        if (allele == null || allele.getUID() == null) return;
        for (IChromosomeType t : types) {
            if (t != null && t.getAlleleClass() != null && !t.getAlleleClass().isInstance(allele)) {
                throw new IllegalArgumentException("Allele class (" + allele.getClass() + ") does not match chromosome type (" + t.getName() + ").");
            }
        }
        IAllele previous = alleles.putIfAbsent(allele.getUID(), allele);
        IAllele known = previous == null ? allele : previous;
        Set<IChromosomeType> set = typesOf.computeIfAbsent(known, k -> new HashSet<>());
        for (IChromosomeType t : types) {
            if (t != null && set.add(t)) byType.computeIfAbsent(t, k -> new ArrayList<>()).add(known);
        }
        if (previous == null) {
            if (allele instanceof IAlleleSpecies species && species.getBranch() != null) species.getBranch().addMemberSpecies(species);
            for (IAlleleHandler h : handlers) h.onRegisterAllele(allele);
        }
    }

    @Override public Map getDeprecatedAlleleReplacements() { return Collections.unmodifiableMap(deprecated); }

    @Override
    public void registerDeprecatedAlleleReplacement(String uid, IAllele replacement) {
        if (uid != null && replacement != null) deprecated.putIfAbsent(uid, replacement);
    }

    @Override
    public IAllele getAllele(String uid) {
        if (uid == null) return null;
        IAllele a = alleles.get(uid);
        if (a == null) a = deprecated.get(uid);
        if (a == null) a = ModernGenomes.aliasAllele(uid);
        if (a == null) a = ModernTrees.named(uid);
        return a;
    }

    @Override
    public Collection getRegisteredAlleles(IChromosomeType type) {
        Collection<IAllele> c = byType.get(type);
        return c == null ? List.of() : Collections.unmodifiableCollection(c);
    }

    /** The chromosome types an allele was registered for. */
    public Set<IChromosomeType> typesOf(IAllele allele) {
        Set<IChromosomeType> s = typesOf.get(allele);
        return s == null ? Set.of() : s;
    }

    /** First registered allele of this chromosome whose value test matches (built-in alleles come first). */
    public IAllele find(IChromosomeType type, java.util.function.Predicate<IAllele> test) {
        for (IAllele a : (Collection<IAllele>) getRegisteredAlleles(type)) if (test.test(a)) return a;
        return null;
    }

    // ---- classifications ----

    @Override public Map getRegisteredClassifications() { return Collections.unmodifiableMap(classifications); }

    @Override
    public void registerClassification(IClassification c) {
        if (c == null) return;
        if (classifications.containsKey(c.getUID())) {
            throw new RuntimeException(String.format("Could not add new classification '%s', because the key is already taken by %s.", c.getUID(),
                    classifications.get(c.getUID())));
        }
        classifications.put(c.getUID(), c);
        for (IAlleleHandler h : handlers) h.onRegisterClassification(c);
    }

    @Override
    public IClassification createAndRegisterClassification(IClassification.EnumClassLevel level, String uid, String scientific) {
        return createAndRegisterClassification(level, uid, scientific, new IClassification[0]);
    }

    @Override
    public IClassification createAndRegisterClassification(IClassification.EnumClassLevel level, String uid, String scientific, IClassification[] members) {
        Classification c = new Classification(level, uid, scientific);
        registerClassification(c);
        for (IClassification m : members) c.addMemberGroup(m);
        return c;
    }

    @Override public IClassification getClassification(String uid) { return classifications.get(uid); }

    // ---- fruit families, handlers, blacklist ----

    @Override public Map getRegisteredFruitFamilies() { return Collections.unmodifiableMap(fruitFamilies); }
    @Override public void registerFruitFamily(IFruitFamily family) { if (family != null) fruitFamilies.put(family.getUID(), family); }
    @Override public IFruitFamily getFruitFamily(String uid) { return fruitFamilies.get(uid); }
    @Override public void registerAlleleHandler(IAlleleHandler handler) { if (handler != null) handlers.add(handler); }
    @Override public void blacklistAllele(String uid) { if (uid != null) blacklist.add(uid); }
    @Override public Collection getAlleleBlacklist() { return Collections.unmodifiableSet(blacklist); }
    @Override public boolean isBlacklisted(String uid) { return blacklist.contains(uid); }

    @Override
    public ItemStack getMutationNoteStack(com.mojang.authlib.GameProfile researcher, IMutation mutation) {
        return mutation instanceof legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeMutation ? TreeMutation.note(researcher, mutation)
                : ModernGenomes.mutationNote(researcher, mutation);
    }

    @Override
    public ItemStack getSpeciesNoteStack(com.mojang.authlib.GameProfile researcher, IAlleleSpecies species) {
        return ModernGenomes.speciesNote(researcher, species);
    }

    /** IClassification as Forestry 4.x's Classification: UID {@code <level>.<uid>}, name from {@code for.classification.<uid>}. */
    public static final class Classification extends IClassificationBase {
        private final EnumClassLevel level;
        private final String uid, scientific;
        private IClassification parent;
        private final List<IClassification> groups = new ArrayList<>();
        private final List<IAlleleSpecies> species = new ArrayList<>();

        public Classification(EnumClassLevel level, String uid, String scientific) {
            this.level = level;
            this.uid = level.name().toLowerCase(java.util.Locale.ENGLISH) + "." + uid;
            this.scientific = scientific;
        }

        @Override public EnumClassLevel getLevel() { return level; }
        @Override public String getUID() { return uid; }
        @Override public String getName() { return LegacyAlleles.name("for." + uid, scientific); }
        @Override public String getScientific() { return scientific; }
        @Override public String getDescription() { return LegacyAlleles.name("for." + uid + ".description", ""); }
        @Override public IClassification[] getMemberGroups() { return groups.toArray(new IClassification[0]); }

        @Override
        public void addMemberGroup(IClassification group) {
            if (group == null || groups.contains(group)) return;
            groups.add(group);
            group.setParent(this);
        }

        @Override public IAlleleSpecies[] getMemberSpecies() { return species.toArray(new IAlleleSpecies[0]); }
        @Override public void addMemberSpecies(IAlleleSpecies s) { if (s != null && !species.contains(s)) species.add(s); }
        @Override public IClassification getParent() { return parent; }
        @Override public void setParent(IClassification parent) { this.parent = parent; }
        @Override public String toString() { return uid; }
    }
}
