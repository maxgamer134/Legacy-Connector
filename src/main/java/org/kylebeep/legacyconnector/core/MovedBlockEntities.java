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
    /** And the block's state beside it: a lectern's book and a hive's honey are told there, and the old mod carries a metadata that knows neither. */
    private static final String STATE = "legacyconnector:state";

    /**
     * What the block entity saves of itself goes into the tag an old mod takes of its view: a mod that carries blocks saves the tile entity, sets the block
     * elsewhere and reads the tag there. The view knows items at most; energy, fluids and what else a modern machine keeps are only in its own data.
     */
    public static void write(BlockEntity be, net.minecraft.nbt.CompoundTag tag) {
        try {
            tag.put(OWN, be.saveWithId(registries(be)));
            tag.put(STATE, net.minecraft.nbt.NbtUtils.writeBlockState(be.getBlockState()));
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").error("The contents of {} are missing in the data an old mod saves of it", be.getBlockPos(), e);
        }
    }

    /** The other way round; a tag without such data, or with those of another kind of block entity, changes nothing. */
    public static void read(BlockEntity be, net.minecraft.nbt.CompoundTag tag) {
        var own = tag.getCompound(OWN);
        var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType());
        if (id == null || !id.toString().equals(own.getString("id"))) return;
        if (tag.contains(STATE, net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            stands(be, net.minecraft.nbt.NbtUtils.readBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(), tag.getCompound(STATE)));
        }
        be.loadWithComponents(own.copy(), registries(be));
        changed(be);
    }

    /**
     * The block a mod set for a carried one gets the state it had, fitted to its new neighbours as the game does for a block an enderman puts down. The way it
     * faces is only taken over where the mod chose none, and what belongs to the moment or the place (pressed, open, in water) never.
     */
    public static void stands(BlockEntity be, net.minecraft.world.level.block.state.BlockState before) {
        if (!(be.getLevel() instanceof net.minecraft.server.level.ServerLevel level) || be.isRemoved()) return;
        var now = level.getBlockState(be.getBlockPos());
        if (now == before || now.getBlock() != before.getBlock()) return;
        boolean chosen = now != now.getBlock().defaultBlockState();
        var next = now;
        for (var property : before.getProperties()) {
            if (property == net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED
                    || property == net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED
                    || property == net.minecraft.world.level.block.state.properties.BlockStateProperties.TRIGGERED
                    || property == net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN || chosen && faces(property)) continue;
            next = with(next, before, property);
        }
        next = net.minecraft.world.level.block.Block.updateFromNeighbourShapes(next, level, be.getBlockPos());
        if (next == now || next.getBlock() != now.getBlock()) return;
        level.setBlock(be.getBlockPos(), next, net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
    }

    private static boolean faces(net.minecraft.world.level.block.state.properties.Property<?> property) {
        var type = property.getValueClass();
        return type == net.minecraft.core.Direction.class || type == net.minecraft.core.Direction.Axis.class || type == net.minecraft.core.FrontAndTop.class
                || property == net.minecraft.world.level.block.state.properties.BlockStateProperties.ROTATION_16;
    }

    private static <T extends Comparable<T>> net.minecraft.world.level.block.state.BlockState with(net.minecraft.world.level.block.state.BlockState to,
            net.minecraft.world.level.block.state.BlockState from, net.minecraft.world.level.block.state.properties.Property<T> property) {
        return to.setValue(property, from.getValue(property));
    }

    /**
     * The same for a block entity that is a container, whose items the old mod finds in the tag as its own version wrote them ("Items", always there, also when
     * it is empty). A mod that took that list out hands the items over itself, or wants none of them: then they do not come back out of the data either.
     */
    public static void readItems(BlockEntity be, net.minecraft.world.Container items, net.minecraft.nbt.CompoundTag tag) {
        read(be, tag);
        if (in(tag) && !tag.contains("Items")) items.clearContent();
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
