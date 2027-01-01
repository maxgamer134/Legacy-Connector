package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;

/** Forestry 4's rain tank ({@code TileRaintank}). */
public final class RainTankTile extends TankTile {
    static final String TITLE = "tile.legacyconnector.forestry_raintank.name";

    private final RainCore core = new RainCore();
    private Boolean rainBiome;
    private int shownFluid = -1;

    public RainTankTile() {
        super("Items", 3, RainCore.TANK, fluid -> fluid == FluidRegistry.WATER);
    }

    @Override
    String title() {
        return TITLE;
    }

    @Override
    boolean accepts(int slot, ItemStack stack) {
        return slot == RainCore.IN && Containers.filled(new FluidStack(FluidRegistry.WATER, 1000), stack) != null;
    }

    @Override
    boolean gives(int slot) {
        return slot == RainCore.OUT;
    }

    @Override
    void serverTick() {
        if (!every(RainCore.EVERY)) return;
        if (rainBiome == null) {
            var biome = worldObj.getBiomeGenForCoords(xCoord, zCoord);
            rainBiome = biome.getEnableSnow() || biome.canSpawnLightningBolt();
        }
        boolean sky = worldObj.canBlockSeeTheSky(xCoord, yCoord + 1, zCoord);
        boolean raining = worldObj.isRaining();
        error(!rainBiome, "noRainBiome");
        error(!sky, "noSkyRainTank");
        error(!raining, "notRaining");
        if (core.step(tank, this, rainBiome && sky && raining)) markDirty();
    }

    int progress(int of) {
        return core.filling * of / RainCore.FILLING;
    }

    @Override
    int[] shown() {
        return new int[] {core.filling, fluid(), amount()};
    }

    @Override
    void show(int what, int value) {
        if (what == 0) core.filling = value;
        else if (what == 1) showTank(shownFluid = value, amount());
        else showTank(shownFluid, value);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (rainBiome != null) tag.setBoolean("IsValidBiome", rainBiome);
    }
}
