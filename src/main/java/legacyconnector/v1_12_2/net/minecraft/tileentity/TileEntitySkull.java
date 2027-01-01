package legacyconnector.v1_12_2.net.minecraft.tileentity;

import com.mojang.authlib.GameProfile;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.ITickable;

/**
 * 1.12.2's mob head: its kind (0 skeleton, 1 wither skeleton, 2 zombie, 3 player, 4 creeper, 5 dragon), its 16-step rotation on the
 * floor and the player profile of a player head (completed with its skin from the session service). A head of the game is seen
 * through a view of the modern head.
 */
public class TileEntitySkull extends TileEntity implements ITickable, org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.Refreshable, org.kylebeep.legacyconnector.core.flatten.ToldByTile.OfBlock {
    private int skullType;
    private int skullRotation;
    private GameProfile playerProfile;
    private int dragonAnimatedTicks;
    private boolean dragonAnimated;
    private static com.mojang.authlib.minecraft.MinecraftSessionService sessionService;
    /** The server's profile cache as set by the server (the game's own cache answers lookups). */
    private static legacyconnector.v1_12_2.net.minecraft.server.management.PlayerProfileCache profileCache;
    private net.minecraft.world.level.block.entity.SkullBlockEntity mcc$skull;

    public TileEntitySkull() {
        this.mcc$skull = null;
    }

    /** A view of a game head. */
    public TileEntitySkull(net.minecraft.world.level.block.entity.SkullBlockEntity skull) {
        this.mcc$skull = skull;
        mcc$refresh();
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof net.minecraft.world.level.block.entity.SkullBlockEntity skull)) return;
        mcc$skull = skull;
        mcc$refresh();
    }

    @Override
    public void mcc$refresh() {
        if (mcc$skull == null) return;
        var state = mcc$skull.getBlockState();
        mcc$kind(org.kylebeep.legacyconnector.core.flatten.ToldByTile.headKind(state));
        if (state.hasProperty(net.minecraft.world.level.block.SkullBlock.ROTATION)) skullRotation = state.getValue(net.minecraft.world.level.block.SkullBlock.ROTATION);
        var owner = mcc$skull.getOwnerProfile();
        playerProfile = owner == null ? null : owner.gameProfile();
    }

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
        mcc$newer = kind > 5 ? kind : 0;
        skullType = kind > 5 ? 0 : kind;
    }

    private int mcc$kind() {
        return skullType == 0 && mcc$newer > 0 ? mcc$newer : skullType;
    }

    /** What this head is goes into the game's one it is the view of: its kind is a block of its own today. */
    private void mcc$write() {
        if (mcc$skull == null) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.GuestTiles1122.told(this); // a mod's own head in the game's block
            return;
        }
        var now = org.kylebeep.legacyconnector.core.flatten.ToldByTile.head(world == null ? null : world.mcc$access(), mcc$skull, mcc$kind(), skullRotation, playerProfile);
        if (now == mcc$skull) return;
        mcc$skull = now;
        mcc$host = now;
        org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.adopt(now, this);
    }

    public static void setSessionService(com.mojang.authlib.minecraft.MinecraftSessionService sessionServiceIn) {
        sessionService = sessionServiceIn;
    }

    /** Server-wide profile cache (the modern server keeps its own). */
    public static void setProfileCache(legacyconnector.v1_12_2.net.minecraft.server.management.PlayerProfileCache profileCacheIn) {
        profileCache = profileCacheIn;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setByte("SkullType", (byte) (skullType & 255));
        compound.setByte("Rot", (byte) (skullRotation & 255));
        if (playerProfile != null) {
            NBTTagCompound owner = legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil.writeGameProfile(new NBTTagCompound(), playerProfile);
            if (net.minecraft.Util.NIL_UUID.equals(playerProfile.getId())) owner.removeTag("Id"); // known by name only
            compound.setTag("Owner", owner);
        }
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        skullType = compound.getByte("SkullType");
        skullRotation = compound.getByte("Rot");
        if (skullType == 3 && compound.hasKey("Owner", 10)) {
            playerProfile = mcc$owner(compound.getCompoundTag("Owner"));
        } else if (skullType == 3 && compound.hasKey("ExtraType", 8)) {
            String s = compound.getString("ExtraType");
            if (!s.isEmpty()) {
                playerProfile = org.kylebeep.legacyconnector.compat.jdk.GameProfileCompat.named(s);
                updatePlayerProfile();
            }
        }
        if (compound.hasKey("SkullType")) mcc$write();
    }

    /** The saved profile; one saved by name only has no id, and not the one an offline player of that name has: it is looked up by the name. */
    private static GameProfile mcc$owner(NBTTagCompound owner) {
        GameProfile read = legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil.readGameProfileFromNBT(owner);
        if (read == null || owner.hasKey("Id", 8)) return read;
        GameProfile named = new GameProfile(net.minecraft.Util.NIL_UUID, read.getName());
        named.getProperties().putAll(read.getProperties());
        return named;
    }

    /** The dragon head's jaw moves while it is powered. */
    @Override
    public void update() {
        if (skullType == 5 && world != null) {
            if (world.isBlockPowered(pos)) {
                dragonAnimated = true;
                ++dragonAnimatedTicks;
            } else {
                dragonAnimated = false;
            }
        }
    }

    public float getAnimationProgress(float partialTicks) {
        return dragonAnimated ? (float) dragonAnimatedTicks + partialTicks : (float) dragonAnimatedTicks;
    }

    public GameProfile getPlayerProfile() {
        return playerProfile;
    }

    /** The profile the renderer draws: completed once, also on a client that was told the owner before the skin had been looked up. */
    public GameProfile mcc$drawnProfile() {
        GameProfile now = playerProfile;
        if (now != null && now != mcc$completed) {
            playerProfile = org.kylebeep.legacyconnector.core.FilledProfiles.of(now);
            mcc$completed = playerProfile;
        }
        return playerProfile;
    }

    /** The profile {@link #mcc$drawnProfile} asked for. */
    private GameProfile mcc$completed;

    @Override
    public NBTTagCompound getUpdateTag() {
        return writeToNBT(new NBTTagCompound());
    }

    public void setType(int type) {
        this.mcc$newer = 0;
        this.skullType = type;
        this.playerProfile = null;
        mcc$write();
        if (type == 3 && mcc$skull != null && world != null && !world.isRemote) org.kylebeep.legacyconnector.core.PlacedHead.owner(mcc$skull, null);
    }

    public void setPlayerProfile(GameProfile playerProfile) {
        this.skullType = 3;
        this.playerProfile = playerProfile;
        updatePlayerProfile();
        mcc$write();
    }

    private void updatePlayerProfile() {
        playerProfile = updateGameProfile(playerProfile);
        markDirty();
    }

    /** A player profile with its skin; never blocks: a skin that is still looked up is added to the returned profile when it arrives. */
    public static GameProfile updateGameProfile(GameProfile input) {
        return org.kylebeep.legacyconnector.core.FilledProfiles.of(input);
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

    @Override
    public void mirror(legacyconnector.v1_12_2.net.minecraft.util.Mirror mirrorIn) {
        if (world != null && world.getBlockState(pos).getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockDirectional.FACING) == legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP) {
            setSkullRotation(mirrorIn.mirrorRotation(skullRotation, 16));
        }
    }

    @Override
    public void rotate(legacyconnector.v1_12_2.net.minecraft.util.Rotation rotationIn) {
        if (world != null && world.getBlockState(pos).getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockDirectional.FACING) == legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP) {
            setSkullRotation(rotationIn.rotate(skullRotation, 16));
        }
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() {
        return new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 4, getUpdateTag());
    }

    @Override
    public boolean mcc$loadsPacket(int type) {
        return type == 4;
    }
}
