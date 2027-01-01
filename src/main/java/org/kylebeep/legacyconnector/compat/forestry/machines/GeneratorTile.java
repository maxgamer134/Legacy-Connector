package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.forestry.api.fuels.FuelManager;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;

/** Forestry 4's bio generator ({@code TileGenerator}). */
public final class GeneratorTile extends TankTile {
    static final String TITLE = "block.forestry.engine_generator";

    private final EuStore source = Ic2Energy.source(this, GeneratorCore.EU, 1);
    private final GeneratorCore core = new GeneratorCore();
    private int shownFluid = -1, meter;

    public GeneratorTile() {
        super("Items", 1, GeneratorCore.TANK, FuelManager.generatorFuel::containsKey);
    }

    @Override
    String title() {
        return TITLE;
    }

    @Override
    boolean accepts(int slot, ItemStack stack) {
        var holds = Containers.fluidIn(stack);
        return holds != null && FuelManager.generatorFuel.containsKey(holds.getFluid());
    }

    @Override
    void serverTick() {
        if (every(20)) Containers.drain(tank, this, 0);
        if (!error(source == null, "noEnergyNet")) {
            source.tick();
            error(!core.tick(tank, source), "noFuel");
            markDirty();
        }
        watchTank();
    }

    int charge(int of) {
        return Math.min(of, (int) ((long) meter * of / GeneratorCore.EU));
    }

    @Override
    int[] shown() {
        return new int[] {source == null ? 0 : (int) source.stored(), fluid(), amount()};
    }

    @Override
    void show(int what, int value) {
        if (what == 0) meter = value;
        else if (what == 1) showTank(shownFluid = value, amount());
        else showTank(shownFluid, value);
    }

    @Override
    public void invalidate() {
        if (source != null) source.invalidate();
        super.invalidate();
    }

    @Override
    public void onChunkUnload() {
        if (source != null) source.unload();
        super.onChunkUnload();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (source != null) source.read(tag);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (source != null) source.write(tag);
    }
}
