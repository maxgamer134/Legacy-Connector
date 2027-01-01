package legacyconnector.v1_7_10.net.minecraft.tileentity;

import com.mojang.authlib.GameProfile;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;

/**
 * A mob head on the ground or a wall: type 0 skeleton, 1 wither skeleton, 2 zombie, 3 player (with the player's profile),
 * 4 creeper; the rotation (0-15) is set for heads standing on the ground. Saved as 1.7.10 did ("SkullType", "Rot", "Owner").
 */
public class TileEntitySkull extends TileEntity implements org.kylebeep.legacyconnector.core.flatten.ToldByTile.OfBlock {
    private int skullType;
    private int skullRotation;
    private GameProfile field_152110_j;
    /** The game's head this is the view of, or null. */
    private net.minecraft.world.level.block.entity.SkullBlockEntity mcc$skull;

    @Override
    public void mcc$from(net.minecraft.world.level.block.state.BlockState state) {
        mcc$kind(org.kylebeep.legacyconnector.core.flatten.ToldByTile.headKind(state));
        if (state.hasProperty(net.minecraft.world.level.block.SkullBlock.ROTATION)) skullRotation = state.getValue(net.minecraft.world.level.block.SkullBlock.ROTATION);
    }

    @Override
    public net.minecraft.world.level.block.state.BlockState mcc$told(net.minecraft.world.level.block.state.BlockState now) {
        return org.kylebeep.legacyconnector.core.flatten.ToldByTile.head(now, mcc$kind(), skullRotation);
    }

    /** The kind of a head this game did not have yet, which mods see as a skeleton's; 0 for the others. */
    private int mcc$newer;

    /** The kind a block says; nothing for a block that is no head of the game's (a mod's own one says it itself). */
    private void mcc$kind(int kind) {
        if (kind < 0) return;
        mcc$newer = kind > 4 ? kind : 0;
        skullType = kind > 4 ? 0 : kind;
    }

    private int mcc$kind() {
        return skullType == 0 && mcc$newer > 0 ? mcc$newer : skullType;
    }

    /** What this head is goes into the game's one: its kind is a block of its own today. */
    private void mcc$write() {
        if (mcc$skull == null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.GuestTiles1710.told(this); // a mod's own head in the game's block
            return;
        }
        var now = org.kylebeep.legacyconnector.core.flatten.ToldByTile.head(worldObj == null ? null : worldObj.mcc$level(), mcc$skull, mcc$kind(), skullRotation, field_152110_j);
        if (now == mcc$skull) return;
        mcc$skull = now;
        mcc$host = now;
        org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge.adopt(now, this);
    }

    /**
     * Reads a modern head block entity into this view: the head type from its block (the 1.7.10 type numbers), the rotation of a floor
     * head and the owner profile of a player head. Witchery's vampire ritual finds its skeleton skull through {@code getSkullType}.
     */
    public void mcc$sync(net.minecraft.world.level.block.entity.SkullBlockEntity be) {
        mcc$skull = be;
        var state = be.getBlockState();
        mcc$kind(org.kylebeep.legacyconnector.core.flatten.ToldByTile.headKind(state));
        if (state.hasProperty(net.minecraft.world.level.block.SkullBlock.ROTATION)) skullRotation = state.getValue(net.minecraft.world.level.block.SkullBlock.ROTATION);
        var owner = be.getOwnerProfile();
        field_152110_j = skullType == 3 && owner != null ? owner.gameProfile() : null;
    }

    /** A mod set the kind without an owner: a player's head is nobody's then. */
    private void mcc$noOwner() {
        if (skullType == 3 && mcc$skull != null && worldObj != null && !mcc$skull.isRemoved()
                && worldObj.mcc$level() != null && !worldObj.mcc$level().isClientSide()) org.kylebeep.legacyconnector.core.PlacedHead.owner(mcc$skull, null);
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof net.minecraft.world.level.block.entity.SkullBlockEntity head)) return;
        mcc$sync(head);
    }

    /** {@code func_152107_a}: sets the head type (and forgets the player profile). */
    public void func_152107_a(int type) {
        this.mcc$newer = 0;
        this.skullType = type;
        this.field_152110_j = null;
        mcc$write();
        mcc$noOwner();
    }

    /** {@code func_152106_a}: makes this a player head with that profile. */
    public void func_152106_a(GameProfile profile) {
        this.skullType = 3;
        this.field_152110_j = org.kylebeep.legacyconnector.core.FilledProfiles.of(profile); // as 1.7.10: with the skin; here it may arrive later
        mcc$write();
        markDirty();
    }

    /** The profile the renderer draws: completed once, also on a client that was told the owner before the skin had been looked up. */
    public GameProfile mcc$drawnProfile() {
        GameProfile now = field_152110_j;
        if (now != null && now != mcc$completed) {
            field_152110_j = org.kylebeep.legacyconnector.core.FilledProfiles.of(now);
            mcc$completed = field_152110_j;
        }
        return field_152110_j;
    }

    /** The profile {@link #mcc$drawnProfile} asked for. */
    private GameProfile mcc$completed;

    /** The player profile of a player head, or null. */
    public GameProfile func_152108_a() {
        return field_152110_j;
    }

    public int getSkullType() {
        return skullType;
    }

    public int getSkullRotation() {
        return skullRotation;
    }

    public void setSkullRotation(int rotation) {
        this.skullRotation = rotation;
        mcc$write();
    }

    /** 1.7.2: head type and player name. */
    public void func_145905_a(int type, String owner) {
        this.mcc$newer = 0;
        this.skullType = type;
        this.field_152110_j = owner == null || owner.isEmpty() ? null : mcc$named(owner);
        mcc$write();
        if (field_152110_j == null) mcc$noOwner();
    }

    public int func_145906_b() {
        return getSkullRotation();
    }

    public void func_145903_a(int rotation) {
        setSkullRotation(rotation);
    }

    public String func_145907_c() {
        return field_152110_j == null || field_152110_j.getName() == null ? "" : field_152110_j.getName();
    }

    /** A profile known only by its name (the modern profile needs an id: the nil one). */
    private static GameProfile mcc$named(String name) {
        return org.kylebeep.legacyconnector.compat.jdk.GameProfileCompat.named(name);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setByte("SkullType", (byte) (skullType & 255));
        tag.setByte("Rot", (byte) (skullRotation & 255));
        if (field_152110_j != null) {
            NBTTagCompound owner = new NBTTagCompound();
            legacyconnector.v1_7_10.net.minecraft.nbt.NBTUtil.writeGameProfileToNBT(owner, field_152110_j);
            tag.setTag("Owner", owner);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        skullType = tag.getByte("SkullType");
        skullRotation = tag.getByte("Rot");
        if (skullType == 3) {
            if (tag.hasKey("Owner", 10)) {
                field_152110_j = legacyconnector.v1_7_10.net.minecraft.nbt.NBTUtil.readGameProfileFromNBT(tag.getCompoundTag("Owner"));
            } else if (tag.hasKey("ExtraType", 8) && !tag.getString("ExtraType").isEmpty()) {
                field_152110_j = org.kylebeep.legacyconnector.core.FilledProfiles.of(mcc$named(tag.getString("ExtraType")));
            }
        }
        if (tag.hasKey("SkullType")) mcc$write();
    }

    /** The clients are told what it holds. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.network.Packet getDescriptionPacket() {
        return mcc$savedAs(4);
    }

    @Override
    public boolean mcc$loadsPacket(int type) {
        return type == 4;
    }
}
