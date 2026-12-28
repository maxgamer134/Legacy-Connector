package org.kylebeep.legacyconnector.compat.hwyla;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Waila's (HWYLA 1.10, for Minecraft 1.13.2 to 1.16.5) view of what the crosshair is on, block or entity ({@link HwylaAccessor}). */
public interface ICommonAccessor {
    Level getWorld();

    Player getPlayer();

    Block getBlock();

    Identifier getBlockId();

    BlockEntity getTileEntity();

    Entity getEntity();

    BlockPos getPosition();

    Vec3 getRenderingPosition();

    CompoundTag getServerData();

    double getPartialFrame();

    Direction getSide();

    ItemStack getStack();
}
