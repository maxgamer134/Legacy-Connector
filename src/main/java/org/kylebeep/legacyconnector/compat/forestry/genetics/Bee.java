package org.kylebeep.legacyconnector.compat.forestry.genetics;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.forestry.api.apiculture.EnumBeeChromosome;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeEffect;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeSpecies;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBee;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeGenome;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeHousing;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosome;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;
import legacyconnector.v1_7_10.forestry.api.genetics.IEffectData;
import legacyconnector.v1_7_10.forestry.api.genetics.IGenome;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.compat.forestry.base.IBeeBase;
import org.kylebeep.legacyconnector.compat.forestry.housing.Housings;

/**
 * A bee of the legacy API (Forestry 4.x's Bee). Its state lives here, saved in Forestry 4.x's NBT layout; whatever a living bee does in a hive
 * (products, offspring, flowers, ability to work) runs on modern Forestry's own logic through a modern copy of it ({@link ModernGenomes#toModern}).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class Bee extends IBeeBase {
    Genome genome;
    Genome mate;
    int health, maxHealth, generation;
    boolean natural = true, analyzed;
    /** Mated a bee of the other origin (natural with bred): Forestry's API of 1.4.7 to 1.6.4 asked for it, saved as "IM" there and here. */
    private boolean irregularMating;

    public Bee(Genome genome) {
        this(genome, null);
    }

    public Bee(Genome genome, Genome mate) {
        this.genome = genome;
        this.mate = mate;
        this.maxHealth = genome.getLifespan();
        this.health = maxHealth;
    }

    public Bee(NBTTagCompound nbt) {
        readFromNBT(nbt);
    }

    // ---- NBT (Forestry 4.x Bee/IndividualLiving/Individual) ----

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        if (nbt == null) return;
        genome = nbt.hasKey("Genome") ? Genome.read(nbt.getCompoundTag("Genome")) : Genome.read(new NBTTagCompound());
        mate = nbt.hasKey("Mate") ? Genome.read(nbt.getCompoundTag("Mate")) : null;
        analyzed = nbt.getBoolean("IsAnalyzed");
        health = nbt.getInteger("Health");
        maxHealth = nbt.getInteger("MaxH");
        if (maxHealth <= 0) maxHealth = genome.getLifespan();
        // Forestry 4's keys, and the ones this layer wrote before it used them
        natural = nbt.hasKey("NA") ? nbt.getBoolean("NA") : !nbt.hasKey("IsNatural") || nbt.getBoolean("IsNatural");
        generation = nbt.getInteger(nbt.hasKey("GEN") ? "GEN" : "Generation");
        irregularMating = nbt.getBoolean("IM");
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        NBTTagCompound g = new NBTTagCompound();
        genome.writeToNBT(g);
        nbt.setTag("Genome", g);
        if (mate != null) {
            NBTTagCompound m = new NBTTagCompound();
            mate.writeToNBT(m);
            nbt.setTag("Mate", m);
        }
        nbt.setBoolean("IsAnalyzed", analyzed);
        nbt.setInteger("Health", health);
        nbt.setInteger("MaxH", maxHealth);
        if (!natural) nbt.setBoolean("NA", false);
        if (generation > 0) nbt.setInteger("GEN", generation);
        if (irregularMating) nbt.setBoolean("IM", true);
    }

    // ---- IIndividual ----

    @Override public String getIdent() { return genome.getPrimary() == null ? "" : genome.getPrimary().getUID(); }
    @Override public String getDisplayName() { return genome.getPrimary() == null ? "???" : genome.getPrimary().getName(); }
    @Override public boolean isAnalyzed() { return analyzed; }

    @Override
    public boolean analyze() {
        if (analyzed) return false;
        analyzed = true;
        return true;
    }

    @Override public boolean hasEffect() { return genome.getPrimary() != null && genome.getPrimary().hasEffect(); }
    @Override public boolean isSecret() { return genome.getPrimary() != null && genome.getPrimary().isSecret(); }
    @Override public IBeeGenome getGenome() { return genome; }
    @Override public IBeeGenome getMate() { return mate; }

    @Override
    public boolean isGeneticEqual(IIndividual other) {
        return other != null && genome.isGeneticEqual(other.getGenome());
    }

    @Override
    public IIndividual copy() {
        Bee b = new Bee(genome.copy(), mate == null ? null : mate.copy());
        b.health = health;
        b.maxHealth = maxHealth;
        b.generation = generation;
        b.natural = natural;
        b.irregularMating = irregularMating;
        b.analyzed = analyzed;
        return b;
    }

    @Override
    public boolean isPureBred(IChromosomeType type) {
        IChromosome c = genome.getChromosomes()[type.ordinal()];
        return c != null && c.getPrimaryAllele() != null && c.getSecondaryAllele() != null
                && c.getPrimaryAllele().getUID().equals(c.getSecondaryAllele().getUID());
    }

    @Override
    public void addTooltip(List list) {
        IAlleleBeeSpecies primary = genome.getPrimary(), secondary = genome.getSecondary();
        if (!analyzed) {
            list.add("<unknown genome>");
            return;
        }
        if (primary != null && secondary != null && primary != secondary) list.add(primary.getName() + "-" + secondary.getName() + " Hybrid");
        list.add(health + " / " + maxHealth);
        if (mate != null && mate.getPrimary() != null) list.add("Mate: " + mate.getPrimary().getName());
    }

    // ---- IIndividualLiving ----

    @Override public int getHealth() { return health; }
    @Override public int getMaxHealth() { return maxHealth; }
    @Override public boolean isAlive() { return health > 0; }

    @Override
    public void age(World world, float lifespanModifier) {
        // Forestry 4.x IndividualLiving.age: one point, plus a fraction rolled against the modifier
        if (lifespanModifier < 0.001f) {
            health = 0;
            return;
        }
        float ageModifier = 1.0f / lifespanModifier;
        while (ageModifier > 1.0f) {
            decreaseHealth();
            ageModifier--;
        }
        if (world == null || world.rand.nextFloat() < ageModifier) decreaseHealth();
    }

    private void decreaseHealth() {
        if (health > 0) health--;
    }

    @Override
    public void mate(IIndividual drone) {
        if (drone != null && drone.getGenome() instanceof Genome g) mate = g.copy();
        else if (drone != null && drone.getGenome() != null) mate = new Genome(drone.getGenome().getChromosomes());
        if (drone instanceof IBee bee) irregularMating = bee.isNatural() != natural;
    }

    // ---- IBee ----

    /** Not in the 1.7.10 API: read by the 1.4.7 to 1.6.4 view of a bee (facade {@code IBee}). */
    public boolean isIrregularMating() { return irregularMating; }

    @Override public boolean isNatural() { return natural; }
    @Override public void setIsNatural(boolean n) { natural = n; }
    @Override public int getGeneration() { return generation; }
    @Override public boolean canSpawn() { return mate != null; }

    @Override
    public IEffectData[] doEffect(IEffectData[] storage, IBeeHousing housing) {
        return effects(storage, housing, false);
    }

    @Override
    public IEffectData[] doFX(IEffectData[] storage, IBeeHousing housing) {
        return effects(storage, housing, true);
    }

    /** Forestry 4.x Bee.doEffect: the active effect, plus the inactive one when both are combinable. */
    private IEffectData[] effects(IEffectData[] storage, IBeeHousing housing, boolean fx) {
        IAllele active = genome.getActiveAllele(EnumBeeChromosome.EFFECT), inactive = genome.getInactiveAllele(EnumBeeChromosome.EFFECT);
        if (storage == null || storage.length < 2) storage = new IEffectData[2];
        storage[0] = run(active, storage[0], housing, fx);
        if (active instanceof IAlleleBeeEffect a && inactive instanceof IAlleleBeeEffect b && a.isCombinable() && b.isCombinable()
                && !a.getUID().equals(b.getUID())) {
            storage[1] = run(inactive, storage[1], housing, fx);
        }
        return storage;
    }

    private IEffectData run(IAllele allele, IEffectData data, IBeeHousing housing, boolean fx) {
        if (!(allele instanceof IAlleleBeeEffect effect)) return data;
        data = effect.validateStorage(data);
        return fx ? effect.doFX(genome, data, housing) : effect.doEffect(genome, data, housing);
    }

    @Override
    public Set getCanWork(IBeeHousing housing) {
        Set out = new HashSet<>();
        for (Object e : ModernGenomes.toModern(this).getCanWork(Housings.modern(housing))) out.add(org.kylebeep.legacyconnector.compat.forestry.housing.Errors.legacy((forestry.api.core.IError) e));
        return out;
    }

    @Override
    public List getSuitableBiomes() {
        return ModernGenomes.suitableBiomes(this);
    }

    @Override
    public ItemStack[] getProduceList() {
        return genome.getPrimary() == null ? new ItemStack[0] : keys(genome.getPrimary().getProductChances());
    }

    @Override
    public ItemStack[] getSpecialtyList() {
        return genome.getPrimary() == null ? new ItemStack[0] : keys(genome.getPrimary().getSpecialtyChances());
    }

    private static ItemStack[] keys(Map m) {
        return m == null ? new ItemStack[0] : (ItemStack[]) m.keySet().toArray(new ItemStack[0]);
    }

    @Override
    public ItemStack[] produceStacks(IBeeHousing housing) {
        List<ItemStack> out = new ArrayList<>();
        for (net.minecraft.world.item.ItemStack s : ModernGenomes.toModern(this).produceStacks(Housings.modern(housing))) {
            ItemStack w = ItemStack.mcc$wrap(s);
            if (w != null) out.add(w);
        }
        return out.toArray(new ItemStack[0]);
    }

    @Override
    public IBee spawnPrincess(IBeeHousing housing) {
        forestry.api.apiculture.genetics.IBee p = ModernGenomes.toModern(this).spawnPrincess(Housings.modern(housing));
        return p == null ? null : ModernGenomes.toLegacy(p);
    }

    @Override
    public IBee[] spawnDrones(IBeeHousing housing) {
        List<forestry.api.apiculture.genetics.IBee> drones = ModernGenomes.toModern(this).spawnDrones(Housings.modern(housing));
        IBee[] out = new IBee[drones.size()];
        for (int i = 0; i < out.length; i++) out[i] = ModernGenomes.toLegacy(drones.get(i));
        return out;
    }

    @Override
    public void plantFlowerRandom(IBeeHousing housing) {
        ModernGenomes.toModern(this).plantFlowerRandom(Housings.modern(housing), List.of());
    }

    /** A legacy mod's plant's; the pollen of modern Forestry's trees has no legacy form. */
    @Override
    public IIndividual retrievePollen(IBeeHousing housing) {
        return ModernGenomes.toModern(this).retrievePollen(Housings.modern(housing)) instanceof OwnPollen own ? own.individual() : null;
    }

    @Override
    public boolean pollinateRandom(IBeeHousing housing, IIndividual pollen) {
        return pollen != null && ModernGenomes.toModern(this).pollinateRandom(Housings.modern(housing), new OwnPollen(pollen));
    }

    public IGenome legacyGenome() {
        return genome;
    }

    @Override
    public String toString() {
        return "Bee[" + getIdent() + "]";
    }
}
