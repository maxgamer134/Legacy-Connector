package org.kylebeep.legacyconnector.core;

import java.util.Optional;
import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A mod's own dispenser tile entity in the game's dispenser or dropper, as the block entity the game's block dispenses from. It stands in no chunk: the host of
 * the mod's tile entity does, and the block asks for the game's class, where the old blocks asked for a {@code TileEntityDispenser} and got the mod's. The slot
 * is the one the mod's class chooses, and what a behaviour leaves over (an emptied bucket) goes where the mod's class puts it.
 */
public final class GuestDispenser extends DispenserBlockEntity {
    /** A host of legacy tile entities. */
    public interface Host {
        /** The dispenser it holds, or null when its tile entity is none. */
        DispenserBlockEntity mcc$dispenser(BlockEntityType<? extends DispenserBlockEntity> type);
    }

    private final Container slots;
    private final IntSupplier chosen;
    private final ToIntFunction<ItemStack> added;

    /** {@code chosen}: the slot to dispense from, -1 for none. {@code added}: puts a stack into a free slot and answers it, -1 when none is free. */
    public GuestDispenser(BlockEntityType<? extends DispenserBlockEntity> type, BlockPos pos, BlockState state, Level level, Container slots, IntSupplier chosen,
            ToIntFunction<ItemStack> added) {
        super(type, pos, state);
        this.slots = slots;
        this.chosen = chosen;
        this.added = added;
        setLevel(level);
    }

    /** What the game's block found in its place, or the mod's dispenser there. */
    public static <T extends DispenserBlockEntity> Optional<DispenserBlockEntity> in(Optional<T> found, BlockGetter level, BlockPos pos, BlockEntityType<T> type) {
        if (found.isPresent() || !(level.getBlockEntity(pos) instanceof Host host)) return found.map(game -> game);
        return Optional.ofNullable(host.mcc$dispenser(type));
    }

    @Override
    public int getRandomSlot(RandomSource random) {
        return chosen.getAsInt();
    }

    @Override
    public ItemStack insertItem(ItemStack stack) {
        return stack.isEmpty() || added.applyAsInt(stack) >= 0 ? ItemStack.EMPTY : stack;
    }

    @Override
    public int getContainerSize() {
        return slots.getContainerSize();
    }

    @Override
    public boolean isEmpty() {
        return slots.isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return slots.getItem(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return slots.removeItem(slot, amount);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return slots.removeItemNoUpdate(slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        slots.setItem(slot, stack);
    }

    @Override
    public int getMaxStackSize() {
        return slots.getMaxStackSize();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slots.canPlaceItem(slot, stack);
    }

    @Override
    public void setChanged() {
        if (slots != null) slots.setChanged();
    }

    @Override
    public void clearContent() {
        slots.clearContent();
    }

    /** A copy: the list itself is the mod's. */
    @Override
    protected NonNullList<ItemStack> getItems() {
        NonNullList<ItemStack> items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < items.size(); i++) items.set(i, getItem(i));
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        for (int i = 0; i < items.size() && i < getContainerSize(); i++) setItem(i, items.get(i));
    }
}
