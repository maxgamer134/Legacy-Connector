package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.LinkedHashSet;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryHelper;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityDispenser;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.kylebeep.legacyconnector.core.GuestDispenser;
import org.kylebeep.legacyconnector.core.flatten.ToldByTile;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacyInventory1122;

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
        return block instanceof EntityBlock && !(block instanceof net.minecraft.world.level.block.piston.MovingPistonBlock)
                && BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft");
    }

    /** A block of the game that had a tile entity in 1.12.2 too (a barrel has none), and that no mod replaced. */
    private static boolean takes(BlockState state) {
        return state.hasBlockEntity() && games(state.getBlock()) && VanillaSwap1122.swapOf(state.getBlock()) == null
                && (TileViews1122.kindOf(state.getBlock()) != null || state.getBlock() instanceof net.minecraft.world.level.block.JukeboxBlock);
    }

    /** Whether the tile entity is of a class of a mod's: neither one of 1.12.2's own nor the layer's view of another block entity. */
    private static boolean modsOwn(TileEntity tile) {
        return !tile.getClass().getName().startsWith("legacyconnector.") && !(tile instanceof TileViews1122.InventoryView) && !(tile instanceof TileViews1122.ItemsTile)
                && !(tile instanceof ModernEnergy1122.EnergyTile);
    }

    /** Whether this host stands in a block of the game. */
    public static boolean guest(BlockEntity be) {
        return be instanceof Legacy1122BlockEntity && takes(be.getBlockState());
    }

    /**
     * Puts a tile entity of a mod's class in the place of the game's block entity at {@code pos}. False: it is none, or the block takes none. As in 1.12.2 the
     * one that stood there goes with what it holds: the mod moves the contents, or they are gone.
     */
    public static boolean put(World world, LevelAccessor level, net.minecraft.core.BlockPos pos, TileEntity tile) {
        if (!modsOwn(tile)) return false;
        BlockState state = level.getBlockState(pos);
        var type = TileEntityBridge1122.type();
        if (type == null || !takes(state) || !type.isValid(state)) return false;
        if (tile instanceof ToldByTile.OfBlock says && !level.isClientSide()) {
            ToldByTile.place(level, pos, says); // a head's kind is its block today
            state = level.getBlockState(pos);
        }
        var host = new Legacy1122BlockEntity(pos.immutable(), state);
        if (level instanceof Level live) host.setLevel(live);
        tile.setWorld(world);
        host.mcc$setLegacy(tile);
        stands(level, pos, host);
        return true;
    }

    /** The host for a mod's tile entity that its generator put into a chunk of its own making, or null. */
    static BlockEntity made(net.minecraft.world.level.chunk.ChunkAccess chunk, net.minecraft.core.BlockPos pos, BlockState state, TileEntity tile) {
        var type = TileEntityBridge1122.type();
        if (type == null || !modsOwn(tile) || !takes(state) || !type.isValid(state)) return null;
        if (tile instanceof ToldByTile.OfBlock says && says.mcc$told(state) != state) {
            state = says.mcc$told(state); // a head's kind is its block today
            chunk.setBlockState(pos, state, false);
        }
        var host = new Legacy1122BlockEntity(pos, state);
        host.mcc$setLegacy(tile);
        return host;
    }

    private static void stands(LevelAccessor level, net.minecraft.core.BlockPos pos, BlockEntity be) {
        if (level instanceof Level live) live.setBlockEntity(be);
        else level.getChunk(pos).setBlockEntity(be);
    }

    /**
     * A mod takes its tile entity out of the game's block by setting one of the game's own class: the game's block entity stands there again, for
     * {@code tile} to be written into. Null when this is something else.
     */
    public static BlockEntity back(LevelAccessor level, net.minecraft.core.BlockPos pos, Legacy1122BlockEntity host, TileEntity tile) {
        if (!guest(host) || TileViews1122.kindOf(host.getBlockState().getBlock()) != tile.getClass()) return null;
        BlockEntity game = ((EntityBlock) host.getBlockState().getBlock()).newBlockEntity(pos.immutable(), host.getBlockState());
        if (game == null) return null;
        stands(level, pos, game);
        if (!host.isRemoved()) host.setRemoved();
        return game;
    }

    /** A head in the game's block was told another kind: that is another block today, which the same tile entity goes on in. */
    public static void told(TileEntity tile) {
        if (!(tile.mcc$host instanceof Legacy1122BlockEntity host) || !(tile instanceof ToldByTile.OfBlock says) || host.isRemoved()) return;
        Level level = host.getLevel();
        if (level == null || level.isClientSide || host.mcc$legacyIfPresent() != tile || !guest(host)) return;
        BlockState now = level.getBlockState(host.getBlockPos());
        if (says.mcc$told(now) != now) put(WorldBridge1122.wrap(level), level, host.getBlockPos(), tile);
    }

    /**
     * What a client is told of: its block has the game's block entity, which knows only data of its own. A head's owner, the text of a sign: the game's with
     * what the mod's tile entity holds; the host itself where the game sends nothing.
     */
    public static BlockEntity shown(BlockEntity be) {
        if (!guest(be) || be.getLevel() == null) return be;
        try {
            TileEntity tile = ((Legacy1122BlockEntity) be).legacy();
            EntityBlock block = (EntityBlock) be.getBlockState().getBlock();
            BlockEntity told = block.newBlockEntity(be.getBlockPos(), be.getBlockState());
            if (tile == null || told == null) return be;
            told.setLevel(be.getLevel()); // it makes its packet with the level's registries
            if (told.getUpdatePacket() == null) return be;
            BlockEntity game = block.newBlockEntity(be.getBlockPos(), be.getBlockState()); // in no level while it is written: a head would go into the world
            TileEntity view = TileViews1122.create(game);
            if (view == null || !view.getClass().isInstance(tile)) return be;
            view.readFromNBT(tile.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()));
            game.setLevel(be.getLevel());
            return game;
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").debug("What the block at {} holds is not shown", be.getBlockPos(), e);
            return be;
        }
    }

    /** The mod's dispenser in the game's dispenser or dropper, for the game's block to dispense from; null when the tile entity is none. */
    public static net.minecraft.world.level.block.entity.DispenserBlockEntity dispenser(Legacy1122BlockEntity host,
            BlockEntityType<? extends net.minecraft.world.level.block.entity.DispenserBlockEntity> type) {
        if (!guest(host) || !(host.legacy() instanceof TileEntityDispenser tile)) return null;
        return new GuestDispenser(type, host.getBlockPos(), host.getBlockState(), host.getLevel(), LegacyInventory1122.of(tile), tile::getDispenseSlot,
                stack -> tile.addItemStack(Stacks1122.fromModern(stack)));
    }

    /** The mod's tile entity in this block of the game, or null. */
    public static TileEntity in(BlockState state, BlockGetter level, net.minecraft.core.BlockPos pos) {
        return state.hasBlockEntity() && level.getBlockEntity(pos) instanceof Legacy1122BlockEntity host && games(state.getBlock())
                && VanillaSwap1122.swapOf(state.getBlock()) == null ? host.legacy() : null;
    }

    /**
     * The block's click: 1.12.2's blocks showed the tile entity to the player when it was of the block's class. False: nothing of a mod's is opened here, and
     * the click goes on (a mod's sign or head uses none).
     */
    public static boolean opened(BlockState state, Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.entity.player.Player player) {
        TileEntity tile = in(state, level, pos);
        boolean chest = state.getBlock() instanceof ChestBlock;
        if (tile == null && !(chest && guestBeside(state, level, pos))) return false;
        var kind = TileViews1122.kindOf(state.getBlock());
        if (kind == null || tile != null && !kind.isInstance(tile)) return false;
        var legacy = EventBridge1122.player(player);
        if (legacy == null) return false;
        if (chest) {
            IInventory shown = chest(state, level, pos);
            if (shown != null) legacy.displayGUIChest(shown); // a cat sits on it: the click is used all the same
        } else if (tile instanceof IInventory inventory) {
            legacy.displayGUIChest(inventory);
        } else if (tile instanceof legacyconnector.v1_12_2.net.minecraft.world.IInteractionObject table) {
            legacy.displayGui(table); // the enchantment table
        } else {
            return false;
        }
        return true;
    }

    private static boolean guestBeside(BlockState state, Level level, net.minecraft.core.BlockPos pos) {
        if (!(state.getBlock() instanceof ChestBlock) || !state.hasProperty(ChestBlock.TYPE) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return false;
        var beside = pos.relative(ChestBlock.getConnectedDirection(state));
        return in(level.getBlockState(beside), level, beside) != null;
    }

    /** {@code BlockChest.getLockableContainer}: both halves of a double chest, null for one that cannot be opened. */
    private static IInventory chest(BlockState state, Level level, net.minecraft.core.BlockPos pos) {
        var legacy = StatesBridge1122.toLegacy(state);
        return legacy != null && legacy.getBlock() instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockChest block
                ? block.getLockableContainer(WorldBridge1122.wrap(level), BlockPos.mcc$of(pos)) : null;
    }

    /** The block goes: its class spilled the contents. */
    public static void broken(Level level, net.minecraft.core.BlockPos pos, TileEntity tile) {
        if (tile instanceof IInventory inventory) InventoryHelper.dropInventoryItems(WorldBridge1122.wrap(level), BlockPos.mcc$of(pos), inventory);
        if (level.getBlockEntity(pos) instanceof Legacy1122BlockEntity host) host.mcc$dropKept();
    }

    /** What a comparator reads, -1 for a block without a guest. */
    public static int signal(BlockState state, Level level, net.minecraft.core.BlockPos pos) {
        TileEntity tile = in(state, level, pos);
        if (tile == null) return guestBeside(state, level, pos) ? Container.calcRedstoneFromInventory(chest(state, level, pos)) : -1;
        if (!(tile instanceof IInventory inventory)) return 0;
        return Container.calcRedstoneFromInventory(state.getBlock() instanceof ChestBlock ? chest(state, level, pos) : inventory);
    }
}
