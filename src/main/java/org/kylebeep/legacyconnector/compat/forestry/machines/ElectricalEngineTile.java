package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.cofh.api.energy.IEnergyConnection;
import legacyconnector.v1_7_10.cofh.api.energy.IEnergyReceiver;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;

/** Forestry 4's electrical engine ({@code TileEngineElectric}). */
public final class ElectricalEngineTile extends MachineTile implements IEnergyConnection {
    static final String TITLE = "block.forestry.engine_electrical";

    private final EuStore sink = Ic2Energy.sink(this, 2 * ElectricCore.EU, 3);
    final ElectricCore core = new ElectricCore(sink);
    /** The circuit board in its socket: kept, and given back when the engine is broken. Forestry CE has no circuits of this kind. */
    private final ItemStack[] socket = new ItemStack[1];
    /** What the client knows of the EU in it, in hundredths. */
    private int meter;

    public ElectricalEngineTile() {
        super("electrical", 1);
    }

    @Override
    String title() {
        return TITLE;
    }

    @Override
    boolean accepts(int slot, ItemStack stack) {
        return Ic2Energy.charged(stack);
    }

    @Override
    void clientTick() {
        core.clientTick();
    }

    @Override
    void serverTick() {
        if (error(sink == null, "noEnergyNet")) return;
        sink.tick();
        boolean redstone = redstone();
        if (core.tick(redstone, target(getOrientation()))) tell();
        error(core.forceCooldown, "forcedCooldown");
        error(!redstone, "noRedstone");
        if (core.forceCooldown) return;
        if (slots[0] != null && redstone) {
            sink.discharge(slots[0], ElectricCore.EU * 3);
            markDirty();
        }
        if (every(80)) error(!sink.canUse(ElectricCore.EU), "noFuel");
    }

    private EngineCore.Target target(ForgeDirection side) {
        TileEntity there = worldObj.getTileEntity(xCoord + side.offsetX, yCoord + side.offsetY, zCoord + side.offsetZ);
        ForgeDirection from = side.getOpposite();
        if (!receives(there, from)) return null;
        if (there instanceof IEnergyReceiver receiver) return (energy, simulate) -> receiver.receiveEnergy(from, energy, simulate);
        return ((ElectricalEngineTile) there).core.energy::receiveEnergy;
    }

    private static boolean receives(TileEntity there, ForgeDirection from) {
        return (there instanceof IEnergyReceiver || there instanceof ElectricalEngineTile) && ((IEnergyConnection) there).canConnectEnergy(from);
    }

    private boolean receiverAt(ForgeDirection side) {
        // as Forestry 4 asked: with the side the engine faces now, not the one that is tried
        return receives(worldObj.getTileEntity(xCoord + side.offsetX, yCoord + side.offsetY, zCoord + side.offsetZ), getOrientation().getOpposite());
    }

    @Override
    void placed(EntityPlayer player, int side) {
        ForgeDirection behind = ForgeDirection.getOrientation(side).getOpposite();
        if (receiverAt(behind)) {
            setOrientation(behind);
            return;
        }
        faceBy(player);
        turn();
    }

    @Override
    boolean turn(ForgeDirection axis) {
        turn();
        return true;
    }

    private void turn() {
        for (int i = 1; i <= 6; i++) {
            ForgeDirection next = ForgeDirection.values()[(getOrientation().ordinal() + i) % 6];
            if (!receiverAt(next)) continue;
            setOrientation(next);
            return;
        }
    }

    @Override
    public boolean canConnectEnergy(ForgeDirection from) {
        return true;
    }

    @Override
    java.util.List<ItemStack> contents() {
        var out = super.contents();
        if (socket[0] != null) out.add(socket[0]);
        return out;
    }

    /** How full the EU store is, in parts of {@code of}. */
    int charge(int of) {
        return Math.min(of, meter * of / (200 * ElectricCore.EU));
    }

    @Override
    int[] shown() {
        return new int[] {core.output, core.energy.getEnergyStored(), core.heat, sink == null ? 0 : (int) (sink.stored() * 100)};
    }

    @Override
    void show(int what, int value) {
        switch (what) {
            case 0 -> core.output = value;
            case 1 -> core.energy.setEnergyStored(value);
            case 2 -> core.heat = value;
            default -> meter = value;
        }
    }

    @Override
    public void invalidate() {
        if (sink != null) sink.invalidate();
        super.invalidate();
    }

    @Override
    public void onChunkUnload() {
        if (sink != null) sink.unload();
        super.onChunkUnload();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        core.read(tag);
        if (sink != null) sink.read(tag);
        Parts.readItems(tag, "sockets", socket);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        core.write(tag);
        if (sink != null) sink.write(tag);
        Parts.writeItems(tag, "sockets", socket);
    }

    @Override
    void writeLook(NBTTagCompound tag) {
        super.writeLook(tag);
        tag.setBoolean("a", core.active);
        tag.setInteger("h", core.heat);
        tag.setFloat("s", core.speed);
    }

    @Override
    void readLook(NBTTagCompound tag) {
        super.readLook(tag);
        core.active = tag.getBoolean("a");
        core.heat = tag.getInteger("h");
        core.speed = tag.getFloat("s");
    }
}
