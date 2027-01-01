package org.kylebeep.legacyconnector.core;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * A block entity of the game, or of a modern mod, that a legacy mod carries to another place. The old game's tile entity was an object of its own:
 * a mover (frames, pistons, a carrying wand) took it out of the world, set the block elsewhere and put the same object there. The modern block has made
 * a new, empty block entity by then and none can change its place, so the new one takes over what the old one holds.
 */
public final class MovedBlockEntities {
    private MovedBlockEntities() {}

    /** Everything {@code from} would save goes into {@code to}; false when they are of different types. */
    public static boolean copy(BlockEntity from, BlockEntity to, HolderLookup.Provider registries) {
        if (from.getType() != to.getType()) return false;
        if (from != to) {
            to.loadWithComponents(from.saveWithoutMetadata(registries), registries);
            changed(to);
        }
        return true;
    }

    /** Where the tag of an old mod's view carries what the block entity itself saves. */
    private static final String OWN = "legacyconnector:data";

    /**
     * What the block entity saves of itself goes into the tag an old mod takes of its view: a mod that carries blocks saves the tile entity, sets the block
     * elsewhere and reads the tag there. The view knows items at most; energy, fluids and what else a modern machine keeps are only in its own data.
     */
    public static void write(BlockEntity be, net.minecraft.nbt.CompoundTag tag) {
        try {
            tag.put(OWN, be.saveWithId(registries(be)));
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").error("The contents of {} are missing in the data an old mod saves of it", be.getBlockPos(), e);
        }
    }

    /** The other way round; a tag without such data, or with those of another kind of block entity, changes nothing. */
    public static void read(BlockEntity be, net.minecraft.nbt.CompoundTag tag) {
        var own = tag.getCompound(OWN);
        var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType());
        if (id == null || !id.toString().equals(own.getString("id"))) return;
        be.loadWithComponents(own.copy(), registries(be));
        changed(be);
    }

    /** Whether the tag was taken of the view of a block entity of the game or of a modern mod, for which the old version has no class. */
    public static boolean in(net.minecraft.nbt.CompoundTag tag) {
        return tag.contains(OWN, net.minecraft.nbt.Tag.TAG_COMPOUND);
    }

    private static HolderLookup.Provider registries(BlockEntity be) {
        if (be.getLevel() != null) return be.getLevel().registryAccess();
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer(); // one made for a chunk that is no world yet
        return server == null ? net.minecraft.core.RegistryAccess.EMPTY : server.registryAccess();
    }

    /** The block entity is saved with its chunk and shown anew to the players around. */
    public static void changed(BlockEntity be) {
        be.setChanged();
        if (be.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            level.sendBlockUpdated(be.getBlockPos(), be.getBlockState(), be.getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }
}
