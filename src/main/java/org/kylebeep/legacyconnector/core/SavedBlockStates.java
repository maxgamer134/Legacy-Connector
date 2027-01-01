package org.kylebeep.legacyconnector.core;

import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * A state of a vanilla block a mod keeps in its own data (a carried block, a moving structure, a disguise), written by the game of an older version. The
 * game upgrades its own chunks and structures only, so up to 1.16.5 a full cauldron ({@code minecraft:cauldron[level=3]}) came back empty, and a wall of
 * 1.15.2 without its sides. A state with a property its block does not have today, or a value the property does not, goes through the game's own upgrade.
 * The data says no version; a state every part of which is valid today is never touched.
 */
public final class SavedBlockStates {
    /** 1.13.2, the first version with these states among those hosted. */
    private static final int OLDEST = 1631;

    private SavedBlockStates() {}

    /** What {@code tag} means: {@code read}, which the game made of it, or the state its upgrade gives when that keeps more of the tag. */
    public static BlockState now(BlockState read, CompoundTag tag) {
        BlockState swapped = SwappedNames.now(tag);
        if (swapped != null) return swapped;
        if (!tag.contains("Properties", Tag.TAG_COMPOUND) || !vanilla(tag.getString("Name"))) return read;
        int lost = lost(read.getBlock(), tag.getCompound("Properties"));
        if (lost == 0) return read;
        CompoundTag upgraded;
        try {
            upgraded = (CompoundTag) DataFixers.getDataFixer().update(References.BLOCK_STATE, new com.mojang.serialization.Dynamic<Tag>(NbtOps.INSTANCE, tag.copy()),
                    OLDEST, SharedConstants.getCurrentVersion().getDataVersion().getVersion()).getValue();
        } catch (RuntimeException e) {
            return read;
        }
        if (upgraded.equals(tag)) return read;
        ResourceLocation id = ResourceLocation.tryParse(upgraded.getString("Name"));
        Optional<Block> block = id == null ? Optional.empty() : BuiltInRegistries.BLOCK.getOptional(id);
        CompoundTag properties = upgraded.getCompound("Properties");
        if (block.isEmpty() || lost(block.get(), properties) >= lost) return read;
        BlockState state = block.get().defaultBlockState();
        for (String key : properties.getAllKeys()) state = with(state, block.get().getStateDefinition().getProperty(key), properties.getString(key));
        return state;
    }

    private static boolean vanilla(String name) {
        return name.startsWith("minecraft:") || !name.isEmpty() && name.indexOf(':') < 0;
    }

    /** How many of the properties the block cannot hold. */
    private static int lost(Block block, CompoundTag properties) {
        int lost = 0;
        for (String key : properties.getAllKeys()) {
            Property<?> property = block.getStateDefinition().getProperty(key);
            if (property == null || property.getValue(properties.getString(key)).isEmpty()) lost++;
        }
        return lost;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        return property == null ? state : property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }
}
