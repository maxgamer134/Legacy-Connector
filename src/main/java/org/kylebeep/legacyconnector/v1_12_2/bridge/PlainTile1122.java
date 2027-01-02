package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import org.kylebeep.legacyconnector.core.MovedBlockEntities;

/**
 * The tile entity of a block entity the old version had no class for and that offers it nothing either, no items, fluids or energy (a beehive, a lectern, a
 * sign post of a modern mod). The block says it has one ({@code hasTileEntity}), so the world has to show one: a mod that carries blocks otherwise takes the block
 * and leaves its contents behind. It is a bare tile entity: no inventory and no tank, so pipes do not connect and machines push nothing into it. It writes what
 * the block entity saves and reads it back. Made anew each time, never kept: the block entity may offer something later and then has a view of that kind.
 */
public final class PlainTile1122 extends TileEntity {
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (mcc$host != null) MovedBlockEntities.write(mcc$host, tag.mcc$modern());
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (mcc$host != null) MovedBlockEntities.read(mcc$host, tag.mcc$modern());
    }
}
