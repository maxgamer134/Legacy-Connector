package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.mojang.authlib.GameProfile;
import forestry.api.IForestryApi;
import forestry.api.apiculture.genetics.BeeLifeStage;
import forestry.api.core.genetics.ILifeStage;
import forestry.api.core.genetics.capability.IIndividualHandlerItem;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.forestry.api.apiculture.EnumBeeChromosome;
import legacyconnector.v1_7_10.forestry.api.apiculture.EnumBeeType;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeSpecies;
import legacyconnector.v1_7_10.forestry.api.apiculture.IApiaristTracker;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBee;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeGenome;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeHousing;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeListener;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeModifier;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeekeepingLogic;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeekeepingMode;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosome;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;
import legacyconnector.v1_7_10.forestry.api.genetics.IClassification;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutation;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.compat.forestry.base.IBeeRootBase;
import org.kylebeep.legacyconnector.compat.forestry.housing.Housings;

/**
 * {@code BeeManager.beeRoot}: Forestry 4.x's BeeHelper. Templates and mutations the legacy mods register are kept here (and become modern data,
 * {@link SpeciesData}); bee items are modern Forestry's own, read and made through modern Forestry; beekeeping logic is modern Forestry's.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class BeeRoot extends IBeeRootBase {
    public static final String UID = "rootBees";
    private final Map<String, IAllele[]> templates = new LinkedHashMap<>();
    private final List<IMutation> mutations = new ArrayList<>();
    private final Map<ItemStack, Float> catalysts = new LinkedHashMap<>();
    private final BeeTrackers trackers = new BeeTrackers(this::resetBeekeepingMode);
    private final List<IBeekeepingMode> modes = new ArrayList<>();
    private volatile IBeekeepingMode mode;
    private IAllele[] defaultTemplate;

    public BeeRoot() {
        AlleleRegistry reg = LegacyAlleles.registry();
        IClassification order = reg.createAndRegisterClassification(IClassification.EnumClassLevel.ORDER, "hymnoptera", "Hymnoptera");
        IClassification insecta = reg.getClassification("class.insecta");
        if (insecta != null) insecta.addMemberGroup(order);
        IClassification family = reg.createAndRegisterClassification(IClassification.EnumClassLevel.FAMILY, "apidae", "Apidae");
        order.addMemberGroup(family);
        for (String[] m : Mutations.Mode.FORESTRY_MODES) registerBeekeepingMode(new Mutations.Mode(m[0]));
    }

    // ---- identity ----

    @Override public String getUID() { return UID; }
    @Override public Class getMemberClass() { return IBee.class; }

    @Override
    public int getSpeciesCount() {
        int n = 0;
        for (IAllele a : (Collection<IAllele>) LegacyAlleles.registry().getRegisteredAlleles(EnumBeeChromosome.SPECIES)) {
            if (a instanceof IAlleleSpecies s && s.isCounted() && !s.isSecret()) n++;
        }
        return n;
    }

    @Override public IChromosomeType[] getKaryotype() { return EnumBeeChromosome.VALUES.clone(); }
    @Override public IChromosomeType getKaryotypeKey() { return EnumBeeChromosome.SPECIES; }

    // ---- members (modern bee items) ----

    private static forestry.api.core.genetics.IIndividual modernIndividual(ItemStack stack) {
        if (stack == null) return null;
        net.minecraft.world.item.ItemStack m = stack.mcc$modern();
        return m == null || m.isEmpty() ? null : IIndividualHandlerItem.getIndividual(m);
    }

    @Override
    public boolean isMember(ItemStack stack) {
        return modernIndividual(stack) instanceof forestry.api.apiculture.genetics.IBee;
    }

    @Override
    public boolean isMember(ItemStack stack, int type) {
        return isMember(stack) && getType(stack).ordinal() == type;
    }

    @Override public boolean isMember(IIndividual individual) { return individual instanceof IBee; }

    @Override
    public IBee getMember(ItemStack stack) {
        return modernIndividual(stack) instanceof forestry.api.apiculture.genetics.IBee bee ? ModernGenomes.toLegacy(bee) : null;
    }

    @Override
    public IBee getMember(NBTTagCompound nbt) {
        return nbt == null ? null : new Bee(nbt);
    }

    @Override
    public EnumBeeType getType(ItemStack stack) {
        if (stack == null) return EnumBeeType.NONE;
        net.minecraft.world.item.ItemStack m = stack.mcc$modern();
        if (m == null || m.isEmpty() || !isMember(stack)) return EnumBeeType.NONE;
        ILifeStage stage = IIndividualHandlerItem.getLifeStage(m);
        if (stage == null) return EnumBeeType.NONE;
        try {
            return EnumBeeType.valueOf(stage.getSerializedName().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return EnumBeeType.NONE;
        }
    }

    @Override public boolean isDrone(ItemStack stack) { return getType(stack) == EnumBeeType.DRONE; }

    @Override
    public boolean isMated(ItemStack stack) {
        IBee bee = getMember(stack);
        return bee != null && bee.getMate() != null;
    }

    @Override
    public ItemStack getMemberStack(IIndividual individual, int type) {
        if (!(individual instanceof IBee bee) || type < 0 || type >= EnumBeeType.VALUES.length || EnumBeeType.VALUES[type] == EnumBeeType.NONE) return null;
        BeeLifeStage stage = BeeLifeStage.valueOf(EnumBeeType.VALUES[type].name());
        return ItemStack.mcc$wrap(ModernGenomes.toModern(bee).createStack(stage));
    }

    @Override
    public IBee getBee(World world, IBeeGenome genome) {
        return new Bee(genome instanceof Genome g ? g : new Genome(genome.getChromosomes()));
    }

    @Override
    public IBee getBee(World world, IBeeGenome genome, IBee mate) {
        Bee b = getBee(world, genome) instanceof Bee x ? x : null;
        if (b != null && mate != null) b.mate(mate);
        return b;
    }

    // ---- templates ----

    @Override
    public void registerTemplate(IAllele[] template) {
        if (template != null && template.length > 0 && template[0] != null) registerTemplate(template[0].getUID(), template);
    }

    @Override
    public void registerTemplate(String uid, IAllele[] template) {
        if (uid == null || template == null) return;
        templates.put(uid, template.clone());
    }

    @Override
    public IAllele[] getTemplate(String uid) {
        IAllele[] t = templates.get(uid);
        if (t != null) return t.clone();
        IAllele species = LegacyAlleles.registry().getAllele(uid);
        if (species instanceof BeeSpecies b && b.isAlias()) {
            IAllele[] d = getDefaultTemplate();
            d[EnumBeeChromosome.SPECIES.ordinal()] = species;
            return d;
        }
        return null;
    }

    /** Forestry 4.x BeeDefinition's default template (Forest). */
    @Override
    public IAllele[] getDefaultTemplate() {
        if (defaultTemplate == null) {
            AlleleRegistry r = LegacyAlleles.registry();
            IAllele[] t = new IAllele[EnumBeeChromosome.VALUES.length];
            t[EnumBeeChromosome.SPECIES.ordinal()] = r.getAllele("forestry.speciesForest");
            t[EnumBeeChromosome.SPEED.ordinal()] = r.getAllele("forestry.speedSlowest");
            t[EnumBeeChromosome.LIFESPAN.ordinal()] = r.getAllele("forestry.lifespanShorter");
            t[EnumBeeChromosome.FERTILITY.ordinal()] = r.getAllele("forestry.fertilityNormal");
            t[EnumBeeChromosome.TEMPERATURE_TOLERANCE.ordinal()] = r.getAllele("forestry.toleranceNone");
            t[EnumBeeChromosome.NOCTURNAL.ordinal()] = r.getAllele("forestry.boolFalse");
            t[EnumBeeChromosome.HUMIDITY_TOLERANCE.ordinal()] = r.getAllele("forestry.toleranceNone");
            t[EnumBeeChromosome.TOLERANT_FLYER.ordinal()] = r.getAllele("forestry.boolFalse");
            t[EnumBeeChromosome.CAVE_DWELLING.ordinal()] = r.getAllele("forestry.boolFalse");
            t[EnumBeeChromosome.FLOWER_PROVIDER.ordinal()] = r.getAllele("forestry.flowersVanilla");
            t[EnumBeeChromosome.FLOWERING.ordinal()] = r.getAllele("forestry.floweringSlowest");
            t[EnumBeeChromosome.TERRITORY.ordinal()] = r.getAllele("forestry.territoryAverage");
            t[EnumBeeChromosome.EFFECT.ordinal()] = r.getAllele("forestry.effectNone");
            defaultTemplate = t;
        }
        return defaultTemplate.clone();
    }

    @Override
    public IAllele[] getRandomTemplate(Random rand) {
        if (templates.isEmpty()) return getDefaultTemplate();
        List<IAllele[]> all = new ArrayList<>(templates.values());
        return all.get(rand.nextInt(all.size())).clone();
    }

    @Override public Map getGenomeTemplates() { return Collections.unmodifiableMap(templates); }

    /** Templates for the species a legacy mod registered (not the aliases of modern ones), uid to alleles. */
    public Map<String, IAllele[]> templates() {
        return templates;
    }

    @Override
    public ArrayList getIndividualTemplates() {
        ArrayList out = new ArrayList();
        for (IAllele[] t : templates.values()) out.add(templateAsIndividual(t));
        return out;
    }

    @Override
    public IChromosome[] templateAsChromosomes(IAllele[] template) {
        return templateAsChromosomes(template, template);
    }

    @Override
    public IChromosome[] templateAsChromosomes(IAllele[] primary, IAllele[] secondary) {
        IAllele[] fallback = getDefaultTemplate();
        IChromosome[] out = new IChromosome[EnumBeeChromosome.VALUES.length];
        for (int i = 0; i < out.length; i++) {
            IAllele a = primary != null && i < primary.length && primary[i] != null ? primary[i] : fallback[i];
            IAllele b = secondary != null && i < secondary.length && secondary[i] != null ? secondary[i] : a;
            if (a != null) out[i] = new Genome.Chromosome(a, b);
        }
        return out;
    }

    @Override public IBeeGenome templateAsGenome(IAllele[] template) { return new Genome(templateAsChromosomes(template)); }
    @Override public IBeeGenome templateAsGenome(IAllele[] a, IAllele[] b) { return new Genome(templateAsChromosomes(a, b)); }
    @Override public IBee templateAsIndividual(IAllele[] template) { return new Bee((Genome) templateAsGenome(template)); }
    @Override public IBee templateAsIndividual(IAllele[] a, IAllele[] b) { return new Bee((Genome) templateAsGenome(a, b)); }

    // ---- mutations ----

    @Override
    public void registerMutation(IMutation mutation) {
        if (mutation == null || mutations.contains(mutation)) return;
        AlleleRegistry reg = LegacyAlleles.registry();
        IAllele[] t = mutation.getTemplate();
        if (t != null && t.length > 0 && t[0] != null && reg.isBlacklisted(t[0].getUID())) return;
        if (mutation.getAllele0() != null && reg.isBlacklisted(mutation.getAllele0().getUID())) return;
        if (mutation.getAllele1() != null && reg.isBlacklisted(mutation.getAllele1().getUID())) return;
        mutations.add(mutation);
    }

    /** Every mutation a legacy mod registered, in registration order. */
    public List<IMutation> mutations() {
        return mutations;
    }

    @Override
    public Collection getMutations(boolean shuffle) {
        List<IMutation> out = new ArrayList<>(mutations);
        if (shuffle) Collections.shuffle(out);
        return out;
    }

    @Override
    public Collection getCombinations(IAllele other) {
        List<IMutation> out = new ArrayList<>();
        for (IMutation m : mutations) if (m.isPartner(other)) out.add(m);
        return out;
    }

    @Override
    public List getCombinations(IAlleleSpecies a, IAlleleSpecies b, boolean shuffle) {
        List<IMutation> out = new ArrayList<>();
        for (IMutation m : mutations) if (m.isPartner(a) && b.equals(m.getPartner(a))) out.add(m);
        if (shuffle) Collections.shuffle(out);
        return out;
    }

    @Override
    public Collection getPaths(IAllele result, IChromosomeType type) {
        List<IMutation> out = new ArrayList<>();
        for (IMutation m : mutations) {
            IAllele[] t = m.getTemplate();
            if (t != null && type.ordinal() < t.length && t[type.ordinal()] == result) out.add(m);
        }
        return out;
    }

    // ---- research ----

    @Override public Map getResearchCatalysts() { return Collections.unmodifiableMap(catalysts); }
    @Override public void setResearchSuitability(ItemStack stack, float f) { if (stack != null) catalysts.put(stack, f); }

    // ---- breeding trackers ----

    /** What the bees of modern Forestry's housings find is an event for legacy mods as well. */
    public static void listen() {
        ModernTracker.listen();
    }

    @Override
    public IApiaristTracker getBreedingTracker(World world, GameProfile player) {
        return trackers.of(player);
    }

    @Override public void syncBreedingTrackerToPlayer(EntityPlayer player) { }

    // ---- beekeeping modes ----

    /** The next world is asked for its own. */
    @Override public void resetBeekeepingMode() { mode = null; }
    @Override public ArrayList getBeekeepingModes() { return new ArrayList(modes); }

    /** The one saved with the world; Forestry's default for a world without one. */
    @Override
    public IBeekeepingMode getBeekeepingMode(World world) {
        IBeekeepingMode known = mode;
        if (known != null) return known;
        String name = getBreedingTracker(world, null).getModeName();
        return changeMode(world, name == null || name.isEmpty() ? "NORMAL" : name);
    }

    @Override
    public IBeekeepingMode getBeekeepingMode(String name) {
        for (IBeekeepingMode m : modes) if (m.getName().equalsIgnoreCase(name)) return m;
        return modes.isEmpty() ? null : modes.get(0);
    }

    @Override public void registerBeekeepingMode(IBeekeepingMode m) { if (m != null) modes.add(m); }

    @Override
    public void setBeekeepingMode(World world, String name) {
        changeMode(world, name);
    }

    /** The mode itself: another thread may leave the world, which forgets it, at any moment. */
    private IBeekeepingMode changeMode(World world, String name) {
        IBeekeepingMode chosen = getBeekeepingMode(name);
        mode = chosen;
        getBreedingTracker(world, null).setModeName(name);
        return chosen;
    }

    // ---- housing logic: modern Forestry's ----

    @Override
    public IBeekeepingLogic createBeekeepingLogic(IBeeHousing housing) {
        return new Housings.LegacyLogic(IForestryApi.INSTANCE.getHiveManager().createBeekeepingLogic(Housings.modern(housing)));
    }

    @Override
    public IBeeModifier createBeeHousingModifier(IBeeHousing housing) {
        return Housings.legacyModifier(IForestryApi.INSTANCE.getHiveManager().createBeeHousingModifier(Housings.modern(housing)));
    }

    @Override
    public IBeeListener createBeeHousingListener(IBeeHousing housing) {
        return Housings.legacyListener(IForestryApi.INSTANCE.getHiveManager().createBeeHousingListener(Housings.modern(housing)));
    }

    /** Species alleles a legacy mod defined (not aliases of modern species). */
    public static List<IAlleleBeeSpecies> legacySpecies() {
        List<IAlleleBeeSpecies> out = new ArrayList<>();
        for (IAllele a : (Collection<IAllele>) LegacyAlleles.registry().getRegisteredAlleles(EnumBeeChromosome.SPECIES)) {
            if (a instanceof IAlleleBeeSpecies s && !(a instanceof BeeSpecies b && b.isAlias())) out.add(s);
        }
        return out;
    }
}
