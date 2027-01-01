package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.cofh.api.energy.IEnergyHandler;
import legacyconnector.v1_7_10.net.minecraft.inventory.ISidedInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidTankInfo;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidHandler;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Legacy view of a modern machine that is a {@link Container} and takes or gives energy or fluid as well. A 1.7.10 machine was all of it at once:
 * {@code IInventory}, {@code IEnergyHandler} and {@code IFluidHandler} of one tile entity. Its slots are the container's, as
 * {@link VanillaInventoryTile} shows them; power and fluid go to the capabilities of the side, as {@link ModernCapabilityTile} passes them on.
 */
public class ModernContainerTile extends VanillaInventoryTile implements IEnergyHandler, IFluidHandler {
    private final ModernCapabilityTile sides;

    public ModernContainerTile(BlockEntity host) {
        super((Container) host);
        sides = new ModernCapabilityTile(host);
    }

    /** The view of a block entity that is a container: with the faces' slots when it has them, with energy and fluid when it {@link ModernCapabilityTile#offersPower offers} them. */
    public static VanillaInventoryTile of(BlockEntity be) {
        if (!ModernCapabilityTile.offersPower(be)) return be instanceof WorldlyContainer c ? new VanillaSidedInventoryTile(c) : new VanillaInventoryTile((Container) be);
        return be instanceof WorldlyContainer ? new Sided(be) : new ModernContainerTile(be);
    }

    /** The same of a container whose slots depend on the face. */
    public static class Sided extends ModernContainerTile implements ISidedInventory {
        private WorldlyContainer faces;

        public Sided(BlockEntity host) {
            super(host);
            faces = (WorldlyContainer) host;
        }

        @Override
        public void mcc$show(BlockEntity be) {
            super.mcc$show(be);
            if (be instanceof WorldlyContainer container) faces = container;
        }

        @Override
        public int[] getAccessibleSlotsFromSide(int side) {
            return VanillaSidedInventoryTile.slots(faces, side);
        }

        @Override
        public boolean canInsertItem(int slot, ItemStack stack, int side) {
            return VanillaSidedInventoryTile.insert(faces, slot, stack, side);
        }

        @Override
        public boolean canExtractItem(int slot, ItemStack stack, int side) {
            return VanillaSidedInventoryTile.extract(faces, slot, stack, side);
        }
    }

    @Override
    public void mcc$show(BlockEntity be) {
        super.mcc$show(be);
        sides.mcc$show(be);
    }

    @Override
    public boolean canConnectEnergy(ForgeDirection from) {
        return sides.canConnectEnergy(from);
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        return sides.receiveEnergy(from, maxReceive, simulate);
    }

    @Override
    public int extractEnergy(ForgeDirection from, int maxExtract, boolean simulate) {
        return sides.extractEnergy(from, maxExtract, simulate);
    }

    @Override
    public int getEnergyStored(ForgeDirection from) {
        return sides.getEnergyStored(from);
    }

    @Override
    public int getMaxEnergyStored(ForgeDirection from) {
        return sides.getMaxEnergyStored(from);
    }

    @Override
    public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
        return sides.fill(from, resource, doFill);
    }

    @Override
    public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
        return sides.drain(from, resource, doDrain);
    }

    @Override
    public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
        return sides.drain(from, maxDrain, doDrain);
    }

    @Override
    public boolean canFill(ForgeDirection from, Fluid fluid) {
        return sides.canFill(from, fluid);
    }

    @Override
    public boolean canDrain(ForgeDirection from, Fluid fluid) {
        return sides.canDrain(from, fluid);
    }

    @Override
    public FluidTankInfo[] getTankInfo(ForgeDirection from) {
        return sides.getTankInfo(from);
    }
}
