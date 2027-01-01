package legacyconnector.v1_7_10.net.minecraft.tileentity;

import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * A note block's pitch (0-24) and last redstone state. The modern note block keeps its note in the block state, so for a
 * vanilla note block this is a view: its fields are the block's state ({@link org.kylebeep.legacyconnector.core.NoteState}).
 */
public class TileEntityNote extends TileEntity implements org.kylebeep.legacyconnector.core.flatten.ToldByTile.OfBlock {
    /** Phantom: redirected to {@link #mcc$get$note}/{@link #mcc$set$note}. */
    @Deprecated
    public byte note;
    /** Phantom: redirected to {@link #mcc$get$previousRedstoneState}/{@link #mcc$set$previousRedstoneState}. */
    @Deprecated
    public boolean previousRedstoneState;
    private byte mcc$note;
    private boolean mcc$powered;
    /** The modern note block this views; null for a standalone tile entity. */
    private org.kylebeep.legacyconnector.core.worldgen.RegionRef mcc$level;
    private net.minecraft.core.BlockPos mcc$pos;

    public TileEntityNote() {
        this.mcc$level = null;
        this.mcc$pos = null;
    }

    /** There is no block entity behind it: it has the level itself. */
    @Override
    public net.minecraft.world.level.LevelAccessor mcc$keptOn() {
        return mcc$level == null ? null : mcc$level.isRegion() ? mcc$level.fullLevel() : mcc$level.get();
    }

    @Override
    public void mcc$left() {
        try {
            mcc$note = mcc$get$note(this);
            mcc$powered = mcc$get$previousRedstoneState(this);
        } finally {
            mcc$level = null;
        }
    }

    /** View of the vanilla note block at a position. */
    public TileEntityNote(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos) {
        this.mcc$level = new org.kylebeep.legacyconnector.core.worldgen.RegionRef(level);
        this.mcc$pos = pos.immutable();
        this.mcc$said = mcc$pos.asLong();
        xCoord = pos.getX();
        yCoord = pos.getY();
        zCoord = pos.getZ();
        mcc$note = mcc$get$note(this);
        mcc$powered = mcc$get$previousRedstoneState(this);
    }

    /** Where the block is read and written now. A tile entity a generator kept outlives its region, which refuses every read then: its world knows (as for 1.12.2's). */
    private net.minecraft.world.level.LevelAccessor mcc$at() {
        return mcc$level.isRegion() && worldObj != null ? worldObj.mcc$level() : mcc$level.get();
    }

    /** A mod set this tile entity on that note block: it has the note and the state of this one from here on. */
    public void mcc$show(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos) {
        byte note = mcc$get$note(this);
        boolean powered = mcc$get$previousRedstoneState(this);
        mcc$level = new org.kylebeep.legacyconnector.core.worldgen.RegionRef(level);
        mcc$pos = pos.immutable();
        mcc$said = net.minecraft.core.BlockPos.asLong(xCoord, yCoord, zCoord); // the old generators' shifted passes have another height
        mcc$set$note(this, note);
        mcc$set$previousRedstoneState(this, powered);
    }

    /** Where the data says it stands that a mod read into this. That is no move: a schematic's tile has the coordinates of the place it was saved at. */
    private long mcc$said;

    /** Whether this shows its note block. A mod that gives it another place takes it along with what it held: the old block is no longer its own. */
    private boolean mcc$shows() {
        if (mcc$level == null) return false;
        long at = net.minecraft.core.BlockPos.asLong(xCoord, yCoord, zCoord);
        if (at == mcc$pos.asLong() || at == mcc$said) return true;
        mcc$note = org.kylebeep.legacyconnector.core.NoteState.note(mcc$at(), mcc$pos, mcc$note);
        mcc$powered = org.kylebeep.legacyconnector.core.NoteState.powered(mcc$at(), mcc$pos, mcc$powered);
        mcc$level = null;
        return false;
    }

    public static byte mcc$get$note(TileEntityNote e) {
        return e.mcc$shows() ? org.kylebeep.legacyconnector.core.NoteState.note(e.mcc$at(), e.mcc$pos, e.mcc$note) : e.mcc$note;
    }

    public static void mcc$set$note(TileEntityNote e, byte value) {
        boolean shows = e.mcc$shows();
        e.mcc$note = value;
        if (shows) org.kylebeep.legacyconnector.core.NoteState.setNote(e.mcc$at(), e.mcc$pos, value);
    }

    public static boolean mcc$get$previousRedstoneState(TileEntityNote e) {
        return e.mcc$shows() ? org.kylebeep.legacyconnector.core.NoteState.powered(e.mcc$at(), e.mcc$pos, e.mcc$powered) : e.mcc$powered;
    }

    public static void mcc$set$previousRedstoneState(TileEntityNote e, boolean value) {
        boolean shows = e.mcc$shows();
        e.mcc$powered = value;
        if (shows) org.kylebeep.legacyconnector.core.NoteState.setPowered(e.mcc$at(), e.mcc$pos, value);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setByte("note", mcc$get$note(this));
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        mcc$shows();
        super.readFromNBT(tag);
        mcc$said = net.minecraft.core.BlockPos.asLong(xCoord, yCoord, zCoord);
        mcc$set$note(this, (byte) Math.max(0, Math.min(24, tag.getByte("note"))));
    }

    @Override
    public void mcc$from(net.minecraft.world.level.block.state.BlockState state) {
        if (state.hasProperty(net.minecraft.world.level.block.NoteBlock.NOTE)) mcc$note = state.getValue(net.minecraft.world.level.block.NoteBlock.NOTE).byteValue();
    }

    @Override
    public net.minecraft.world.level.block.state.BlockState mcc$told(net.minecraft.world.level.block.state.BlockState now) {
        return org.kylebeep.legacyconnector.core.flatten.ToldByTile.note(now, mcc$get$note(this));
    }

    /** One step up in pitch (wrapping after 24). */
    public void changePitch() {
        byte old = mcc$get$note(this);
        mcc$set$note(this, (byte) ((old + 1) % 25));
        // Forge: a mod may keep the old note or name another
        if (getWorldObj() != null && !legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.onNoteChange(this, old)) return;
        markDirty();
    }

    /** Plays the note when the block above is air (the instrument comes from the block below). */
    public void triggerNote(World world, int x, int y, int z) {
        if (world.getBlock(x, y + 1, z).getMaterial() != Material.air) return;
        if (mcc$level != null) {
            if (mcc$at() instanceof net.minecraft.world.level.Level live) live.blockEvent(mcc$pos, live.getBlockState(mcc$pos).getBlock(), 0, 0);
            return;
        }
        Material below = world.getBlock(x, y - 1, z).getMaterial();
        int instrument = 0;
        if (below == Material.rock) instrument = 1;
        if (below == Material.sand) instrument = 2;
        if (below == Material.glass) instrument = 3;
        if (below == Material.wood) instrument = 4;
        world.addBlockEvent(x, y, z, Blocks.noteblock, instrument, mcc$get$note(this));
    }
}
