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
import org.kylebeep.legacyconnector.core.original.OriginalLane;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;

/** The 1.7.10 mods' content of a world the original game wrote, by the names the mods registered. */
public final class OriginalBlocks1710 implements OriginalLane {
    private static final java.util.Map<legacyconnector.v1_7_10.net.minecraft.block.Block, BlockState[]> FORMS =
            java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private static final java.util.Map<String, TileForm> TILES = new java.util.concurrent.ConcurrentHashMap<>();

    /** How a modern block takes over what an old library's tile entity saved. */
    public interface TileForm {
        /** The saved form of the block entity at the place, its position left out; null when it cannot take all of it. */
        CompoundTag of(BlockState state, CompoundTag tileEntity, HolderLookup.Provider registries);

        /** Whether the modern block entity holds nothing but what a newly placed one does. */
        boolean empty(CompoundTag saved);
    }

    /** What becomes of an old library's tile entity of that id in an original world, where its block has an {@link #originalForm original form}. */
    public static void originalTile(String id, TileForm form) {
        TILES.put(id, form);
    }

    /**
     * What a bridge's stand-in for a block of an old library becomes in an original world, by metadata. A metadata value with null is not converted: no
     * such block, or one whose tile entity saved what the modern block cannot take; the world keeps both as they were.
     */
    public static void originalForm(legacyconnector.v1_7_10.net.minecraft.block.Block standIn, BlockState[] byMeta) {
        FORMS.put(standIn, byMeta.clone());
    }

    @Override
    public boolean reads(boolean on1122) {
        return !on1122;
    }

    @Override
    public BlockState block(String name, int meta) {
        var block = BlockBridge.byName(name);
        BlockState[] forms = block == null ? null : FORMS.get(block);
        if (forms != null) return meta >= 0 && meta < forms.length ? forms[meta] : null;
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
        if (item == null) return null;
        ItemBridge.OriginalForm form = ItemBridge.originalForm(item);
        if (form != null) {
            var read = form.of(stack.getShort("Damage"), stack.getByte("Count"), stack.getCompound("tag"), registries);
            return read == null || read.isEmpty() ? null : (CompoundTag) read.save(registries);
        }
        if (modernOnly(item.mcc$vanilla) && BackportStandIns1710.item(name) == null) return null;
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
    public CompoundTag blockEntity(BlockState state, BlockPos pos, CompoundTag tileEntity, HolderLookup.Provider registries) {
        TileForm form = TILES.get(tileEntity.getString("id"));
        CompoundTag out = form == null ? null : form.of(state, tileEntity, registries);
        if (out == null) return blockEntity(state, pos, tileEntity);
        out.putInt("x", pos.getX());
        out.putInt("y", pos.getY());
        out.putInt("z", pos.getZ());
        return out;
    }

    @Override
    public boolean untouched(CompoundTag hosted, CompoundTag tileEntity) {
        TileForm form = TILES.get(tileEntity.getString("id"));
        if (form != null) return form.empty(hosted);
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
