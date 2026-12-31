package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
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

/**
 * Forge's private {@code BaseContainerBlockEntity.itemHandler} and {@code ChestBlockEntity.chestHandler}: the item handler a container answered its
 * capability with. A mod puts another one there by reflection to keep hoppers and pipes out of a container. NeoForge asks a provider registered for the
 * block instead, so what was written is kept here and answered before NeoForge's own ({@link #register}).
 */
public final class ContainerHandlers1201 {
    /** The two fields of one container. */
    public static final class Fields {
        private LazyOptional<?> itemHandler, chestHandler;
        /** Forge's own {@code itemHandler} of a chest once it was read; the chest itself answers with {@code chestHandler}. */
        private LazyOptional<?> chestItemsRead;
        /** Forge's chest dropped its handler when its block state changed (a second half placed beside it). */
        private BlockState chestState;

        /** Forge's {@code invalidateCaps()} ended what stood in both fields; {@code reviveCaps()} starts with new ones. */
        public void end(List<? super LazyOptional<?>> ended) {
            for (LazyOptional<?> handle : new LazyOptional<?>[] {itemHandler, chestHandler, chestItemsRead}) if (handle != null) ended.add(handle);
            itemHandler = chestHandler = chestItemsRead = null;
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

    /** A read of {@code chestHandler}: null until something asked the chest for its handler; the layer keeps none, NeoForge makes one for each question. */
    public static LazyOptional<?> chestHandler(ChestBlockEntity chest) {
        Fields fields = Caps1201.containerFields(chest, false);
        if (fields == null || fields.chestHandler == null) return null;
        if (fields.chestState != chest.getBlockState()) fields.chestHandler = null;
        return fields.chestHandler;
    }

    public static void setChestHandler(ChestBlockEntity chest, LazyOptional<?> handler) {
        Fields fields = Caps1201.containerFields(chest, true);
        fields.chestHandler = handler;
        fields.chestState = chest.getBlockState();
        changed(chest);
    }

    /** NeoForge's capability caches keep an answer until they are told. */
    private static void changed(BlockEntity container) {
        written = true;
        if (container.getLevel() != null) container.invalidateCapabilities();
    }

    /** The handler a mod gave the container for a question from {@code side}, or null: the container answers as ever. */
    public static LazyOptional<?> given(BlockEntity container, Direction side) {
        if (!written) return null;
        if (container instanceof ChestBlockEntity chest) return chestHandler(chest);
        // these two answered a side with their sided handlers, and only the question without one with the field
        if (side != null && (container instanceof AbstractFurnaceBlockEntity || container instanceof BrewingStandBlockEntity)) return null;
        Fields fields = Caps1201.containerFields(container, false);
        return fields == null ? null : fields.itemHandler;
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
