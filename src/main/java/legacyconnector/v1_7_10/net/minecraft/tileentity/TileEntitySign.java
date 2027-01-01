package legacyconnector.v1_7_10.net.minecraft.tileentity;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;

/**
 * A sign: four lines of text (saved as {@code Text1}-{@code Text4}). Mods that read or write sign text, or extend the class for
 * their own signs, link against it. For a vanilla sign it is a view of the modern sign's front text: {@link #signText} is
 * refreshed when the view is handed out and written back on {@link #markDirty()} (and before the block changes).
 */
public class TileEntitySign extends TileEntity {
    public String[] signText = {"", "", "", ""};
    public int lineBeingEdited = -1;
    private boolean isEditable = true;
    /** The player allowed to edit the sign (the one who placed it). */
    private EntityPlayer field_145917_k;
    /** The modern sign this is a view of; null for mod signs. */
    private net.minecraft.world.level.block.entity.SignBlockEntity mcc$sign;

    public TileEntitySign() {
        this.mcc$sign = null;
    }

    /** View of a vanilla sign. */
    public TileEntitySign(net.minecraft.world.level.block.entity.SignBlockEntity sign) {
        this.mcc$sign = sign;
        mcc$refresh();
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign)) return;
        mcc$sign = sign;
        mcc$refresh();
    }

    /** The modern sign this is a view of; null for a mod's own. */
    public net.minecraft.world.level.block.entity.SignBlockEntity mcc$modern() {
        return mcc$sign;
    }

    /** 1.7.10 had one kind of sign: every wood's is its standing or its wall sign, which renderers tell apart by the block. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.block.Block getBlockType() {
        if (blockType == null && mcc$sign != null) {
            var block = mcc$sign.getBlockState().getBlock();
            if (block instanceof net.minecraft.world.level.block.StandingSignBlock) blockType = legacyconnector.v1_7_10.net.minecraft.init.Blocks.standing_sign;
            else if (block instanceof net.minecraft.world.level.block.WallSignBlock) blockType = legacyconnector.v1_7_10.net.minecraft.init.Blocks.wall_sign;
        }
        return super.getBlockType();
    }

    /** A standing sign's sixteenth of a turn, a wall sign's side (2 to 5), whatever its wood. */
    @Override
    public int getBlockMetadata() {
        if (mcc$sign != null) {
            var state = mcc$sign.getBlockState();
            if (state.hasProperty(net.minecraft.world.level.block.StandingSignBlock.ROTATION)) {
                return blockMetadata = state.getValue(net.minecraft.world.level.block.StandingSignBlock.ROTATION);
            }
            if (state.hasProperty(net.minecraft.world.level.block.WallSignBlock.FACING)) {
                return blockMetadata = state.getValue(net.minecraft.world.level.block.WallSignBlock.FACING).get3DDataValue();
            }
        }
        return super.getBlockMetadata();
    }

    /** The lines last read from the modern sign: only lines a mod changed since are written back. */
    private final String[] mcc$seen = {"", "", "", ""};

    /** Reads the modern sign's front lines into {@link #signText}. */
    public void mcc$refresh() {
        if (mcc$sign == null) return;
        var text = mcc$sign.getFrontText();
        for (int i = 0; i < 4; i++) signText[i] = mcc$seen[i] = text.getMessage(i, false).getString();
    }

    /**
     * Signs handed out while this thread generates a chunk. 1.7.10 structure generators write {@link #signText} straight after placing a
     * sign and never mark it changed (a tavern's name sign): the sign was the tile entity itself, so that was enough. Here they are
     * written back when the generation step ends ({@link #mcc$flushGenerated}).
     */
    private static final ThreadLocal<java.util.Set<TileEntitySign>> mcc$GENERATED = new org.kylebeep.legacyconnector.core.WorldLocal<>(
            () -> java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    /** Remembers this view for the write-back at the end of the generation step running on this thread. */
    public void mcc$generated() {
        if (mcc$sign != null) mcc$GENERATED.get().add(this);
    }

    /** Writes back every sign handed out during the generation step that just ended on this thread. */
    public static void mcc$flushGenerated() {
        var pending = mcc$GENERATED.get();
        if (pending.isEmpty()) return;
        var signs = pending.toArray(new TileEntitySign[0]);
        pending.clear();
        for (TileEntitySign sign : signs) sign.mcc$flush();
    }

    /** Writes the lines of {@link #signText} a mod changed back into the modern sign. */
    public void mcc$flush() {
        if (mcc$sign == null) return;
        var text = mcc$sign.getFrontText();
        boolean changed = false;
        for (int i = 0; i < 4; i++) {
            String line = signText[i] == null ? "" : signText[i];
            if (!line.equals(mcc$seen[i])) {
                mcc$seen[i] = line;
                text = text.setMessage(i, net.minecraft.network.chat.Component.literal(line));
                changed = true;
            }
        }
        if (!changed) return;
        // a sign of a chunk that is still being generated has no level yet: setText would notify clients through it (a village
        // building replacing a sign during generation failed with a NullPointerException), so the text is set on the sign alone
        if (mcc$sign.getLevel() == null) {
            mcc$sign.frontText = text;
            org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(mcc$sign);
        } else {
            mcc$sign.setText(text, true);
        }
    }

    @Override
    public void markDirty() {
        mcc$flush();
        super.markDirty();
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        for (int i = 0; i < 4; i++) tag.setString("Text" + (i + 1), signText[i] == null ? "" : signText[i]);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        isEditable = false;
        super.readFromNBT(tag);
        for (int i = 0; i < 4; i++) {
            signText[i] = tag.getString("Text" + (i + 1));
            if (signText[i].length() > 15) signText[i] = signText[i].substring(0, 15);
        }
        mcc$flush();
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.network.Packet getDescriptionPacket() {
        return new legacyconnector.v1_7_10.net.minecraft.network.play.server.S33PacketUpdateSign(xCoord, yCoord, zCoord, signText);
    }

    public boolean getIsEditable() {
        return isEditable;
    }

    /** Making a sign editable again forgets its editing player. */
    public void setEditable(boolean editable) {
        this.isEditable = editable;
        if (!editable) field_145917_k = null;
    }

    public boolean func_145914_a() {
        return getIsEditable();
    }

    public void func_145913_a(boolean editable) {
        setEditable(editable);
    }

    /** Sets the player allowed to edit the sign (the modern sign's editor too). */
    public void func_145912_a(EntityPlayer player) {
        this.field_145917_k = player;
        if (mcc$sign != null) mcc$sign.setAllowedPlayerEditor(player == null || player.mcc$entity == null ? null : player.mcc$entity.getUUID());
    }

    /** The player allowed to edit the sign, or null. */
    public EntityPlayer func_145911_b() {
        return field_145917_k;
    }
}
