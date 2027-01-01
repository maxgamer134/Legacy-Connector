package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.mojang.authlib.GameProfile;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumGrowthConditions;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleLeafEffect;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpecies;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IFruitProvider;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IGrowthProvider;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITree;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeGenome;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosome;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;
import legacyconnector.v1_7_10.forestry.api.genetics.IEffectData;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenerator;
import legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType;
import legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.compat.forestry.base.ITreeBase;

/**
 * A tree of the legacy API (Forestry 4's Tree), saved as Forestry 4 saved one. Where it may stand and grow is answered here, by its own genes; what comes of it
 * (fruit, saplings, leaves) is Forestry CE's, through {@link ModernTrees}.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class TreeIndividual extends ITreeBase {
    TreeGenome genome, mate;
    boolean analyzed;

    public TreeIndividual(TreeGenome genome, TreeGenome mate) {
        this.genome = genome;
        this.mate = mate;
    }

    public TreeIndividual(NBTTagCompound nbt) {
        readFromNBT(nbt);
    }

    static TreeIndividual of(ITree tree) {
        if (tree instanceof TreeIndividual own) return own;
        TreeIndividual out = new TreeIndividual(TreeGenome.of(tree.getGenome()), TreeGenome.of(tree.getMate()));
        out.analyzed = tree.isAnalyzed();
        return out;
    }

    // ---- NBT ----

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        if (nbt == null) nbt = new NBTTagCompound();
        genome = TreeGenome.read(nbt.getCompoundTag("Genome"));
        mate = nbt.hasKey("Mate") ? TreeGenome.read(nbt.getCompoundTag("Mate")) : null;
        analyzed = nbt.getBoolean("IsAnalyzed");
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        nbt.setBoolean("IsAnalyzed", analyzed);
        NBTTagCompound g = new NBTTagCompound();
        genome.writeToNBT(g);
        nbt.setTag("Genome", g);
        if (mate == null) return;
        NBTTagCompound m = new NBTTagCompound();
        mate.writeToNBT(m);
        nbt.setTag("Mate", m);
    }

    // ---- IIndividual ----

    private IAlleleTreeSpecies species() {
        return genome.getPrimary();
    }

    @Override public String getIdent() { return species() == null ? "" : species().getUID(); }
    @Override public String getDisplayName() { return species() == null ? "???" : species().getName(); }
    @Override public boolean isAnalyzed() { return analyzed; }

    @Override
    public boolean analyze() {
        if (analyzed) return false;
        analyzed = true;
        return true;
    }

    @Override public boolean hasEffect() { return species() != null && species().hasEffect(); }
    @Override public boolean isSecret() { return species() != null && species().isSecret(); }
    @Override public ITreeGenome getGenome() { return genome; }
    @Override public ITreeGenome getMate() { return mate; }
    @Override public boolean isGeneticEqual(IIndividual other) { return other != null && genome.isGeneticEqual(other.getGenome()); }
    @Override public void mate(ITree other) { if (other != null) mate = TreeGenome.of(other.getGenome()).copy(); }

    @Override
    public ITree copy() {
        TreeIndividual t = new TreeIndividual(genome.copy(), mate == null ? null : mate.copy());
        t.analyzed = analyzed;
        return t;
    }

    @Override
    public boolean isPureBred(IChromosomeType type) {
        IChromosome c = genome.chromosomes[type.ordinal()];
        return c != null && c.getPrimaryAllele() != null && c.getSecondaryAllele() != null && c.getPrimaryAllele().getUID().equals(c.getSecondaryAllele().getUID());
    }

    @Override public boolean isPureBred(EnumTreeChromosome type) { return isPureBred((IChromosomeType) type); }

    @Override
    public void addTooltip(List list) {
        if (!analyzed) {
            list.add("<" + LegacyAlleles.name("for.gui.unknown", "Unknown") + ">");
            return;
        }
        IAlleleTreeSpecies primary = species(), secondary = genome.getSecondary();
        if (primary != null && secondary != null && !isPureBred(EnumTreeChromosome.SPECIES))
            list.add(LegacyAlleles.name("for.trees.hybrid", "%PRIMARY-%SECONDARY Hybrid").replaceAll("%PRIMARY", java.util.regex.Matcher.quoteReplacement(primary.getName()))
                    .replaceAll("%SECONDARY", java.util.regex.Matcher.quoteReplacement(secondary.getName())));
        for (EnumTreeChromosome c : new EnumTreeChromosome[] {EnumTreeChromosome.FERTILITY, EnumTreeChromosome.MATURATION, EnumTreeChromosome.HEIGHT,
                EnumTreeChromosome.GIRTH, EnumTreeChromosome.YIELD, EnumTreeChromosome.SAPPINESS, EnumTreeChromosome.FRUITS}) {
            var allele = genome.getActiveAllele(c);
            if (allele != null) list.add(LegacyAlleles.capitalize(c.getName()) + ": " + allele.getName());
        }
    }

    // ---- where it stands and grows ----

    /** The soil of its species, and those its genes add. */
    @Override
    public EnumSet getPlantTypes() {
        EnumSet out = EnumSet.noneOf(EnumPlantType.class);
        if (species() != null && species().getPlantType() != null) out.add(species().getPlantType());
        out.addAll(genome.getPlantTypes());
        return out;
    }

    @Override
    public boolean canStay(World world, int x, int y, int z) {
        return stands(world, x, y, z, getPlantTypes());
    }

    static boolean stands(World world, int x, int y, int z, Collection types) {
        Block below = world.getBlock(x, y - 1, z);
        if (below == null) return false;
        for (Object type : types) if (below.canSustainPlant(world, x, y - 1, z, ForgeDirection.UP, new Plant((EnumPlantType) type))) return true;
        return false;
    }

    private record Plant(EnumPlantType type) implements IPlantable {
        @Override public EnumPlantType getPlantType(IBlockAccess world, int x, int y, int z) { return type; }
        @Override public Block getPlant(IBlockAccess world, int x, int y, int z) { return legacyconnector.v1_7_10.net.minecraft.init.Blocks.sapling; }
        @Override public int getPlantMetadata(IBlockAccess world, int x, int y, int z) { return 0; }
    }

    @Override
    public boolean canGrow(World world, int x, int y, int z, int girth, int height) {
        IGrowthProvider growth = genome.getGrowthProvider();
        return growth != null && growth.canGrow(genome, world, x, y, z, girth, height);
    }

    @Override
    public EnumGrowthConditions getGrowthCondition(World world, int x, int y, int z) {
        IGrowthProvider growth = genome.getGrowthProvider();
        return growth == null ? EnumGrowthConditions.HOSTILE : growth.getGrowthConditions(genome, world, x, y, z);
    }

    @Override public int getRequiredMaturity() { return genome.getMaturationTime(); }
    /** How many times its leaves can be damaged. */
    @Override public int getResilience() { return Math.max(1, (int) (genome.getFertility() * genome.getSappiness() * 100)) * 10; }
    @Override public int getGirth(World world, int x, int y, int z) { return genome.getGirth(); }
    @Override public float getHeightModifier() { return genome.getHeight(); }

    @Override
    public WorldGenerator getTreeGenerator(World world, int x, int y, int z, boolean bonemealed) {
        return species().getGenerator().getWorldGenerator(this);
    }

    // ---- its blocks ----

    @Override public void setLeaves(World world, GameProfile owner, int x, int y, int z) { leaves(world, owner, x, y, z, false); }
    @Override public void setLeavesDecorative(World world, GameProfile owner, int x, int y, int z) { leaves(world, owner, x, y, z, true); }

    private void leaves(World world, GameProfile owner, int x, int y, int z, boolean decorative) {
        var generator = species().getGenerator();
        try {
            generator.setLeaves(genome, world, owner, x, y, z, decorative);
        } catch (AbstractMethodError olderApi) {
            generator.setLeaves(world, owner, x, y, z, decorative);
        }
    }

    @Override
    public void setLogBlock(World world, int x, int y, int z, ForgeDirection facing) {
        var generator = species().getGenerator();
        try {
            generator.setLogBlock(genome, world, x, y, z, facing);
        } catch (AbstractMethodError olderApi) {
            generator.setLogBlock(world, x, y, z, facing);
        }
    }

    // ---- fruit ----

    private boolean suits(IFruitProvider fruit) {
        return fruit != null && species().getSuitableFruit().contains(fruit.getFamily());
    }

    @Override public boolean canBearFruit() { return suits(genome.getFruitProvider()); }

    @Override
    public boolean allowsFruitBlocks() {
        IFruitProvider fruit = genome.getFruitProvider();
        return fruit != null && fruit.requiresFruitBlocks() && suits(fruit);
    }

    @Override
    public boolean trySpawnFruitBlock(World world, int x, int y, int z) {
        IFruitProvider fruit = genome.getFruitProvider();
        return suits(fruit) && fruit.trySpawnFruitBlock(genome, world, x, y, z);
    }

    @Override public ItemStack[] getProduceList() { return genome.getFruitProvider() == null ? new ItemStack[0] : genome.getFruitProvider().getProducts(); }
    @Override public ItemStack[] getSpecialtyList() { return genome.getFruitProvider() == null ? new ItemStack[0] : genome.getFruitProvider().getSpecialty(); }

    @Override
    public ItemStack[] produceStacks(World world, int x, int y, int z, int ripening) {
        return genome.getFruitProvider() == null ? new ItemStack[0] : genome.getFruitProvider().getFruits(genome, world, x, y, z, ripening);
    }

    // ---- offspring and effects ----

    @Override
    public ITree[] getSaplings(World world, GameProfile player, int x, int y, int z, float modifier) {
        Level level = world.mcc$levelObject();
        if (level == null) return new ITree[0];
        return ModernTrees.toModern(this).getSaplings(level, new BlockPos(x, y, z), player, modifier).stream().map(ModernTrees::toLegacy).toArray(ITree[]::new);
    }

    /** Forestry 4's Tree.doEffect: the active effect, and the inactive one when both can be combined. */
    @Override
    public IEffectData[] doEffect(IEffectData[] storage, World world, int x, int y, int z) {
        if (!(genome.getActiveAllele(EnumTreeChromosome.EFFECT) instanceof IAlleleLeafEffect active)) return storage;
        if (storage == null || storage.length < 2) storage = new IEffectData[] {storage == null || storage.length == 0 ? null : storage[0], null};
        storage[0] = active.doEffect(genome, active.validateStorage(storage[0]), world, x, y, z);
        if (active.isCombinable() && genome.getInactiveAllele(EnumTreeChromosome.EFFECT) instanceof IAlleleLeafEffect second && second.isCombinable())
            storage[1] = second.doEffect(genome, second.validateStorage(storage[1]), world, x, y, z);
        return storage;
    }

    /** Forestry 4's trees had no such thing either. */
    @Override public IEffectData[] doFX(IEffectData[] storage, World world, int x, int y, int z) { return null; }

    @Override public String toString() { return "Tree[" + getIdent() + "]"; }
}
