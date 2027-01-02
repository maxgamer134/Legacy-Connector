package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;

/**
 * What {@code Block.createTileEntity} answers for a block whose block entity 1.7.10 had no class for (a barrel, a modern mod's machine), and
 * {@code TileEntity.createAndLoadEntity} for data taken of one: a new, empty tile entity that stands nowhere. The block's own block entity is neither made nor
 * looked at, and is never replaced by this one: a mod that puts it into the world hands over what it read into it ({@link TileEntityBridge#fill}). From there on
 * it reads and writes that block entity, as 1.7.10's world kept the object it was given: a mod may put it down first and read the tag into it then.
 */
public final class AnsweredTile1710 extends TileEntity {
    private NBTTagCompound data;
    /** What the world hands out for the place this one was put to, or null before that. */
    private TileEntity placed;

    /** What a mod read into it, or null. */
    NBTTagCompound data() {
        return data;
    }

    void placedAs(TileEntity view) {
        placed = view;
        worldObj = view.worldObj;
        xCoord = view.xCoord;
        yCoord = view.yCoord;
        zCoord = view.zCoord;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        data = (NBTTagCompound) tag.copy();
        if (placed != null) TileEntityBridge.read(placed, data);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        if (placed != null) {
            placed.writeToNBT(tag);
            return;
        }
        if (data != null) for (Object key : data.getKeySet()) tag.setTag((String) key, data.getTag((String) key).copy());
        super.writeToNBT(tag);
        if (data != null && data.hasKey("id")) tag.setTag("id", data.getTag("id").copy()); // of the block entity the data come from
    }
}
