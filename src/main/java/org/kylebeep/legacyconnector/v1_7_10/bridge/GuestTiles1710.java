package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.block.BlockHopper;
import legacyconnector.v1_7_10.net.minecraft.block.BlockJukebox;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryLargeChest;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBeacon;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDispenser;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityEnchantmentTable;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityHopper;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.kylebeep.legacyconnector.core.GuestDispenser;
import org.kylebeep.legacyconnector.core.LateWrites;
import org.kylebeep.legacyconnector.core.ReadyChunks;
import org.kylebeep.legacyconnector.core.SwappedTiles;
import org.kylebeep.legacyconnector.core.flatten.ToldByTile;
import org.kylebeep.legacyconnector.core.worldgen.KeptLand;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.gui.LegacyInventoryContainer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A mod's tile entity on a block of the game: its own furnace in the game's furnace block, its own head in the game's skull. 1.7.10's
 * {@code Chunk.func_150812_a} took any tile entity for a block that has one, ticked it and saved it under its own id. The game's block entity makes room for
 * the host of legacy tile entities then, and what the game's block does with its own (opens it, spills it, reads its signal) is done here as 1.7.10's block
 * classes did. A client keeps the game's own, as a 1.7.10 client did.
 */
public final class GuestTiles1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TileEntities");

    private GuestTiles1710() {}

    /** The game's blocks that have a block entity: the host may stand in each. */
    static java.util.stream.Stream<Block> blocks() {
        return BuiltInRegistries.BLOCK.stream().filter(GuestTiles1710::games);
    }

    private static boolean games(Block block) {
        return block instanceof EntityBlock && !(block instanceof net.minecraft.world.level.block.piston.MovingPistonBlock)
                && BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft");
    }

    /** A block of the game that has a tile entity in 1.7.10 too (a bed has none), and that no mod replaced. */
    private static boolean takes(BlockState state) {
        if (!state.hasBlockEntity() || SwappedTiles.in(state.getBlock()) != null || !games(state.getBlock())) return false;
        var legacy = BlockBridge.rawLegacyBlock(state);
        return legacy != null && legacy.hasTileEntity(BlockBridge.legacyMeta(state));
    }

    /** Whether the tile entity is of a class of a mod's: neither one of 1.7.10's own nor the layer's view of another block entity. */
    static boolean modsOwn(TileEntity tile) {
        return tile != null && !tile.getClass().getName().startsWith("legacyconnector.") && !(tile instanceof VanillaInventoryTile) && !(tile instanceof ModernCapabilityTile);
    }

    /** Whether this host stands in a block of the game. */
    public static boolean guest(BlockEntity be) {
        return be instanceof LegacyBlockEntity && !(be.getBlockState().getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyEntityHost)
                && takes(be.getBlockState());
    }

    /** The mod's tile entity in this block of the game, or null. */
    public static TileEntity in(BlockState state, BlockGetter level, BlockPos pos) {
        return state.hasBlockEntity() && level.getBlockEntity(pos) instanceof LegacyBlockEntity host && guest(host) ? host.legacy() : null;
    }

    /** The class 1.7.10 had for the tile entity of this block. */
    private static Class<?> kind(BlockState state) {
        TileEntity own = TileEntityBridge.detached(state, BlockPos.ZERO);
        return own == null ? TileEntity.class : own.getClass();
    }

    /** Puts a tile entity of a mod's class in the place of the game's block entity at {@code pos}. False: it is none, or the block takes none. */
    public static boolean put(World world, BlockPos pos, TileEntity tile) {
        LevelAccessor level = world.mcc$level();
        if (level == null || !modsOwn(tile)) return false;
        BlockState state = KeptLand.at(level, pos).getBlockState(pos);
        if (!takes(state) || TileEntityBridge.type() == null || !TileEntityBridge.type().isValid(state)) return false;
        if (tile instanceof ToldByTile.OfBlock says && !(level instanceof Level client && client.isClientSide)) {
            ToldByTile.place(level, pos, says); // a head's kind is its block today
            state = KeptLand.at(level, pos).getBlockState(pos);
        }
        TileEntity before = TileEntityBridge.legacyAt(world, pos);
        if (before == tile) return true;
        var host = new LegacyBlockEntity(pos.immutable(), state);
        if (!stands(level, pos, host)) return false;
        host.replaceLegacy(tile);
        if (tile.worldObj == null) tile.worldObj = world; // in a chunk that is generated
        if (before != null && !before.isInvalid()) before.invalidate();
        if (level instanceof Level live && !live.isClientSide) keep(before, tile, kind(state));
        return true;
    }

    private static boolean stands(LevelAccessor level, BlockPos pos, BlockEntity be) {
        if (level instanceof ServerLevel server && LateWrites.known(server, pos)) { // a late generator in a chunk that is only read yet
            var chunk = ReadyChunks.told(server, pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) return false;
            chunk.setBlockEntity(be);
        } else if (level instanceof Level live) {
            live.setBlockEntity(be);
        } else {
            level.getChunk(pos).setBlockEntity(be);
        }
        return true;
    }

    /**
     * Not what 1.7.10 did, on purpose: there the contents of the tile entity that was replaced were gone unless the mod moved them. Worlds saved while the
     * mod's tile entity was dropped here have the player's items in the game's own one, so they go over into a new one of the same kind and size that is all
     * empty. A mod that moves them itself writes them into the same slots again.
     */
    private static void keep(TileEntity before, TileEntity now, Class<?> kind) {
        if (!(before instanceof IInventory from) || !(now instanceof IInventory to) || !kind.isInstance(before) || !kind.isInstance(now)) return;
        try {
            int size = from.getSizeInventory();
            if (to.getSizeInventory() != size) return;
            for (int i = 0; i < size; i++) if (to.getStackInSlot(i) != null) return;
            for (int i = 0; i < size; i++) {
                ItemStack stack = from.getStackInSlot(i);
                if (stack != null) to.setInventorySlotContents(i, stack.copy());
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The contents of {} did not go over into {}", before.getClass().getName(), now.getClass().getName(), e);
        }
    }

    /**
     * A mod takes its tile entity out of the game's block by setting one of the game's own class: the game's block entity stands there again, for
     * {@code tile} to be written into. Null when this is something else.
     */
    static BlockEntity back(World world, BlockPos pos, LegacyBlockEntity host, TileEntity tile) {
        if (tile == null || modsOwn(tile) || !guest(host) || kind(host.getBlockState()) != tile.getClass()) return null;
        TileEntity before = host.mcc$legacyIfPresent();
        BlockEntity game = ((EntityBlock) host.getBlockState().getBlock()).newBlockEntity(pos.immutable(), host.getBlockState());
        if (game == null || !stands(world.mcc$level(), pos, game)) return null;
        if (!host.isRemoved()) host.setRemoved();
        keep(before, tile, tile.getClass());
        return game;
    }

    /** A head in the game's block was told another kind: that is another block today, which the same tile entity goes on in. */
    public static void told(TileEntity tile) {
        if (!(tile.mcc$host instanceof LegacyBlockEntity host) || !(tile instanceof ToldByTile.OfBlock says) || host.isRemoved()) return;
        Level level = host.getLevel();
        if (level == null || level.isClientSide || host.mcc$legacyIfPresent() != tile || !guest(host)) return;
        BlockState now = level.getBlockState(host.getBlockPos());
        if (says.mcc$told(now) != now) put(World.mcc$wrap(level), host.getBlockPos(), tile);
    }

    /** The tile entity the host reads data of an unknown id into: the mod is gone, and its furnace is one of the game's again with what was in it. */
    public static TileEntity without(LegacyBlockEntity host) {
        if (!guest(host)) return null;
        BlockState state = host.getBlockState();
        return TileEntityBridge.ownTile(BlockBridge.rawLegacyBlock(state), BlockBridge.legacyMeta(state), host.getBlockPos());
    }

    /**
     * What a client is told of: its block has the game's block entity, which knows only data of its own. A head's owner, the text of a sign: the game's with
     * what the mod's tile entity holds; the host itself where the game sends nothing.
     */
    public static BlockEntity shown(BlockEntity be) {
        if (!guest(be)) return be;
        try {
            TileEntity tile = ((LegacyBlockEntity) be).legacy();
            EntityBlock block = (EntityBlock) be.getBlockState().getBlock();
            BlockEntity told = block.newBlockEntity(be.getBlockPos(), be.getBlockState());
            if (tile == null || told == null || be.getLevel() == null) return be;
            told.setLevel(be.getLevel()); // it makes its packet with the level's registries
            if (told.getUpdatePacket() == null) return be;
            BlockEntity game = block.newBlockEntity(be.getBlockPos(), be.getBlockState()); // in no level while it is written: a head would go into the world
            TileEntity view = TileEntityBridge.viewOf(game);
            if (view == null || !view.getClass().isInstance(tile)) return be;
            var tag = new NBTTagCompound();
            tile.writeToNBT(tag);
            view.readFromNBT(tag);
            if (view instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign sign) sign.mcc$flush();
            game.setLevel(be.getLevel());
            return game;
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("What the block at {} holds is not shown", be.getBlockPos(), e);
            return be;
        }
    }

    /** The mod's dispenser in the game's dispenser or dropper, for the game's block to dispense from; null when the tile entity is none. */
    public static DispenserBlockEntity dispenser(LegacyBlockEntity host, BlockEntityType<? extends DispenserBlockEntity> type) {
        if (!guest(host) || !(host.legacy() instanceof TileEntityDispenser tile)) return null;
        return new GuestDispenser(type, host.getBlockPos(), host.getBlockState(), host.getLevel(), LegacyInventoryContainer.of(tile), tile::func_146017_i,
                stack -> tile.func_146019_a(ItemStack.mcc$wrap(stack)));
    }

    /** The block's click: 1.7.10's blocks showed the tile entity when it was of their class. False: nothing of a mod's is opened here. */
    public static boolean opened(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player by) {
        TileEntity tile = in(state, level, pos);
        if (tile == null && !guestBeside(state, level, pos)) return false;
        if (!(EntityBridge.wrap(by) instanceof EntityPlayer player)) return false;
        if (state.getBlock() instanceof ChestBlock) {
            IInventory chest = chest(state, level, pos);
            if (chest != null) player.displayGUIChest(chest);
        } else if (!kind(state).isInstance(tile)) {
            return false;
        } else if (tile instanceof TileEntityFurnace furnace) {
            player.func_146101_a(furnace);
        } else if (tile instanceof TileEntityBrewingStand stand) {
            player.func_146098_a(stand);
        } else if (tile instanceof TileEntityDispenser dispenser) {
            player.func_146102_a(dispenser);
        } else if (tile instanceof TileEntityHopper hopper) {
            player.func_146093_a(hopper);
        } else if (tile instanceof TileEntityBeacon beacon) {
            player.func_146104_a(beacon);
        } else if (tile instanceof TileEntityEnchantmentTable table) {
            player.displayGUIEnchantment(pos.getX(), pos.getY(), pos.getZ(), table.func_145921_b() ? table.func_145919_a() : null);
        } else {
            return false;
        }
        return true;
    }

    private static BlockPos half(BlockState chest, BlockPos pos) {
        return pos.relative(ChestBlock.getConnectedDirection(chest));
    }

    /** Whether the other half of this double chest holds a mod's tile entity. */
    private static boolean guestBeside(BlockState state, Level level, BlockPos pos) {
        return state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                && in(level.getBlockState(half(state, pos)), level, half(state, pos)) != null;
    }

    /** {@code BlockChest.func_149951_m}: both halves of a double chest, null for one that cannot be opened. */
    private static IInventory chest(BlockState state, Level level, BlockPos pos) {
        World world = World.mcc$wrap(level);
        if (ChestBlock.isChestBlockedAt(level, pos) || !(TileEntityBridge.legacyAt(world, pos) instanceof TileEntityChest own)) return null;
        ChestType type = state.hasProperty(ChestBlock.TYPE) ? state.getValue(ChestBlock.TYPE) : ChestType.SINGLE;
        if (type == ChestType.SINGLE) return own;
        BlockPos beside = half(state, pos);
        if (ChestBlock.isChestBlockedAt(level, beside)) return null;
        if (!(TileEntityBridge.legacyAt(world, beside) instanceof TileEntityChest other)) return own;
        return type == ChestType.RIGHT ? new InventoryLargeChest("container.chestDouble", own, other) : new InventoryLargeChest("container.chestDouble", other, own);
    }

    /** The block goes: its class spilled the contents (a beacon kept its payment to itself). */
    public static void broken(BlockState state, Level level, BlockPos pos, TileEntity tile) {
        if (tile instanceof IInventory inventory && !(tile instanceof TileEntityBeacon)) {
            BlockHopper.mcc$spill(World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(), inventory, new java.util.Random());
            level.updateNeighbourForOutputSignal(pos, state.getBlock());
        } else if (tile instanceof BlockJukebox.TileEntityJukebox jukebox && jukebox.func_145856_a() != null) {
            Block.popResource(level, pos, ItemStack.mcc$toModern(jukebox.func_145856_a()));
        }
        if (level.getBlockEntity(pos) instanceof LegacyBlockEntity host) host.mcc$dropKept();
    }

    /** What a comparator reads, -1 for what 1.7.10 did not ask the contents for. */
    public static int signal(BlockState state, Level level, BlockPos pos) {
        TileEntity tile = in(state, level, pos);
        if (tile == null && guestBeside(state, level, pos)) return Container.calcRedstoneFromInventory(chest(state, level, pos));
        if (!(tile instanceof IInventory inventory) || tile instanceof TileEntityBeacon) return -1;
        return Container.calcRedstoneFromInventory(state.getBlock() instanceof ChestBlock ? chest(state, level, pos) : inventory);
    }
}
