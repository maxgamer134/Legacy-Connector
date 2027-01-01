package org.kylebeep.legacyconnector.compat.forestry.genetics;

import forestry.api.apiculture.genetics.IBee;
import forestry.api.core.genetics.pollen.IPollen;
import forestry.api.core.genetics.pollen.IPollenType;
import java.util.EnumSet;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumGermlingType;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeRoot;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerProvider;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.forestry.api.genetics.IPollinatable;
import legacyconnector.v1_7_10.forestry.api.genetics.ISpeciesRoot;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/**
 * The pollen of legacy mods' own plants: a tile entity that is {@code IPollinatable} gives its individual to a bee and is mated with one, when the bee's
 * flower provider accepts it (Forestry 4's Bee.retrievePollen and pollinateRandom). Modern Forestry keeps trees' pollen for trees, so this is a type beside it.
 */
public record OwnPollen(IIndividual individual) implements IPollen<IIndividual> {
    public static final Type TYPE = new Type();

    public static final class Type implements IPollenType<IIndividual> {
        private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("legacyconnector", "own_pollen");

        @Override public ResourceLocation id() { return ID; }

        @Override
        public boolean canPollinate(LevelAccessor level, BlockPos pos, Object by) {
            return plant(level, pos, by) != null;
        }

        @Override
        public IPollen<IIndividual> tryCollectPollen(LevelAccessor level, BlockPos pos, Object by) {
            IPollinatable plant = plant(level, pos, by);
            if (plant instanceof LeavesTile) return null; // Forestry CE collects it itself
            IIndividual pollen = plant == null ? null : plant.getPollen();
            return pollen == null ? null : new OwnPollen(pollen);
        }

        @Override
        public boolean tryPollinate(LevelAccessor level, BlockPos pos, IIndividual pollen, Object by) {
            return mate(plant(level, pos, by), pollen);
        }

        @Override
        public IPollen<IIndividual> readNbt(Tag tag) {
            return tag instanceof CompoundTag saved ? read(saved) : null;
        }
    }

    /** The individual in any pollen that legacy code knows: a mod's own, or a tree's of Forestry CE's. */
    public static IIndividual legacy(IPollen<?> pollen) {
        if (pollen instanceof OwnPollen own) return own.individual();
        return pollen != null && pollen.getPollen() instanceof forestry.api.arboriculture.genetics.ITree tree ? ModernTrees.toLegacy(tree) : null;
    }

    static boolean mate(IPollinatable plant, IIndividual pollen) {
        if (plant == null || !plant.canMateWith(pollen)) return false;
        plant.mateWith(pollen);
        return true;
    }

    private static IPollinatable plant(LevelAccessor level, BlockPos pos, Object by) {
        if (!(level instanceof Level l) || l.getBlockEntity(pos) == null) return null;
        World world = World.mcc$wrap(l);
        if (world == null || !(world.getTileEntity(pos.getX(), pos.getY(), pos.getZ()) instanceof IPollinatable plant)) return null;
        return accepted(world, plant, by instanceof IBee bee ? ModernGenomes.toLegacyGenome(bee.getGenome()).getFlowerProvider() : null) ? plant : null;
    }

    /** Without a bee (nothing in Forestry CE asks that way) any plant will do. */
    static boolean accepted(World world, IPollinatable plant, IFlowerProvider flowers) {
        EnumSet<?> kind = plant.getPlantType();
        return flowers == null ? kind != null && !kind.isEmpty() : flowers.isAcceptedPollinatable(world, plant);
    }

    // ---- kept and carried ----

    private ISpeciesRoot root() {
        var species = individual.getGenome() == null ? null : individual.getGenome().getPrimary();
        return species == null ? null : species.getRoot();
    }

    static IPollen<IIndividual> read(CompoundTag saved) {
        ISpeciesRoot root = LegacyAlleles.registry().getSpeciesRoot(saved.getString("root"));
        IIndividual pollen = root == null ? null : root.getMember(new NBTTagCompound(saved.getCompound("individual")));
        return pollen == null ? null : new OwnPollen(pollen);
    }

    @Override public IPollenType<IIndividual> getType() { return TYPE; }
    @Override public IIndividual getPollen() { return individual; }

    @Override
    public Tag writeNbt() {
        CompoundTag out = new CompoundTag();
        ISpeciesRoot root = root();
        if (root != null) out.putString("root", root.getUID());
        NBTTagCompound tag = new NBTTagCompound();
        individual.writeToNBT(tag);
        out.put("individual", tag.mcc$modern());
        return out;
    }

    /** Only trees' pollen is an item (Forestry 4's sieve takes nothing else). */
    @Override
    public ItemStack createStack() {
        if (!(root() instanceof ITreeRoot trees)) return ItemStack.EMPTY;
        var stack = trees.getMemberStack(individual, EnumGermlingType.POLLEN.ordinal());
        return stack == null ? ItemStack.EMPTY : stack.mcc$modern();
    }
}
