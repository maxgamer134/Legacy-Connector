package org.kylebeep.legacyconnector.compat.forestry;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OriginalBlocks1710;

/**
 * Forestry 4's hives of an original world. A swarm's hive holds the bees that moved in, which it gives when it is broken: Forestry CE saves them in the same
 * two slots under the same name, each as the game saves a stack now. The wild hives have the same tile entity with nothing in it.
 */
final class OldHives implements OriginalBlocks1710.TileForm {
    static final String TILE = "forestry.Swarm";
    private static final String SLOTS = "Contained";
    private static final int SIZE = 2;
    private static final ResourceLocation MODERN = ResourceLocation.fromNamespaceAndPath("forestry", "hive");

    @Override
    public CompoundTag of(BlockState state, CompoundTag tileEntity, HolderLookup.Provider registries) {
        var type = BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(MODERN).orElse(null);
        if (type == null || !type.isValid(state)) return null;
        ListTag bees = bees(tileEntity, registries);
        if (bees == null) return null;
        CompoundTag out = new CompoundTag();
        out.putString("id", MODERN.toString());
        out.put(SLOTS, bees);
        return out;
    }

    /** The stacks of the two slots as Forestry CE saves them, or null when one cannot be taken over. */
    static ListTag bees(CompoundTag tileEntity, HolderLookup.Provider registries) {
        ListTag old = tileEntity.getList(SLOTS, Tag.TAG_COMPOUND), out = new ListTag();
        List<ItemStack> slots = new ArrayList<>();
        for (int i = 0; i < old.size(); i++) {
            int slot = old.getCompound(i).getByte("Slot");
            if (slot < 0 || slot >= SIZE || !OldStacks.put(slots, slot, old.getCompound(i), registries)) return null;
        }
        for (int slot = 0; slot < slots.size(); slot++) {
            if (slots.get(slot).isEmpty()) continue;
            // Forestry CE reads them without the registries
            Tag saved = ItemStack.CODEC.encodeStart(NbtOps.INSTANCE, slots.get(slot)).result().orElse(null);
            if (!(saved instanceof CompoundTag stack)) return null;
            stack.putInt("Slot", slot);
            out.add(stack);
        }
        return out;
    }

    @Override
    public boolean empty(CompoundTag saved) {
        return saved.getString("id").equals(MODERN.toString()) && saved.getList(SLOTS, Tag.TAG_COMPOUND).isEmpty();
    }
}
