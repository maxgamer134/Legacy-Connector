package org.kylebeep.legacyconnector.core;

import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710;

/**
 * When a block placed from an item hears {@code onBlockAdded}. While an item is used the server records the block changes; NeoForge leaves {@code onPlace} out
 * of the write then and calls it for every recorded block after the use, so after {@code onBlockPlacedBy} and after whatever the item did to the tile entity: a
 * block that takes a default direction in {@code onBlockAdded} turned away from the player's.
 * <p>
 * Forge, read from its classes and patches: the chunk's own write called it in 1.7.10 for every block, from 1.8.9 to 1.12.2 for a block with a tile entity;
 * the call after the use ({@code ForgeHooks.onPlaceItemIntoWorld}) left out the blocks with a tile entity in all of them. Before 1.7 nothing was recorded, and
 * the write's call was the only one.
 */
public final class PlacedAdds {
    private PlacedAdds() {}

    /** Whether the chunk's write calls the block's {@code onBlockAdded} although block changes are being recorded. */
    public static boolean inWrite(BlockState state) {
        var block = state.getBlock();
        if (block instanceof LegacyBlockAdapter host) return host.mcc$core() != null;
        if (block instanceof Legacy1122Block) return hasTile(state);
        var old = VanillaSwap1710.swapOf(block, state);
        if (old != null) return old.added;
        var swap = VanillaSwap1122.swapOf(block);
        return swap != null && swap.added && hasTile(state);
    }

    /** Whether the call after the use is due as well. */
    public static boolean afterUse(BlockState state) {
        return !inWrite(state) || !hasTile(state) && !CapturedUse.beforeCapture(LegacyCallers.writtenFor(legacy(state).getClass()));
    }

    /** The mod's block behind a state {@link #inWrite} knows. */
    private static Object legacy(BlockState state) {
        var block = state.getBlock();
        if (block instanceof LegacyBlockAdapter host) return host.legacy();
        if (block instanceof Legacy1122Block host) return host.legacy();
        var old = VanillaSwap1710.swapOf(block, state);
        return old != null ? old.replacement : VanillaSwap1122.swapOf(block).replacement;
    }

    private static boolean hasTile(BlockState state) {
        Object legacy = legacy(state);
        try {
            return legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.Block old ? old.hasTileEntity(BlockBridge.legacyMeta(state))
                    : ((legacyconnector.v1_12_2.net.minecraft.block.Block) legacy).hasTileEntity(StatesBridge1122.toLegacy(state));
        } catch (RuntimeException | LinkageError e) {
            return state.hasBlockEntity();
        }
    }
}
