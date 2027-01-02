package legacyconnector.v1_7_10.net.minecraft.tileentity;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.network.NetworkManager;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;

/**
 * 1.7.10 tile entity. Legacy tile entities are logic objects hosted by a modern {@code LegacyBlockEntity},
 * which keeps {@link #worldObj} and the coordinates up to date, ticks {@link #updateEntity()} when
 * {@link #canUpdate()} is true, and serializes through {@link #writeToNBT}/{@link #readFromNBT} using the
 * legacy NBT layout (including the legacy {@code "id"} string).
 */
public class TileEntity implements org.kylebeep.legacyconnector.core.StoppedServerViews.Kept {
    public World worldObj;
    public int xCoord;
    public int yCoord;
    public int zCoord;
    protected boolean tileEntityInvalid;
    public int blockMetadata = -1;
    public Block blockType;

    /** The modern host; set by the bridge. */
    public net.minecraft.world.level.block.entity.BlockEntity mcc$host;
    /** Made only as the answer of a block of the game's or of a modern mod ({@code Block.createTileEntity}): its real block entity is another. */
    public boolean mcc$answer;

    /**
     * A mod set this tile entity on a block of the game: from here on it shows that one's block entity, which has taken over what it held, and no longer
     * the one it was read from. A class that keeps its block entity, or something of it, in fields of its own changes them here.
     */
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        mcc$host = be;
    }

    public TileEntity() {
        org.kylebeep.legacyconnector.core.StoppedServerViews.keep(this);
    }

    /** The level its block entity is in (StoppedServerViews). */
    @Override
    public net.minecraft.world.level.LevelAccessor mcc$keptOn() {
        return mcc$host == null ? null : mcc$host.getLevel();
    }

    /** The world was left: the block entity stays behind this object with what it holds, and its level is let go. */
    @Override
    public void mcc$left() {
        if (mcc$host != null) mcc$host.level = null;
    }

    /** A mod put this tile entity into {@code World.loadedTileEntityList} (the world ticks it whatever {@code canUpdate()} says). */
    public boolean mcc$modTicked;
    /** A mod took this tile entity out of that list: the world no longer ticks it, until it is added or set into the world again. */
    public boolean mcc$unlisted;

    /** Legacy id <-> class registry (mods read these maps by reflection, and some write into them). */
    private static java.util.Map<String, Class<?>> nameToClassMap = TileEntityBridge.nameToClassMap();
    private static java.util.Map<Class<?>, String> classToNameMap = TileEntityBridge.classToNameMap();

    static {
        // a spawner a mod's own block hosts (Aether's dungeon spawners) saves under the vanilla id
        addMapping(TileEntityMobSpawner.class, "MobSpawner");
        // 1.7.10's vanilla ids: a mod's block that hosts a vanilla tile entity class (a dispenser, hopper, chest...) saves under them
        addMapping(TileEntityFurnace.class, "Furnace");
        addMapping(TileEntityChest.class, "Chest");
        addMapping(TileEntityEnderChest.class, "EnderChest");
        addMapping(TileEntityDispenser.class, "Trap");
        addMapping(TileEntityDropper.class, "Dropper");
        addMapping(TileEntitySign.class, "Sign");
        addMapping(TileEntityNote.class, "Music");
        addMapping(TileEntityPiston.class, "Piston");
        addMapping(TileEntityBrewingStand.class, "Cauldron");
        addMapping(TileEntityEnchantmentTable.class, "EnchantTable");
        addMapping(TileEntityEndPortal.class, "Airportal");
        addMapping(TileEntityCommandBlock.class, "Control");
        addMapping(TileEntityBeacon.class, "Beacon");
        addMapping(TileEntitySkull.class, "Skull");
        addMapping(TileEntityHopper.class, "Hopper");
        addMapping(TileEntityComparator.class, "Comparator");
        addMapping(TileEntityFlowerPot.class, "FlowerPot");
        addMapping(TileEntityDaylightDetector.class, "DLDetector");
        addMapping(legacyconnector.v1_7_10.net.minecraft.block.BlockJukebox.TileEntityJukebox.class, "RecordPlayer");
    }

    public static void addMapping(Class<?> cls, String id) {
        TileEntityBridge.addMapping(cls, id);
    }

    public static TileEntity createAndLoadEntity(NBTTagCompound tag) {
        return TileEntityBridge.carried(tag) ? TileEntityBridge.carriedTile(tag) : TileEntityBridge.createAndLoad(tag);
    }

    public void readFromNBT(NBTTagCompound tag) {
        this.xCoord = tag.getInteger("x");
        this.yCoord = tag.getInteger("y");
        this.zCoord = tag.getInteger("z");
    }

    public void writeToNBT(NBTTagCompound tag) {
        // 1.7.10 threw "is missing a mapping" for a class nothing registered, and the tile saved nothing; it saves under a fallback id instead
        String id = TileEntityBridge.idOf(this, mcc$host);
        tag.setString("id", id);
        tag.setInteger("x", xCoord);
        tag.setInteger("y", yCoord);
        tag.setInteger("z", zCoord);
    }

    public void updateEntity() {
    }

    /** Forge: tile entities that return false are never ticked. */
    public boolean canUpdate() {
        return true;
    }

    public World getWorldObj() {
        return worldObj;
    }

    public void setWorldObj(World world) {
        this.worldObj = world;
    }

    public boolean hasWorldObj() {
        return worldObj != null;
    }

    public int getBlockMetadata() {
        if (blockMetadata != -1 || worldObj == null) return blockMetadata;
        int meta = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
        // not kept while nothing stands there yet: a tile entity asked before its block is in would answer air's for good
        if (meta != 0 || worldObj.getBlock(xCoord, yCoord, zCoord) != legacyconnector.v1_7_10.net.minecraft.init.Blocks.air) blockMetadata = meta;
        return meta;
    }

    public Block getBlockType() {
        if (blockType != null || worldObj == null) return blockType;
        Block type = worldObj.getBlock(xCoord, yCoord, zCoord);
        if (type != legacyconnector.v1_7_10.net.minecraft.init.Blocks.air) blockType = type;
        return type;
    }

    public void markDirty() {
        if (worldObj != null) {
            blockMetadata = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
            if (mcc$host != null) org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(mcc$host);
        }
    }

    /**
     * 1.5.2 name of {@link #markDirty()}. Mods declare their own interfaces with this method (Applied Energistics' IInventoryNotifyable) and
     * rely on the tile entity superclass to implement it: the forward tables rename calls on shim types, not an interface call on a mod type.
     */
    public void onInventoryChanged() {
        markDirty();
    }

    public double getDistanceFrom(double x, double y, double z) {
        // both where they show in the world: a tile entity on a ship measures from the ship (see WorldPositions)
        if (org.kylebeep.legacyconnector.core.WorldPositions.active() && worldObj != null) {
            return org.kylebeep.legacyconnector.core.WorldPositions.distanceSq(worldObj.mcc$levelObject(), xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, x, y, z);
        }
        double dx = xCoord + 0.5D - x, dy = yCoord + 0.5D - y, dz = zCoord + 0.5D - z;
        return dx * dx + dy * dy + dz * dz;
    }

    public double getMaxRenderDistanceSquared() {
        return 4096.0D;
    }

    public Packet getDescriptionPacket() {
        return null;
    }

    /** The packet of a tile entity of the game: all it saves, under its number (1 to 5). */
    final Packet mcc$savedAs(int type) {
        legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        writeToNBT(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, type, tag);
    }

    /** Whether the client loads the data of a packet of this number itself, without asking {@link #onDataPacket} (NetHandlerPlayClient.handleUpdateTileEntity). */
    public boolean mcc$loadsPacket(int type) {
        return false;
    }

    /** Forge: client receives the packet produced by {@link #getDescriptionPacket()}. */
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
    }

    /**
     * Forge 1.6.4: the client receives the tile's description packet. A 1.6.4 tile overrides this; {@code Tiles164} finds the override
     * by reflection and delivers the packet (this base does nothing, as in 1.6.4).
     */
    public void onDataPacket(legacyconnector.v1_6_4.net.minecraft.network.INetworkManager net,
            legacyconnector.v1_6_4.net.minecraft.network.packet.Packet132TileEntityData pkt) {
    }

    public boolean isInvalid() {
        return tileEntityInvalid;
    }

    public void invalidate() {
        var site = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.TILE_INVALIDATE; // coremod hook site (no-op unless listed)
        if (site.listed() && site.active()) site.fire(this);
        tileEntityInvalid = true;
    }

    public void validate() {
        var site = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.TILE_VALIDATE; // coremod hook site (no-op unless listed)
        if (site.listed() && site.active()) site.fire(this);
        tileEntityInvalid = false;
    }

    public boolean receiveClientEvent(int id, int type) {
        return false;
    }

    public void updateContainingBlockInfo() {
        blockType = null;
        blockMetadata = -1;
    }

    public void onChunkUnload() {
    }

    /**
     * Hooks that CoFH Core's class transformer adds to {@code net.minecraft.tileentity.TileEntity} and its patched world calls when a tile entity
     * enters the world's list ({@code cofh_validate}) and leaves it ({@code cofh_invalidate}); mods built on CoFH Core override them to set up
     * and tear down (a MineFactory Reloaded machine creates its random generator there). The transformer targets Minecraft's class by name and
     * finds nothing here, so the host calls them: after {@link #validate()}, and after {@link #invalidate()}.
     */
    public void cofh_validate() {
    }

    public void cofh_invalidate() {
    }

    /**
     * Forge 1.7.10: whether the tile entity is recreated when its block or metadata is replaced (Chunk.setBlock). True by default
     * there for a mod's class, and for one of the game's only when the block is another one; mods override it to keep their tile entity across metadata changes (a furnace's facing). Thaumcraft relies on the
     * default when a table becomes a research table.
     */
    public boolean shouldRefresh(Block oldBlock, Block newBlock, int oldMeta, int newMeta, World world, int x, int y, int z) {
        return oldBlock != newBlock || !getClass().getName().startsWith("legacyconnector.v1_7_10.net.minecraft.tileentity");
    }

    public boolean shouldRenderInPass(int pass) {
        return pass == 0;
    }

    /**
     * Forge's default: the block's collision box, and everywhere for a block without one. Renderers count on it: they draw beyond the block
     * of a block with no collision (glows, holograms, wires) and were not culled.
     */
    public AxisAlignedBB getRenderBoundingBox() {
        Block type = getBlockType();
        if (type == null) return INFINITE_EXTENT_AABB;
        if (type == legacyconnector.v1_7_10.net.minecraft.init.Blocks.enchanting_table) {
            return AxisAlignedBB.getBoundingBox(xCoord, yCoord, zCoord, xCoord + 1, yCoord + 1, zCoord + 1);
        }
        if (type == legacyconnector.v1_7_10.net.minecraft.init.Blocks.chest || type == legacyconnector.v1_7_10.net.minecraft.init.Blocks.trapped_chest) {
            return AxisAlignedBB.getBoundingBox(xCoord - 1, yCoord, zCoord - 1, xCoord + 2, yCoord + 2, zCoord + 2);
        }
        if (type != legacyconnector.v1_7_10.net.minecraft.init.Blocks.beacon) {
            AxisAlignedBB box = type.getCollisionBoundingBoxFromPool(worldObj, xCoord, yCoord, zCoord);
            if (box != null) return box;
        }
        return INFINITE_EXTENT_AABB;
    }

    public boolean canUpdateWhileInvalid() {
        return false;
    }

    /** {@code func_145828_a}: the tile entity's section of a crash report (its id and class, position, block and metadata). */
    public void addInfoToCrashReport(legacyconnector.v1_7_10.net.minecraft.crash.CrashReportCategory category) {
        if (category == null) return;
        category.addCrashSectionCallable("Name", () -> classToNameMap.get(getClass()) + " // " + getClass().getCanonicalName());
        category.addCrashSection("Block location", legacyconnector.v1_7_10.net.minecraft.crash.CrashReportCategory.getCoordinateInfo(xCoord, yCoord, zCoord));
        category.addCrashSectionCallable("Block type", () -> String.valueOf(getBlockType()));
        category.addCrashSectionCallable("Block data value", () -> String.valueOf(getBlockMetadata()));
        if (worldObj != null) {
            category.addCrashSectionCallable("Actual block type", () -> String.valueOf(worldObj.getBlock(xCoord, yCoord, zCoord)));
            category.addCrashSectionCallable("Actual block data value", () -> String.valueOf(worldObj.getBlockMetadata(xCoord, yCoord, zCoord)));
        }
    }

    public static final legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB INFINITE_EXTENT_AABB =
            legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY,
                    Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
}
