package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.FixTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.original.OriginalLane;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122;

/** The 1.12.2 mods' content of a world the original game wrote: the metadata means what the block's own {@code getStateFromMeta} says. */
public final class OriginalBlocks1122 implements OriginalLane {
    @Override
    public boolean reads(boolean on1122) {
        return on1122;
    }

    @Override
    public CompoundTag fixChunk(CompoundTag chunk) {
        return DataFix1122.original(FixTypes.CHUNK, chunk);
    }

    @Override
    public CompoundTag fixPlayer(CompoundTag player) {
        return DataFix1122.original(FixTypes.PLAYER, player);
    }

    @Override
    public CompoundTag fixLevel(CompoundTag data) {
        return DataFix1122.original(FixTypes.LEVEL, data);
    }

    @Override
    public void fixed(CompoundTag hosted) {
        DataFix1122.fixed(hosted);
    }

    @Override
    public void setAside(CompoundTag kept, CompoundTag chunk) {
        DataFix1122.setAside(kept, chunk);
    }

    @Override
    public void restored(CompoundTag hosted, CompoundTag kept) {
        DataFix1122.asOf(hosted, kept);
    }

    @Override
    public BlockState block(String name, int meta) {
        var block = Registries1122.BLOCKS.getValue(new ResourceLocation(name)); // air for an unknown name
        if (block == null) return null;
        // The saved number is what the block's getMetaFromState made of the state, and the host's property holds that number: no way round
        // through getStateFromMeta, which a mod may not be able to answer before the block is in a world.
        if (block.mcc$modern instanceof Legacy1122Block host) return SubtypeBlocks1122.canonical(host.stateForMeta(meta));
        return StatesBridge1122.toModern(block.getStateFromMeta(meta));
    }

    @Override
    public CompoundTag item(String name, CompoundTag stack, HolderLookup.Provider registries) {
        ItemStack read = new ItemStack(new NBTTagCompound(stack.copy()));
        if (read.isEmpty()) return null;
        var modern = Stacks1122.toModern(read);
        return modern.isEmpty() ? null : (CompoundTag) modern.save(registries);
    }

    @Override
    public CompoundTag blockEntity(BlockState state, BlockPos pos, CompoundTag tileEntity) {
        if (!(org.kylebeep.legacyconnector.core.SwappedTiles.make(pos, state) instanceof Legacy1122BlockEntity entity)) return null;
        CompoundTag out = new CompoundTag();
        out.putString("id", BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType()).toString());
        out.putInt("x", pos.getX());
        out.putInt("y", pos.getY());
        out.putInt("z", pos.getZ());
        out.put("legacy", tileEntity);
        return out;
    }

    @Override
    public CompoundTag entity(CompoundTag entity) {
        var type = Hosts1122.hostedType(entity.getString("id"));
        if (type == null) return null;
        entity.putString("id", type.toString());
        return entity;
    }

    /** {@code ForgeRegistry.add}: a block gets the lowest free number, and the game itself has all up to 255 but 253 and 254. Stacks are saved by name. */
    @Override
    public org.kylebeep.legacyconnector.core.original.OriginalIds numbersOfNewWorld() {
        var own = Registries1122.BLOCKS.mcc$ownNumbers().stream().filter(e -> !e.modern())
                .sorted(java.util.Comparator.comparingInt(org.kylebeep.legacyconnector.core.numbers.WorldNumbers.Entry::handle)).toList();
        var free = org.kylebeep.legacyconnector.core.original.OriginalNumbers.lowestFree(own.size(), n -> n < 253 || n == 255);
        java.util.Map<Integer, String> names = new java.util.LinkedHashMap<>();
        for (int i = 0; i < free.size(); i++) names.put(free.get(i), own.get(i).name());
        return org.kylebeep.legacyconnector.core.original.OriginalIds.of(names, java.util.Map.of(), true);
    }

    @Override
    public net.minecraft.resources.ResourceLocation biome(String name, int id) {
        if (name == null || name.startsWith("minecraft:")) return null;
        for (var biome : Registries1122.BIOMES.getValues()) {
            if (biome == null || !name.equalsIgnoreCase(String.valueOf(biome.getRegistryName()))) continue;
            return BiomeBridge1122.isModBiome(biome) ? BiomeBridge1122.modernId(biome) : null;
        }
        return null;
    }

    @Override
    public String playerDataKey() {
        return EntityBridge1122.CAPS_KEY;
    }

    @Override
    public String dimensionKey(int id) {
        if (!legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$ownRegistered(id)) return null;
        return Dimensions1122.levelKey(id).location().toString();
    }

    @Override
    public String dimensionFolder(ResourceKey<Level> dimension) {
        for (int id : legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.getStaticDimensionIDs()) {
            if (id >= -1 && id <= 1 || !Dimensions1122.levelKey(id).equals(dimension)) continue;
            var provider = Dimensions1122.newProvider(id);
            return provider == null ? null : provider.getSaveFolder();
        }
        return null;
    }
}
