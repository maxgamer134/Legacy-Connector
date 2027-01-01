package legacyconnector.v1_12_2.net.minecraftforge.common.util;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

/**
 * A block (state and tile entity data) as it was before a change, which {@link #restore} puts back. Snapshots of the modern game
 * (placement events) wrap the modern snapshot; ones mods make read the block now.
 */
public class BlockSnapshot {
    private final BlockPos pos;
    private final int dimId;
    private IBlockState replacedBlock;
    private int flag;
    private final NBTTagCompound nbt;
    private World world;
    private final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation registryName;
    private final int meta;
    /** The modern snapshot this one stands for, when there is one. */
    public net.neoforged.neoforge.common.util.BlockSnapshot mcc$modern;
    /** The whole data of the modern block entity, of which {@link #nbt} may be a part ({@link #mcc$ownData}). */
    private net.minecraft.nbt.CompoundTag mcc$full;
    /** The state {@link #mcc$modern} holds; a mod that sets another one gets that one restored. */
    private IBlockState mcc$madeOf;

    public BlockSnapshot(World world, BlockPos pos, IBlockState state) {
        this(world, pos, state, 3);
    }

    public BlockSnapshot(World world, BlockPos pos, IBlockState state, NBTTagCompound nbt) {
        this(world, pos, state, nbt, 3);
    }

    public BlockSnapshot(World world, BlockPos pos, IBlockState state, int flag) {
        this(world, pos, state, flag, mcc$tileData(world, pos));
    }

    private BlockSnapshot(World world, BlockPos pos, IBlockState state, int flag, net.minecraft.nbt.CompoundTag full) {
        this(world, pos, state, full == null ? null : mcc$ownData(full), flag);
        mcc$full = full;
    }

    /** What 1.12.2 held as the tile entity's data: the layer keeps that of a mod's under a key of its host's. */
    private static NBTTagCompound mcc$ownData(net.minecraft.nbt.CompoundTag full) {
        return new NBTTagCompound(full.contains("legacy", net.minecraft.nbt.Tag.TAG_COMPOUND) ? full.getCompound("legacy") : full);
    }

    private BlockSnapshot(World world, BlockPos pos, IBlockState state, NBTTagCompound nbt, int flag) {
        this.world = world;
        this.pos = pos.toImmutable();
        this.replacedBlock = state;
        this.nbt = nbt;
        this.flag = flag;
        var provider = world == null ? null : World.mcc$get$provider(world);
        this.dimId = provider == null ? 0 : provider.getDimension();
        var block = state == null ? null : state.getBlock();
        this.registryName = block == null ? null : block.getRegistryName();
        this.meta = block == null ? 0 : block.getMetaFromState(state);
    }

    /** A block by its name and metadata, in a dimension that need not be loaded: the world and the state are looked up when asked for. */
    public BlockSnapshot(int dimension, BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation registryName, int meta, int flag, NBTTagCompound nbt) {
        this.dimId = dimension;
        this.pos = pos.toImmutable();
        this.registryName = registryName;
        this.meta = meta;
        this.flag = flag;
        this.nbt = nbt;
    }

    public BlockSnapshot(int dimension, BlockPos pos, String modId, String blockName, int meta, int flag, NBTTagCompound nbt) {
        this(dimension, pos, new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(modId, blockName), meta, flag, nbt);
    }

    /** The legacy view of a modern snapshot. */
    public static BlockSnapshot mcc$of(net.neoforged.neoforge.common.util.BlockSnapshot modern) {
        if (modern == null) return null;
        World world = modern.getLevel() instanceof net.minecraft.world.level.Level l ? org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(l) : null;
        BlockSnapshot out = new BlockSnapshot(world, BlockPos.mcc$of(modern.getPos()), StatesBridge1122.toLegacy(modern.getState()), modern.getFlags(), modern.getTag());
        out.mcc$modern = modern;
        out.mcc$madeOf = out.replacedBlock;
        return out;
    }

    private static net.minecraft.nbt.CompoundTag mcc$tileData(World world, BlockPos pos) {
        var level = world == null ? null : world.mcc$access();
        if (level == null) return null;
        var be = level.getBlockEntity(pos.mcc$modern());
        return be == null ? null : be.saveWithFullMetadata(level.registryAccess());
    }

    public static BlockSnapshot getBlockSnapshot(World world, BlockPos pos) {
        return new BlockSnapshot(world, pos, world.getBlockState(pos));
    }

    public static BlockSnapshot getBlockSnapshot(World world, BlockPos pos, int flag) {
        return new BlockSnapshot(world, pos, world.getBlockState(pos), flag);
    }

    /** A snapshot saved with {@link #writeToNBT}, in the dimension it names. */
    public static BlockSnapshot readFromNBT(NBTTagCompound tag) {
        return new BlockSnapshot(tag.getInteger("dimension"), new BlockPos(tag.getInteger("posX"), tag.getInteger("posY"), tag.getInteger("posZ")),
                new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(tag.getString("blockMod"), tag.getString("blockName")), tag.getInteger("metadata"),
                tag.getInteger("flag"), tag.getBoolean("hasTE") ? tag.getCompoundTag("tileEntity") : null);
    }

    public void writeToNBT(NBTTagCompound compound) {
        compound.setString("blockMod", registryName == null ? "minecraft" : registryName.getNamespace());
        compound.setString("blockName", registryName == null ? "air" : registryName.getPath());
        compound.setInteger("posX", pos.getX());
        compound.setInteger("posY", pos.getY());
        compound.setInteger("posZ", pos.getZ());
        compound.setInteger("flag", flag);
        compound.setInteger("dimension", dimId);
        compound.setInteger("metadata", meta);
        compound.setBoolean("hasTE", nbt != null);
        if (nbt != null) compound.setTag("tileEntity", nbt);
    }

    /** The name of the block the snapshot was made of ({@link #setReplacedBlock} leaves it). */
    public legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getRegistryName() {
        return registryName;
    }

    public int getMeta() {
        return meta;
    }

    public void setWorld(World world) {
        this.world = world;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        BlockSnapshot other = (BlockSnapshot) obj;
        return meta == other.meta && dimId == other.dimId && pos.equals(other.pos) && java.util.Objects.equals(registryName, other.registryName)
                && java.util.Objects.equals(nbt, other.nbt);
    }

    @Override
    public int hashCode() {
        int hash = 7;
        hash = 73 * hash + meta;
        hash = 73 * hash + dimId;
        hash = 73 * hash + pos.hashCode();
        hash = 73 * hash + java.util.Objects.hashCode(registryName);
        return 73 * hash + java.util.Objects.hashCode(nbt);
    }

    public World getWorld() {
        if (world == null) world = legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.getWorld(dimId);
        return world;
    }

    public BlockPos getPos() {
        return pos;
    }

    public IBlockState getReplacedBlock() {
        if (replacedBlock == null) {
            var block = registryName == null ? null : legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockFromName(registryName.toString());
            // a block that is gone is air, as the registry's default was
            if (block == null) block = legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR;
            replacedBlock = block.getStateFromMeta(meta);
        }
        return replacedBlock;
    }

    public void setReplacedBlock(IBlockState state) {
        this.replacedBlock = state;
    }

    public IBlockState getCurrentBlock() {
        return getWorld() == null ? null : getWorld().getBlockState(pos);
    }

    public int getFlag() {
        return flag;
    }

    public void setFlag(int flag) {
        this.flag = flag;
    }

    public NBTTagCompound getNbt() {
        return nbt;
    }

    public int getDimId() {
        return dimId;
    }

    /** A new tile entity made of the saved data, null when the block had none (never the one standing there now). */
    public legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity getTileEntity() {
        return nbt == null ? null : legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity.create(getWorld(), nbt);
    }

    public boolean restore() {
        return restore(false);
    }

    public boolean restore(boolean force) {
        return restore(force, true);
    }

    public boolean restore(boolean force, boolean notifyNeighbors) {
        return restoreToLocation(getWorld(), pos, force, notifyNeighbors);
    }

    /**
     * Puts the snapshot's block and tile entity data back. Without {@code force} only when the same block with the same metadata still stands at
     * the snapshot's own position (its data alone is restored), else nothing happens and the answer is false.
     */
    public boolean restoreToLocation(World world, BlockPos pos, boolean force, boolean notifyNeighbors) {
        var level = world == null ? null : world.mcc$access(); // the region while a chunk generates
        IBlockState replaced = getReplacedBlock();
        if (level == null || replaced == null) return false;
        if (!force) {
            IBlockState current = getWorld() == null ? world.getBlockState(this.pos) : getCurrentBlock();
            if (current.getBlock() != replaced.getBlock()
                    || current.getBlock().getMetaFromState(current) != replaced.getBlock().getMetaFromState(replaced)) return false;
        }
        var target = pos.mcc$modern();
        int flags = notifyNeighbors ? 3 : 2;
        // (the modern snapshot's own restore gives up when the state stands already: the tile entity's data would stay away)
        var modernState = mcc$modern != null && mcc$madeOf == replaced ? mcc$modern.getState() : StatesBridge1122.toModern(replaced);
        if (modernState == null) return false;
        if (!level.setBlock(target, modernState, flags) && level.getBlockState(target) != modernState) return false;
        if (nbt != null) {
            var be = level.getBlockEntity(target);
            if (be != null) {
                var tag = nbt.mcc$modern().copy();
                if (be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity) {
                    var host = mcc$full == null ? new net.minecraft.nbt.CompoundTag() : mcc$full.copy();
                    host.put("legacy", tag);
                    // the snapshot's data was written by this session; the saved whole says it itself
                    if (!host.contains(CompoundDataFixer.VERSIONS)) org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.stamp(host, null);
                    tag = host;
                }
                tag.putInt("x", target.getX());
                tag.putInt("y", target.getY());
                tag.putInt("z", target.getZ());
                be.loadWithComponents(tag, level.registryAccess());
                org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(be);
            }
        }
        return true;
    }
}
