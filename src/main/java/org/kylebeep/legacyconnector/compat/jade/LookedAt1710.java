package org.kylebeep.legacyconnector.compat.jade;

import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaCommonAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaDataAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaEntityAccessor;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;

/** Waila's accessor for both: of the block and of the entity one is null. */
record LookedAt1710(IWailaDataAccessor block, IWailaEntityAccessor entity) implements IWailaCommonAccessor {
    @Override public World getWorld() { return block != null ? block.getWorld() : entity.getWorld(); }
    @Override public EntityPlayer getPlayer() { return block != null ? block.getPlayer() : entity.getPlayer(); }
    @Override public Block getBlock() { return block == null ? null : block.getBlock(); }
    @Override public int getBlockID() { return block == null ? 0 : block.getBlockID(); }
    @Override public String getBlockQualifiedName() { return block == null ? "" : block.getBlockQualifiedName(); }
    @Override public int getMetadata() { return block == null ? -1 : block.getMetadata(); }
    @Override public TileEntity getTileEntity() { return block == null ? null : block.getTileEntity(); }
    @Override public Entity getEntity() { return entity == null ? null : entity.getEntity(); }
    @Override public MovingObjectPosition getPosition() { return block != null ? block.getPosition() : entity.getPosition(); }
    @Override public Vec3 getRenderingPosition() { return block != null ? block.getRenderingPosition() : entity.getRenderingPosition(); }
    @Override public NBTTagCompound getNBTData() { return block != null ? block.getNBTData() : entity.getNBTData(); }
    @Override public int getNBTInteger(NBTTagCompound tag, String key) { return tag == null ? 0 : tag.getInteger(key); }
    @Override public double getPartialFrame() { return block != null ? block.getPartialFrame() : entity.getPartialFrame(); }
    @Override public ForgeDirection getSide() { return block == null ? ForgeDirection.UNKNOWN : block.getSide(); }
    @Override public ItemStack getStack() { return block == null ? null : block.getStack(); }
}
