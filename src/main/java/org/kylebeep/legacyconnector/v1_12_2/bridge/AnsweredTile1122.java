package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;

/**
 * What {@code Block.createTileEntity} answers for a modern mod's block that holds a block entity: a new, empty tile entity that stands nowhere. The block's
 * own block entity is neither made nor looked at, and is never replaced by this one: a mod that puts it into the world hands over what it read into it
 * ({@link TileViews1122#fill}).
 */
public final class AnsweredTile1122 extends TileEntity {
    private NBTTagCompound data;

    /** What a mod read into it, or null. */
    NBTTagCompound data() {
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        data = tag.copy();
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        if (data != null) for (String key : data.getKeySet()) tag.setTag(key, data.getTag(key).copy());
        return super.writeToNBT(tag);
    }
}
