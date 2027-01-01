package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.EmptyItemHandler;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;

/**
 * Forge's private {@code BaseContainerBlockEntity.itemHandler} and {@code ChestBlockEntity.chestHandler}, and the {@code handlers} of a furnace and a
 * brewing stand for the top, the bottom and the sides: the item handler a container answered its capability with. A mod puts another one there by reflection to keep hoppers and pipes out of a container. NeoForge asks a provider registered for the
 * block instead, so what was written is kept here and answered before NeoForge's own ({@link #register}).
 */
public final class ContainerHandlers1201 {
    /** The fields of one container. */
    public static final class Fields {
        private LazyOptional<?> itemHandler, chestHandler;
        /** Forge's own {@code itemHandler} of a chest once it was read; the chest itself answers with {@code chestHandler}. */
        private LazyOptional<?> chestItemsRead;
        /** Forge's chest dropped its handler when its block state changed (a second half placed beside it). */
        private BlockState chestState;
        /** {@code handlers}, once it was read or written: a mod changes its entries, so the container answers its sides with them from then on. */
        private LazyOptional<?>[] sided;

        /** Forge's {@code invalidateCaps()} ended what stood in the fields; {@code reviveCaps()} starts with new ones. */
        public void end(List<? super LazyOptional<?>> ended) {
            for (LazyOptional<?> handle : new LazyOptional<?>[] {itemHandler, chestHandler, chestItemsRead}) if (handle != null) ended.add(handle);
            if (sided != null) for (LazyOptional<?> handle : sided) if (handle != null) ended.add(handle);
            itemHandler = chestHandler = chestItemsRead = null;
            sided = null;
        }
    }

    /** Whether any mod wrote one: until then a question costs nothing. */
    private static volatile boolean written;

    private ContainerHandlers1201() {}

    /** A read of {@code itemHandler}. */
    public static LazyOptional<?> itemHandler(BaseContainerBlockEntity container) {
        Fields fields = Caps1201.containerFields(container, true);
        if (fields.itemHandler != null) return fields.itemHandler;
        if (!(container instanceof ChestBlockEntity)) return Caps1201.containerHandle(container);
        if (fields.chestItemsRead == null) fields.chestItemsRead = LazyOptional.of(() -> Caps1201.unSidedHandler(container));
        return fields.chestItemsRead;
    }

    public static void setItemHandler(BaseContainerBlockEntity container, LazyOptional<?> handler) {
        Caps1201.containerFields(container, true).itemHandler = handler;
        changed(container);
    }

    /** A read of {@code chestHandler}: what a mod wrote, else the handle the chest gave a mod that asked for its items; null until one did. */
    public static LazyOptional<?> chestHandler(ChestBlockEntity chest) {
        LazyOptional<?> written = writtenChestHandler(chest);
        return written != null ? written : Caps1201.chestHandle(chest);
    }

    private static LazyOptional<?> writtenChestHandler(ChestBlockEntity chest) {
        Fields fields = Caps1201.containerFields(chest, false);
        if (fields == null || fields.chestHandler == null) return null;
        if (fields.chestState != chest.getBlockState()) fields.chestHandler = null;
        return fields.chestHandler;
    }

    public static void setChestHandler(ChestBlockEntity chest, LazyOptional<?> handler) {
        Fields fields = Caps1201.containerFields(chest, true);
        fields.chestHandler = handler;
        fields.chestState = chest.getBlockState();
        Caps1201.forgetChestHandle(chest);
        changed(chest);
    }

    /** A read of a furnace's or brewing stand's {@code handlers}: for the top, the bottom and the sides. */
    public static LazyOptional<?>[] sidedHandlers(BaseContainerBlockEntity container) {
        Fields fields = Caps1201.containerFields(container, true);
        if (fields.sided == null) {
            WorldlyContainer items = (WorldlyContainer) container;
            fields.sided = new LazyOptional<?>[] {LazyOptional.of(() -> new SidedInvWrapper(items, Direction.UP)),
                    LazyOptional.of(() -> new SidedInvWrapper(items, Direction.DOWN)), LazyOptional.of(() -> new SidedInvWrapper(items, Direction.NORTH))};
            changed(container);
        }
        return fields.sided;
    }

    public static void setSidedHandlers(BaseContainerBlockEntity container, LazyOptional<?>[] handlers) {
        Caps1201.containerFields(container, true).sided = handlers;
        changed(container);
    }

    /** NeoForge's capability caches keep an answer until they are told. */
    private static void changed(BlockEntity container) {
        written = true;
        if (container.getLevel() != null) container.invalidateCapabilities();
    }

    /** The handler a mod gave the container for a question from {@code side}, or null: the container answers as ever. */
    public static LazyOptional<?> given(BlockEntity container, Direction side) {
        if (!written) return null;
        if (container instanceof ChestBlockEntity chest) return writtenChestHandler(chest);
        Fields fields = Caps1201.containerFields(container, false);
        if (fields == null) return null;
        // these two answered a side with their sided handlers, and only the question without one with the field
        if (side != null && (container instanceof AbstractFurnaceBlockEntity || container instanceof BrewingStandBlockEntity)) {
            return fields.sided == null ? null : fields.sided[side == Direction.UP ? 0 : side == Direction.DOWN ? 1 : 2];
        }
        return fields.itemHandler;
    }

    /** The providers for the game's containers; registered first in line, they say nothing for a container no mod wrote to. */
    public static void register(RegisterCapabilitiesEvent event) {
        for (BlockEntityType<?> type : List.<BlockEntityType<?>>of(BlockEntityType.CHEST, BlockEntityType.TRAPPED_CHEST, BlockEntityType.BARREL, BlockEntityType.HOPPER,
                BlockEntityType.DISPENSER, BlockEntityType.DROPPER, BlockEntityType.SHULKER_BOX, BlockEntityType.FURNACE, BlockEntityType.BLAST_FURNACE,
                BlockEntityType.SMOKER, BlockEntityType.BREWING_STAND)) {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, ContainerHandlers1201::forNeoForge);
        }
    }

    /**
     * What NeoForge is told. Its next provider is asked after a null, so a written handler that is empty or has ended is told as one without slots: the
     * container offers nothing, as in Forge. (Forge's hopper then took from the container itself; NeoForge's stops at a handler without slots.)
     */
    static IItemHandler forNeoForge(BlockEntity container, Direction side) {
        LazyOptional<?> given = given(container, side);
        if (given == null) return null;
        return given.resolve().orElse(null) instanceof IItemHandler handler ? handler : EmptyItemHandler.INSTANCE;
    }
}
