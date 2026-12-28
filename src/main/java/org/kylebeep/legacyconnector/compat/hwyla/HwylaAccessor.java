package org.kylebeep.legacyconnector.compat.hwyla;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Everything Waila's three accessors answer, for one look. Block looks have no entity, entity looks no block, side or position. */
public record HwylaAccessor(Level getWorld, Player getPlayer, BlockState getBlockState, BlockEntity getTileEntity, Entity getEntity, HitResult getHitResult,
        BlockPos getPosition, Direction getSide, ItemStack getStack, CompoundTag synced, Vec3 getRenderingPosition, double getPartialFrame)
        implements ICommonAccessor, IDataAccessor, IEntityAccessor {
    @Override
    public Block getBlock() {
        return getBlockState == null ? Blocks.AIR : getBlockState.getBlock();
    }

    @Override
    public Identifier getBlockId() {
        return BuiltInRegistries.BLOCK.getKey(getBlock());
    }

    /** What the server sent; until it has, what the client knows itself. */
    @Override
    public CompoundTag getServerData() {
        if (synced != null) return synced;
        CompoundTag own = null;
        if (getTileEntity != null) own = getTileEntity.saveWithoutMetadata(getWorld.registryAccess());
        else if (getEntity != null) own = getEntity.saveWithoutId(new CompoundTag());
        return own == null ? new CompoundTag() : own;
    }
}
