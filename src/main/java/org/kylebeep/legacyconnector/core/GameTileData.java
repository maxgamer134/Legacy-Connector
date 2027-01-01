package org.kylebeep.legacyconnector.core;

import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.Nameable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * The data of the game's own block entity for a mod's tile entity that took its place (a furnace of a world from before the mod, one of a village):
 * the old games saved both in one shape, so the mod's furnace went on where the game's was. Today's data differ in how they write
 * items and names; the rest (burning and cooking times, a loot table) kept its keys.
 */
public final class GameTileData {
    private GameTileData() {}

    /** The tag in the old shape when it was saved by a block entity of the game's that belongs to the host's block, else null. */
    public static CompoundTag read(BlockEntity host, CompoundTag tag, HolderLookup.Provider registries, Function<ItemStack, CompoundTag> oldItem) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("id"));
        if (id == null || !id.getNamespace().equals("minecraft")) return null;
        BlockEntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null || type == host.getType() || !type.isValid(host.getBlockState())) return null;
        BlockEntity game = BlockEntity.loadStatic(host.getBlockPos(), host.getBlockState(), tag, registries);
        if (game == null) return null;
        CompoundTag old = tag.copy();
        old.remove("id");
        old.remove("components");
        if (game instanceof Container slots && old.contains("Items")) {
            ListTag items = new ListTag();
            for (int i = 0; i < slots.getContainerSize(); i++) {
                var stack = slots.getItem(i);
                if (stack.isEmpty()) continue;
                CompoundTag item = oldItem.apply(stack).copy();
                item.putByte("Slot", (byte) i);
                items.add(item);
            }
            old.put("Items", items);
        }
        if (old.contains("CustomName")) {
            var name = game instanceof Nameable n ? n.getCustomName() : null;
            if (name == null) old.remove("CustomName");
            else old.putString("CustomName", LegacyText.of(name));
        }
        return old;
    }
}
