package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;

/**
 * What {@code Block.createTileEntity} answers for a modern mod's block that holds a block entity, and {@code TileEntity.create} for data taken of one: a new, empty tile entity that stands nowhere. The block's
 * own block entity is neither made nor looked at, and is never replaced by this one: a mod that puts it into the world hands over what it read into it
 * ({@link TileViews1122#fill}). From there on it reads and writes that block entity, as 1.12.2's world kept the object it was given: a mod may put it down
 * first and read the tag into it then.
 */
public final class AnsweredTile1122 extends TileEntity {
    private NBTTagCompound data;
    /** What the world hands out for the place this one was put to, or null before that. */
    private TileEntity placed;

    /** What a mod read into it, or null. */
    NBTTagCompound data() {
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        data = tag.copy();
        if (placed != null) TileViews1122.read(placed, data);
    }

    void placedAs(TileEntity view) {
        placed = view;
        mcc$bind(view.getWorld(), view.getPos(), null);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        if (placed != null) return placed.writeToNBT(tag);
        if (data != null) for (String key : data.getKeySet()) tag.setTag(key, data.getTag(key).copy());
        super.writeToNBT(tag);
        if (data != null && data.hasKey("id")) tag.setTag("id", data.getTag("id").copy()); // of the block entity the data come from
        return tag;
    }
}
