package legacyconnector.v1_12_2.net.minecraft.tileentity;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's note block tile entity: the note (0-24) and playing it with the instrument of the block below (mods' note blocks extend it). */
public class TileEntityNote extends TileEntity implements org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.Refreshable, org.kylebeep.legacyconnector.core.flatten.ToldByTile.OfBlock {
    /** Phantom: redirected to {@link #mcc$get$note}/{@link #mcc$set$note}. */
    @Deprecated
    public byte note;
    /** Phantom: redirected to {@link #mcc$get$previousRedstoneState}/{@link #mcc$set$previousRedstoneState}. */
    @Deprecated
    public boolean previousRedstoneState;
    private byte mcc$note;
    private boolean mcc$powered;
    /** Where the note block of the game is that this was handed out for, which keeps both in its state; null for a tile of its own. */
    private net.minecraft.core.BlockPos mcc$block;

    public static byte mcc$get$note(TileEntityNote e) {
        return e.mcc$block != null && e.world != null ? org.kylebeep.legacyconnector.core.NoteState.note(e.world.mcc$access(), e.mcc$block, e.mcc$note) : e.mcc$note;
    }

    public static void mcc$set$note(TileEntityNote e, byte value) {
        e.mcc$note = value;
        if (e.mcc$block != null && e.world != null) org.kylebeep.legacyconnector.core.NoteState.setNote(e.world.mcc$access(), e.mcc$block, value);
    }

    public static boolean mcc$get$previousRedstoneState(TileEntityNote e) {
        return e.mcc$block != null && e.world != null ? org.kylebeep.legacyconnector.core.NoteState.powered(e.world.mcc$access(), e.mcc$block, e.mcc$powered) : e.mcc$powered;
    }

    public static void mcc$set$previousRedstoneState(TileEntityNote e, boolean value) {
        e.mcc$powered = value;
        if (e.mcc$block != null && e.world != null) org.kylebeep.legacyconnector.core.NoteState.setPowered(e.world.mcc$access(), e.mcc$block, value);
    }

    /** A mod takes the tile to another place: it carries its note there, and what the block there says is not its own. */
    @Override
    public void setPos(BlockPos pos) {
        if (mcc$block != null && (pos.getX() != mcc$block.getX() || pos.getY() != mcc$block.getY() || pos.getZ() != mcc$block.getZ())) mcc$letGo();
        super.setPos(pos);
    }

    @Override
    public void setWorld(World world) {
        if (mcc$block != null && this.world != null && (world == null || world.mcc$access() != this.world.mcc$access())) mcc$letGo();
        super.setWorld(world);
    }

    private void mcc$letGo() {
        mcc$note = mcc$get$note(this);
        mcc$powered = mcc$get$previousRedstoneState(this);
        mcc$block = null;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setByte("note", mcc$get$note(this));
        compound.setBoolean("powered", mcc$get$previousRedstoneState(this));
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        mcc$set$note(this, (byte) Math.max(0, Math.min(24, compound.getByte("note"))));
        mcc$set$previousRedstoneState(this, compound.getBoolean("powered"));
    }

    /** A view of a game note block (it keeps its note in the block state): the fields are that state from here on. */
    @Override
    public void mcc$refresh() {
        // through the accessor: during generation that is the generation region (a worker must never read the real level)
        var level = world == null ? null : world.mcc$access();
        if (level == null || pos == null) return;
        var at = new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ());
        var state = org.kylebeep.legacyconnector.core.worldgen.KeptLand.state(level, at);
        if (state == null) return; // nobody can say: it keeps what it last saw
        mcc$block = state.hasProperty(net.minecraft.world.level.block.NoteBlock.NOTE) ? at : null;
        if (mcc$block == null) return;
        mcc$note = state.getValue(net.minecraft.world.level.block.NoteBlock.NOTE).byteValue();
        mcc$powered = state.getValue(net.minecraft.world.level.block.NoteBlock.POWERED);
    }

    @Override
    public void mcc$from(net.minecraft.world.level.block.state.BlockState state) {
        if (state.hasProperty(net.minecraft.world.level.block.NoteBlock.NOTE)) mcc$note = state.getValue(net.minecraft.world.level.block.NoteBlock.NOTE).byteValue();
    }

    @Override
    public net.minecraft.world.level.block.state.BlockState mcc$told(net.minecraft.world.level.block.state.BlockState now) {
        return org.kylebeep.legacyconnector.core.flatten.ToldByTile.note(now, mcc$get$note(this));
    }

    /** One note higher (24 wraps to 0), unless a mod's handler of the change says no or names another. */
    public void changePitch() {
        byte old = mcc$get$note(this);
        mcc$set$note(this, (byte) ((old + 1) % 25));
        if (!legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.onNoteChange(this, old)) return;
        markDirty();
    }

    /**
     * Sends the note block's event when the block above is air, the instrument by the block below. The event is the game's note block's: the server
     * gives it to no other block, so a mod's own note block stays silent here, as in 1.12.2.
     */
    public void triggerNote(World worldIn, BlockPos posIn) {
        if (worldIn == null || worldIn.getBlockState(posIn.up()).getMaterial() != Material.AIR) return;
        IBlockState below = worldIn.getBlockState(posIn.down());
        Material material = below.getMaterial();
        Block block = below.getBlock();
        int instrument = 0;
        if (material == Material.ROCK) instrument = 1;
        if (material == Material.SAND) instrument = 2;
        if (material == Material.GLASS) instrument = 3;
        if (material == Material.WOOD) instrument = 4;
        if (block == Blocks.CLAY) instrument = 5;
        if (block == Blocks.GOLD_BLOCK) instrument = 6;
        if (block == Blocks.WOOL) instrument = 7;
        if (block == Blocks.PACKED_ICE) instrument = 8;
        if (block == Blocks.BONE_BLOCK) instrument = 9;
        mcc$tune(worldIn, posIn);
        worldIn.addBlockEvent(posIn, Blocks.NOTEBLOCK, instrument, mcc$get$note(this));
    }

    /** The modern note block plays the note of its state, not the event's: a note a mod set here goes into the state first. */
    private void mcc$tune(World worldIn, BlockPos posIn) {
        var level = worldIn.mcc$liveLevel();
        byte note = mcc$get$note(this);
        if (level == null || note < 0 || note > 24) return;
        var p = new net.minecraft.core.BlockPos(posIn.getX(), posIn.getY(), posIn.getZ());
        var state = org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(level, p).getBlockState(p);
        if (state.getBlock() instanceof net.minecraft.world.level.block.NoteBlock && state.getValue(net.minecraft.world.level.block.NoteBlock.NOTE) != note) {
            org.kylebeep.legacyconnector.core.LateWrites.set(level, p, state.setValue(net.minecraft.world.level.block.NoteBlock.NOTE, (int) note), 2 | 16); // the look only, no updates
        }
    }
}
