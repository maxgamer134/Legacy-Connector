package org.kylebeep.legacyconnector.compat.forestry.genetics;

import forestry.arboriculture.leaves.LeavesBlockEntity;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITree;
import legacyconnector.v1_7_10.forestry.api.genetics.IFruitBearer;
import legacyconnector.v1_7_10.forestry.api.genetics.IFruitFamily;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.forestry.api.genetics.IPollinatable;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The leaves of Forestry CE's trees as the old tile entity: in Forestry 4 it was what bees pollinate and harvesters pick fruit from. */
@SuppressWarnings("rawtypes")
public final class LeavesTile extends TileEntity implements IPollinatable, IFruitBearer {
    private LeavesBlockEntity leaves;

    private LeavesTile(LeavesBlockEntity be) {
        mcc$host = be;
        leaves = be;
    }

    /** The tile of Forestry CE's leaves; null for any other block entity. */
    public static TileEntity of(BlockEntity be) {
        return be instanceof LeavesBlockEntity leaves ? new LeavesTile(leaves) : null;
    }

    @Override
    public void mcc$show(BlockEntity be) {
        super.mcc$show(be);
        if (be instanceof LeavesBlockEntity modern) leaves = modern;
    }

    private ITree tree() {
        return leaves.getTree() == null ? null : ModernTrees.toLegacy(leaves.getTree());
    }

    // ---- IPollinatable ----

    @Override
    public EnumSet getPlantType() {
        ITree tree = tree();
        return tree == null ? EnumSet.noneOf(EnumPlantType.class) : tree.getPlantTypes();
    }

    @Override public IIndividual getPollen() { return tree(); }
    @Override public boolean isPollinated() { return leaves.isPollinated(); }

    @Override
    public boolean canMateWith(IIndividual individual) {
        ITree tree = tree();
        return tree != null && tree.getMate() == null && individual instanceof ITree && !tree.isGeneticEqual(individual);
    }

    @Override public void mateWith(IIndividual individual) { if (leaves.getTree() != null && individual instanceof ITree tree) leaves.setMate(ModernTrees.toModern(tree)); }

    // ---- IFruitBearer ----

    @Override public boolean hasFruit() { return leaves.hasFruit(); }
    @Override public float getRipeness() { return leaves.getRipeness(); }
    @Override public void addRipeness(float more) { leaves.addRipeness(more); }

    @Override
    public IFruitFamily getFruitFamily() {
        ITree tree = tree();
        return tree == null || tree.getGenome().getFruitProvider() == null ? null : tree.getGenome().getFruitProvider().getFamily();
    }

    @Override
    public Collection pickFruit(ItemStack tool) {
        List<ItemStack> out = new ArrayList<>();
        if (!hasFruit()) return out;
        for (var s : leaves.pickFruit(tool == null ? net.minecraft.world.item.ItemStack.EMPTY : ItemStack.mcc$toModern(tool))) {
            ItemStack w = s.isEmpty() ? null : ItemStack.mcc$wrap(s);
            if (w != null) out.add(w);
        }
        return out;
    }
}
