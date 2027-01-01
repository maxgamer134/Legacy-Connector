package org.kylebeep.legacyconnector.compat.forestry.genetics;

import java.util.EnumSet;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleFruit;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleGrowth;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleLeafEffect;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpecies;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IFruitProvider;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IGrowthProvider;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeGenome;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleBoolean;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleFloat;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleInteger;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllelePlantType;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosome;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;
import legacyconnector.v1_7_10.forestry.api.genetics.IGenome;
import legacyconnector.v1_7_10.forestry.api.genetics.ISpeciesRoot;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.compat.forestry.base.ITreeGenomeBase;

/** A tree genome of the legacy API: one chromosome per {@link EnumTreeChromosome}, saved like Forestry 4's TreeGenome. */
public final class TreeGenome extends ITreeGenomeBase {
    static final EnumTreeChromosome[] TYPES = EnumTreeChromosome.values();

    final IChromosome[] chromosomes = new IChromosome[TYPES.length];

    public TreeGenome(IChromosome[] chromosomes) {
        System.arraycopy(chromosomes, 0, this.chromosomes, 0, Math.min(chromosomes.length, TYPES.length));
    }

    static TreeGenome of(ITreeGenome genome) {
        return genome instanceof TreeGenome g ? g : genome == null ? null : new TreeGenome(genome.getChromosomes());
    }

    /**
     * Reads a genome saved by Forestry 4 or by {@link #writeToNBT}. What it leaves out is filled with the allele its species has; a species nobody here has is
     * Forestry 4's default, the oak ({@link OldTrees} asks for the species before it reads an original world's).
     */
    public static TreeGenome read(NBTTagCompound nbt) {
        IChromosome[] out = new IChromosome[TYPES.length];
        NBTTagList list = nbt.getTagList("Chromosomes", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound c = list.getCompoundTagAt(i);
            int slot = c.getByte("Slot");
            if (slot < 0 || slot >= out.length) continue;
            Genome.Chromosome ch = new Genome.Chromosome(null, null);
            ch.readFromNBT(c);
            if (ch.getPrimaryAllele() != null && fits(TYPES[slot], ch.getPrimaryAllele()) && fits(TYPES[slot], ch.getSecondaryAllele())) out[slot] = ch;
        }
        IAllele species = out[0] == null ? null : out[0].getPrimaryAllele();
        IAllele[] fallback = TreeRoot.template(species);
        for (int i = 0; i < out.length; i++) if (out[i] == null && fallback[i] != null) out[i] = new Genome.Chromosome(fallback[i], fallback[i]);
        return new TreeGenome(out);
    }

    static boolean fits(EnumTreeChromosome c, IAllele a) {
        return a == null || c.getAlleleClass() == null || c.getAlleleClass().isInstance(a);
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < chromosomes.length; i++) {
            if (chromosomes[i] == null) continue;
            NBTTagCompound c = new NBTTagCompound();
            c.setByte("Slot", (byte) i);
            chromosomes[i].writeToNBT(c);
            list.appendTag(c);
        }
        nbt.setTag("Chromosomes", list);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        System.arraycopy(read(nbt).chromosomes, 0, chromosomes, 0, chromosomes.length);
    }

    private IAllele active(EnumTreeChromosome c) {
        IChromosome ch = chromosomes[c.ordinal()];
        return ch == null ? null : ch.getActiveAllele();
    }

    @Override public IChromosome[] getChromosomes() { return chromosomes.clone(); }

    @Override
    public IAllele getActiveAllele(IChromosomeType type) {
        IChromosome ch = type == null || type.ordinal() >= chromosomes.length ? null : chromosomes[type.ordinal()];
        return ch == null ? null : ch.getActiveAllele();
    }

    @Override
    public IAllele getInactiveAllele(IChromosomeType type) {
        IChromosome ch = type == null || type.ordinal() >= chromosomes.length ? null : chromosomes[type.ordinal()];
        return ch == null ? null : ch.getInactiveAllele();
    }

    @Override public IAlleleTreeSpecies getPrimary() { return (IAlleleTreeSpecies) active(EnumTreeChromosome.SPECIES); }

    @Override
    public IAlleleTreeSpecies getSecondary() {
        return (IAlleleTreeSpecies) getInactiveAllele(EnumTreeChromosome.SPECIES);
    }

    private float number(EnumTreeChromosome c) {
        IAllele a = active(c);
        if (a == null) a = LegacyAlleles.registry().getAllele(TreeTable.DEFAULTS.get(c));
        return a instanceof IAlleleFloat f ? f.getValue() : a instanceof IAlleleInteger i ? i.getValue() : 0;
    }

    @Override public float getHeight() { return number(EnumTreeChromosome.HEIGHT); }
    @Override public float getFertility() { return number(EnumTreeChromosome.FERTILITY); }
    @Override public float getYield() { return number(EnumTreeChromosome.YIELD); }
    @Override public float getSappiness() { return number(EnumTreeChromosome.SAPPINESS); }
    @Override public int getMaturationTime() { return (int) number(EnumTreeChromosome.MATURATION); }
    @Override public int getGirth() { return (int) number(EnumTreeChromosome.GIRTH); }
    @Override public IFruitProvider getFruitProvider() { return active(EnumTreeChromosome.FRUITS) instanceof IAlleleFruit f ? f.getProvider() : null; }
    @Override public IGrowthProvider getGrowthProvider() { return active(EnumTreeChromosome.GROWTH) instanceof IAlleleGrowth g ? g.getProvider() : null; }
    @Override public IAlleleLeafEffect getEffect() { return active(EnumTreeChromosome.EFFECT) instanceof IAlleleLeafEffect e ? e : null; }

    @Override
    @SuppressWarnings("rawtypes")
    public EnumSet getPlantTypes() {
        return active(EnumTreeChromosome.PLANT) instanceof IAllelePlantType p ? p.getPlantTypes()
                : EnumSet.noneOf(legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType.class);
    }

    /** Forestry 4's own: nothing of its API tells it, and its leaves ask for it when they are set on fire. */
    public boolean fireproof() {
        return active(EnumTreeChromosome.FIREPROOF) instanceof IAlleleBoolean b && b.getValue();
    }

    @Override
    public boolean isGeneticEqual(IGenome other) {
        if (other == null) return false;
        IChromosome[] o = other.getChromosomes();
        if (o.length != chromosomes.length) return false;
        for (int i = 0; i < o.length; i++) {
            IChromosome a = chromosomes[i], b = o[i];
            if (a == null || b == null) {
                if (a != b) return false;
                continue;
            }
            if (!same(a.getPrimaryAllele(), b.getPrimaryAllele()) || !same(a.getSecondaryAllele(), b.getSecondaryAllele())) return false;
        }
        return true;
    }

    private static boolean same(IAllele a, IAllele b) {
        return a == null ? b == null : b != null && a.getUID().equals(b.getUID());
    }

    /** Forestry CE's id of the active species. */
    ResourceLocation modernSpecies() {
        return getPrimary() == null ? null : ModernTrees.speciesId(getPrimary());
    }

    @Override public ISpeciesRoot getSpeciesRoot() { return TreeRoot.INSTANCE; }

    public TreeGenome copy() {
        IChromosome[] c = new IChromosome[chromosomes.length];
        for (int i = 0; i < c.length; i++) {
            if (chromosomes[i] != null) c[i] = new Genome.Chromosome(chromosomes[i].getPrimaryAllele(), chromosomes[i].getSecondaryAllele());
        }
        return new TreeGenome(c);
    }
}
