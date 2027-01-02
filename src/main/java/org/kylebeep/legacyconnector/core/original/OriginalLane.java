package org.kylebeep.legacyconnector.core.original;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** How an old version's platform hosts what a world of the original game names. Called from chunk threads. */
public interface OriginalLane {
    /**
     * Whether this platform's mods are the ones of the world: one the 1.7.10 platform hosts (1.7.10 and older), or one the 1.12.2 platform hosts
     * (1.8 to 1.12.2). The other platform is not asked about anything of the world: the same number or name means something else to it.
     */
    default boolean reads(boolean on1122) {
        return true;
    }

    /**
     * Mods' data fixes over a chunk as the original game saved it, before anything is taken out of it. Never changes the tag given: hands that one
     * back when there is nothing to fix, else a fixed copy.
     */
    default CompoundTag fixChunk(CompoundTag chunk) {
        return chunk;
    }

    /** The same over a {@code playerdata} file. */
    default CompoundTag fixPlayer(CompoundTag player) {
        return player;
    }

    /** The same over the {@code Data} of a {@code level.dat}, its player included. */
    default CompoundTag fixLevel(CompoundTag data) {
        return data;
    }

    /** The saved form of a host block entity or entity made from the fixed chunk: may record the data versions it was fixed to. */
    default void fixed(CompoundTag hosted) {}

    /** An old tile entity or entity without a host, about to be kept: may record the data versions it has, of which {@code chunk} says what it was saved with. */
    default void setAside(CompoundTag kept, CompoundTag chunk) {}

    /**
     * The saved form of a host made from data that was set aside when its world was converted: the data counts as fixed only as far as {@code kept} says,
     * so that the fixes of a mod that was missing then still run.
     */
    default void restored(CompoundTag hosted, CompoundTag kept) {}

    /**
     * The numbers of a save that a mod brings along and puts into its dimension's folder: the ones the original game gave that mod's blocks and
     * items in a world of its own. Null when this platform cannot tell.
     */
    default OriginalIds shippedIds(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        return null;
    }

    /** The modern state of the mod block of that name and metadata; null when this platform has no such block. */
    BlockState block(String name, int meta);

    /**
     * The mod item stack as the game saves a modern one; null when this platform has no such item.
     *
     * @param stack the old stack as it was saved, its {@code id} still the original game's number or name
     */
    CompoundTag item(String name, CompoundTag stack, HolderLookup.Provider registries);

    /**
     * The saved form of the host block entity holding the old tile entity's data unchanged, so the mod's own {@code readFromNBT} reads it; null when
     * the block at the position hosts no such tile entity.
     */
    CompoundTag blockEntity(BlockState state, BlockPos pos, CompoundTag tileEntity);

    /** Whether the saved host block entity is of the same kind as the old tile entity and holds nothing but what a newly made one saves. */
    default boolean untouched(CompoundTag hosted, CompoundTag tileEntity) {
        return false;
    }

    /**
     * The saved form of the host entity for a mod's old entity: the old tag, so the mod's own {@code readEntityFromNBT} reads it, with the host
     * type as its {@code id}; null when no installed mod has the entity. May change the tag given.
     */
    default CompoundTag entity(CompoundTag entity) {
        return null;
    }

    /** The level key, as text, of the installed mod dimension the old game numbered {@code id}; null when no installed mod has that number. */
    default String dimensionKey(int id) {
        return null;
    }

    /** The folder in the world's root where the old game kept the mod dimension of that key; null when it is not one of this platform's. */
    default String dimensionFolder(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        return null;
    }

    /** The key of the installed mod's biome that the old world numbered {@code id} and, from 1.8.9 on, called {@code name}; null when it is none. */
    default net.minecraft.resources.ResourceLocation biome(String name, int id) {
        return null;
    }

    /** The key in a player's persistent data from which this platform reads what mods saved on the player; null for none. */
    default String playerDataKey() {
        return null;
    }

    /** The name the platform knows the block or item by, which may differ in case from the world's. */
    default String currentName(boolean block, String name) {
        return name;
    }
}
