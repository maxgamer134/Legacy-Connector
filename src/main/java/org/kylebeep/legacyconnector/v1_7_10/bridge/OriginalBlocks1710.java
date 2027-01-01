package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.compat.backport.BackportStandIns1710;
import org.kylebeep.legacyconnector.core.SavedName;
import org.kylebeep.legacyconnector.core.numbers.WorldNumbers;
import org.kylebeep.legacyconnector.core.original.OriginalIds;
import org.kylebeep.legacyconnector.core.original.OriginalLane;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;

/** The 1.7.10 mods' content of a world the original game wrote, by the names the mods registered. */
public final class OriginalBlocks1710 implements OriginalLane {
    @Override
    public boolean reads(boolean on1122) {
        return !on1122;
    }

    @Override
    public BlockState block(String name, int meta) {
        var block = BlockBridge.byName(name);
        // byName also finds what only the modern registries have, which says nothing about this world's metadata
        if (block == null || modernOnly(block.mcc$vanilla) && BackportStandIns1710.block(name) == null) return null;
        return BlockBridge.toModern(block, meta);
    }

    private static boolean modernOnly(VanillaInfo vanilla) {
        return vanilla != null && vanilla.legacyId() < 0;
    }

    @Override
    public CompoundTag item(String name, CompoundTag stack, HolderLookup.Provider registries) {
        var item = ItemBridge.byName(name);
        if (item == null || modernOnly(item.mcc$vanilla) && BackportStandIns1710.item(name) == null) return null;
        // the number the item has now, in a stack that is otherwise the saved one: read as 1.7.10 read it, with its tag and capabilities
        CompoundTag now = stack.copy();
        now.putShort("id", (short) legacyconnector.v1_7_10.net.minecraft.item.Item.getIdFromItem(item));
        ItemStack read = ItemStack.loadItemStackFromNBT(new NBTTagCompound(now));
        if (read == null) return null;
        var modern = ItemStack.mcc$toModern(read);
        return modern.isEmpty() ? null : (CompoundTag) modern.save(registries);
    }

    @Override
    public CompoundTag blockEntity(BlockState state, BlockPos pos, CompoundTag tileEntity) {
        if (!(org.kylebeep.legacyconnector.core.SwappedTiles.make(pos, state) instanceof LegacyBlockEntity entity)) return null;
        // a class that is not here would be replaced by the block's default one, and its data dropped
        if (!TileEntityBridge.knows(tileEntity.getString("id"))) return null;
        CompoundTag out = new CompoundTag();
        out.putString("id", BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType()).toString());
        out.putInt("x", pos.getX());
        out.putInt("y", pos.getY());
        out.putInt("z", pos.getZ());
        out.put("legacy", tileEntity);
        return out;
    }

    @Override
    public boolean untouched(CompoundTag hosted, CompoundTag tileEntity) {
        CompoundTag now = hosted.getCompound("legacy").copy();
        if (!TileEntityBridge.same(now.getString("id"), tileEntity.getString("id"))) return false;
        CompoundTag fresh = TileEntityBridge.savedNew(tileEntity.getString("id"));
        if (fresh == null) return false;
        for (String key : new String[] {"id", "x", "y", "z"}) {
            now.remove(key);
            fresh.remove(key);
        }
        return now.equals(fresh);
    }

    @Override
    public CompoundTag entity(CompoundTag entity) {
        Class<?> type = legacyconnector.v1_7_10.net.minecraft.entity.EntityList.stringToClassMapping.get(entity.getString("id"));
        var info = type == null ? null : LegacyHosts.info(type);
        if (info == null) return null; // no mod's, or one that is not installed
        entity.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(info.type()).toString());
        // 1.7.10 saved a name as plain text, which the host's legacy reading has to be told
        if (entity.contains("CustomName", 8) && !entity.getString("CustomName").isEmpty()) SavedName.plain(entity);
        return entity;
    }

    /**
     * {@code FMLControlledNamespacedRegistry.add}: a block gets the lowest free number of the list blocks and items share, where the game's own items and
     * records have theirs too; an item of its own the lowest from 4096 on, a block's item the block's.
     */
    @Override
    public OriginalIds numbersOfNewWorld() {
        return numbersOfNewWorld(BlockBridge.numbered(), ItemBridge.numbered());
    }

    static OriginalIds numbersOfNewWorld(java.util.List<WorldNumbers.Entry> blocks, java.util.List<WorldNumbers.Entry> items) {
        var own = blocks.stream().filter(e -> !e.modern()).toList();
        var free = org.kylebeep.legacyconnector.core.original.OriginalNumbers.lowestFree(own.size(),
                n -> n < 165 || n >= 170 && n <= 175 || n >= 256 && n <= 422 || n >= 2256 && n <= 2267);
        java.util.Map<Integer, String> blockNames = new java.util.LinkedHashMap<>(), itemNames = new java.util.LinkedHashMap<>();
        java.util.Map<Integer, Integer> numbers = new java.util.HashMap<>();
        for (int i = 0; i < free.size(); i++) {
            blockNames.put(free.get(i), own.get(i).name());
            numbers.put(own.get(i).handle(), free.get(i));
        }
        int next = 4096;
        for (var item : items) {
            if (item.modern()) continue;
            Integer ofBlock = numbers.get(item.handle());
            itemNames.put(ofBlock != null ? ofBlock : next++, item.name());
        }
        return OriginalIds.of(blockNames, itemNames, false);
    }

    @Override
    public ResourceLocation biome(String name, int id) {
        // 1.7.10 saved no names: the number the mod registers now
        var all = BiomeGenBase.getBiomeGenArray();
        return id < all.length && all[id] != null && all[id].mcc$isModBiome() ? all[id].mcc$modernId() : null;
    }

    @Override
    public String playerDataKey() {
        return EntityBridge.EXTENDED_KEY;
    }

    @Override
    public String dimensionKey(int id) {
        if (!legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$registered(id)) return null;
        return LegacyDimensions.levelKey(id).location().toString();
    }

    @Override
    public String dimensionFolder(ResourceKey<Level> dimension) {
        var dimensions = legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$modDimensions();
        for (var entry : dimensions.entrySet()) {
            int id = entry.getKey();
            if (id >= -1 && id <= 1 || !LegacyDimensions.levelKey(id).equals(dimension)) continue;
            // made here: DimensionManager.createProviderFor would load the level, which is what is being opened
            try {
                var constructor = Declared.constructor(entry.getValue());
                constructor.setAccessible(true);
                var provider = (WorldProvider) constructor.newInstance();
                provider.setDimension(id);
                return provider.getSaveFolder();
            } catch (ReflectiveOperationException e) {
                return "DIM" + id;
            }
        }
        return null;
    }

    @Override
    public String currentName(boolean block, String name) {
        if (block) {
            var found = BlockBridge.byName(name);
            var current = found == null ? null : BlockBridge.nameOf(found);
            return current == null ? name : current;
        }
        var found = ItemBridge.byName(name);
        var current = found == null ? null : ItemBridge.nameOf(found);
        return current == null ? name : current;
    }
}
