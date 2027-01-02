package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.LinkedHashSet;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryHelper;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;

/**
 * A mod's tile entity on a block of the game: its own furnace in the game's furnace block, its own hopper in the game's hopper. 1.12.2's
 * {@code Chunk.addTileEntity} took any tile entity for a block that has one, ticked it and saved it under its own id. The game's block entity makes room for
 * the host of legacy tile entities then, and what the game's block does with its own (opens it, spills it, reads its signal) is done here as 1.12.2's block
 * classes did. A client keeps the game's own, as a 1.12.2 client did: only the block travels.
 */
public final class GuestTiles1122 {
    private GuestTiles1122() {}

    /** The host may stand in every block of the game that has a block entity. */
    static void letIn(BlockEntityType<Legacy1122BlockEntity> type) {
        Set<Block> blocks = new LinkedHashSet<>(type.getValidBlocks());
        for (Block block : BuiltInRegistries.BLOCK) if (games(block)) blocks.add(block);
        try {
            var field = BlockEntityType.class.getDeclaredField("validBlocks");
            field.setAccessible(true);
            field.set(type, Set.copyOf(blocks));
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").warn("Mods' tile entities cannot stand in the game's blocks", e);
        }
    }

    private static boolean games(Block block) {
        return block instanceof EntityBlock && BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft");
    }

    /** Puts a tile entity of a mod's class in the place of the game's block entity at {@code pos}. False: it is none, or the block takes none. */
    public static boolean put(World world, LevelAccessor level, net.minecraft.core.BlockPos pos, TileEntity tile) {
        if (tile.getClass().getName().startsWith("legacyconnector.v1_12_2.net.minecraft.") || tile instanceof AnsweredTile1122) return false;
        BlockState state = level.getBlockState(pos);
        var type = TileEntityBridge1122.type();
        if (type == null || !state.hasBlockEntity() || !games(state.getBlock()) || !type.isValid(state)) return false;
        var host = new Legacy1122BlockEntity(pos.immutable(), state);
        if (level instanceof Level live) host.setLevel(live);
        tile.setWorld(world);
        host.mcc$setLegacy(tile);
        if (level instanceof Level live) live.setBlockEntity(host);
        else level.getChunk(pos).setBlockEntity(host);
        return true;
    }

    /** The mod's tile entity in this block of the game, or null. */
    public static TileEntity in(BlockState state, BlockGetter level, net.minecraft.core.BlockPos pos) {
        return state.hasBlockEntity() && level.getBlockEntity(pos) instanceof Legacy1122BlockEntity host && games(state.getBlock())
                && VanillaSwap1122.swapOf(state.getBlock()) == null ? host.legacy() : null;
    }

    /** The block's click: 1.12.2's blocks with an inventory showed the tile entity to the player when it was of the block's class. */
    public static void opened(BlockState state, TileEntity tile, net.minecraft.world.entity.player.Player player) {
        var kind = TileViews1122.kindOf(state.getBlock());
        if (kind == null || !kind.isInstance(tile) || !(tile instanceof IInventory inventory)) return;
        var legacy = EventBridge1122.player(player);
        if (legacy != null) legacy.displayGUIChest(inventory);
    }

    /** The block goes: its class spilled the contents. */
    public static void broken(Level level, net.minecraft.core.BlockPos pos, TileEntity tile) {
        if (tile instanceof IInventory inventory) InventoryHelper.dropInventoryItems(WorldBridge1122.wrap(level), BlockPos.mcc$of(pos), inventory);
    }

    public static int signal(TileEntity tile) {
        return tile instanceof IInventory inventory ? Container.calcRedstoneFromInventory(inventory) : 0;
    }
}
