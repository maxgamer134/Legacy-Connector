package org.kylebeep.legacyconnector.compat.forestry.machines;

import java.util.function.Predicate;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidTank;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidTankInfo;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidHandler;

/** A machine with one tank, open to pipes on every side. */
public abstract class TankTile extends MachineTile implements IFluidHandler {
    /** Takes only some fluids, whoever fills it. */
    static final class OneTank extends FluidTank {
        private final Predicate<Fluid> takes;

        OneTank(int capacity, Predicate<Fluid> takes) {
            super(capacity);
            this.takes = takes;
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return resource == null || resource.getFluid() == null || !takes.test(resource.getFluid()) ? 0 : super.fill(resource, doFill);
        }
    }

    final OneTank tank;
    private int look = -1;

    TankTile(String itemsName, int size, int capacity, Predicate<Fluid> takes) {
        super(itemsName, size);
        tank = new OneTank(capacity, takes);
    }

    /** Forestry 4's steps of a tank's picture: 0 empty, 1 low (from 5 %), 2 medium (30), 3 high (60), 4 full (90). */
    static int level(int amount, int capacity) {
        int percent = amount * 100 / capacity;
        return percent < 5 ? 0 : percent < 30 ? 1 : percent < 60 ? 2 : percent < 90 ? 3 : 4;
    }

    final int level() {
        return level(tank.getFluidAmount(), tank.getCapacity());
    }

    /** Tells the players when the tank would look different. */
    final void watchTank() {
        FluidStack there = tank.getFluid();
        int now = there == null ? 0 : level() * 31 + there.getFluid().getName().hashCode() * 8;
        if (now != look) tell();
        look = now;
    }

    /** A bucket or another container in the hand. */
    final boolean click(EntityPlayer player) {
        boolean done = Containers.click(tank, player, false);
        if (done) markDirty();
        return done;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        Parts.readTank(tag, tank);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        Parts.writeTank(tag, tank);
    }

    @Override
    void writeLook(NBTTagCompound tag) {
        super.writeLook(tag);
        Parts.writeTank(tag, tank);
    }

    @Override
    void readLook(NBTTagCompound tag) {
        super.readLook(tag);
        Parts.readTank(tag, tank);
    }

    /** The tank as two numbers for the window: amount, and the fluid's number or -1. */
    final int amount() {
        return tank.getFluidAmount();
    }

    final int fluid() {
        return tank.getFluid() == null ? -1 : FluidRegistry.getFluidID(tank.getFluid().getFluid());
    }

    final void showTank(int fluid, int amount) {
        Fluid known = fluid < 0 ? null : FluidRegistry.getFluid(fluid);
        tank.setFluid(known == null || amount <= 0 ? null : new FluidStack(known, amount));
    }

    @Override
    public final int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
        int filled = tank.fill(resource, doFill);
        if (doFill && filled > 0) markDirty();
        return filled;
    }

    @Override
    public final FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
        return resource == null || !resource.isFluidEqual(tank.getFluid()) ? null : drain(from, resource.amount, doDrain);
    }

    @Override
    public final FluidStack drain(ForgeDirection from, int most, boolean doDrain) {
        FluidStack out = tank.drain(most, doDrain);
        if (doDrain && out != null) markDirty();
        return out;
    }

    @Override
    public final boolean canFill(ForgeDirection from, Fluid fluid) {
        return true;
    }

    @Override
    public final boolean canDrain(ForgeDirection from, Fluid fluid) {
        return true;
    }

    @Override
    public final FluidTankInfo[] getTankInfo(ForgeDirection from) {
        return new FluidTankInfo[] {tank.getInfo()};
    }
}
