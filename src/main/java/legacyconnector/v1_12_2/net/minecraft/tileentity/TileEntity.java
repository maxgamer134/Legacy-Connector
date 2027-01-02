package legacyconnector.v1_12_2.net.minecraft.tileentity;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import org.kylebeep.legacyconnector.util.Declared;

/** A 1.12.2 tile entity, hosted by a modern block entity once it is placed. */
public abstract class TileEntity implements legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilitySerializable<NBTTagCompound>,
        org.kylebeep.legacyconnector.core.StoppedServerViews.Kept {
    protected World world;
    protected BlockPos pos = BlockPos.ORIGIN;
    protected boolean tileEntityInvalid;
    /** The modern block entity hosting this tile entity. */
    public net.minecraft.world.level.block.entity.BlockEntity mcc$host;
    /**
     * Taken out of {@code World.tickableTileEntities}: 1.12 ticked only the tile entities in that list, and mods remove theirs to stop ticking
     * on one side (CoFH's TileCore.onLoad on the client, whose machines would otherwise run their recipes there too).
     */
    public volatile boolean mcc$untickable;

    /** Marked for removal by a mod ({@code World.markTileEntityForRemoval}): in no list of the world any more, though its chunk keeps it. */
    public boolean mcc$unlisted;

    public TileEntity() {
        org.kylebeep.legacyconnector.core.StoppedServerViews.keep(this);
    }

    /** The level its block entity is in (StoppedServerViews). */
    @Override
    public final net.minecraft.world.level.LevelAccessor mcc$keptOn() {
        return mcc$host == null ? null : mcc$host.getLevel();
    }

    /** The world was left: the block entity stays behind this object with what it holds, and its level is let go. */
    @Override
    public void mcc$left() {
        if (mcc$host != null) mcc$host.level = null;
    }

    public World getWorld() {
        return world;
    }

    public void setWorld(World world) {
        this.world = world;
    }

    public boolean hasWorld() {
        return world != null;
    }

    public BlockPos getPos() {
        return pos;
    }

    public void setPos(BlockPos pos) {
        this.pos = pos.toImmutable();
    }

    /** Reads the position and Forge's custom data (mods call super first, then read their own keys). */
    public void readFromNBT(NBTTagCompound compound) {
        if (compound.hasKey("x") && compound.hasKey("y") && compound.hasKey("z")) {
            this.pos = new BlockPos(compound.getInteger("x"), compound.getInteger("y"), compound.getInteger("z"));
        }
        if (compound.hasKey("ForgeData", 10)) this.customTileData = compound.getCompoundTag("ForgeData");
        if (compound.hasKey("ForgeCaps", 10)) mcc$readCaps(compound.getCompoundTag("ForgeCaps"));
    }

    /** Writes the registered id, the position and Forge's custom data, as 1.12 did. */
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        return writeInternal(compound);
    }

    /** 1.12's own name and shape: mixins redirect the registry's name lookup in here. */
    @SuppressWarnings("unchecked")
    private NBTTagCompound writeInternal(NBTTagCompound compound) {
        var registered = REGISTRY.getNameForObject((Class<? extends TileEntity>) getClass());
        String id = org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.idOf(this, mcc$host);
        if (id == null && registered != null) id = registered.toString();
        if (id != null) compound.setString("id", id);
        compound.setInteger("x", pos.getX());
        compound.setInteger("y", pos.getY());
        compound.setInteger("z", pos.getZ());
        if (customTileData != null) compound.setTag("ForgeData", customTileData);
        mcc$writeCaps(compound);
        return compound;
    }

    private NBTTagCompound customTileData;
    /** The block of this tile entity, cached (updateContainingBlockInfo clears it). */
    protected Block blockType;
    protected int blockMetadata = -1;
    /** Render boxes covering everything (beacons, big multiblock renderers). */
    public static final legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB INFINITE_EXTENT_AABB = new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(
            Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY,
            Double.POSITIVE_INFINITY);

    /** Forge: data other mods may attach to any tile entity, saved under "ForgeData". */
    public NBTTagCompound getTileData() {
        if (customTileData == null) customTileData = new NBTTagCompound();
        return customTileData;
    }

    /** A block event (chest lids, note blocks) arriving at the tile entity; true when it was handled. */
    public boolean receiveClientEvent(int id, int type) {
        return false;
    }

    public void updateContainingBlockInfo() {
        blockType = null;
        blockMetadata = -1;
    }

    public double getDistanceSq(double x, double y, double z) {
        // both where they show in the world: a tile entity on a ship measures from the ship (see WorldPositions)
        if (org.kylebeep.legacyconnector.core.WorldPositions.active() && world != null) {
            return org.kylebeep.legacyconnector.core.WorldPositions.distanceSq(world.mcc$levelObject(), pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, x, y, z);
        }
        double dx = pos.getX() + 0.5D - x;
        double dy = pos.getY() + 0.5D - y;
        double dz = pos.getZ() + 0.5D - z;
        return dx * dx + dy * dy + dz * dz;
    }

    public double getMaxRenderDistanceSquared() {
        return 4096.0D;
    }

    /**
     * Forge's default: the block's collision box. As in the original a block without one ends in the box from one block before to one after, one
     * high (its missing box was moved and that failure caught); beacon, structure block and no block at all are never culled.
     */
    public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getRenderBoundingBox() {
        Block type = getBlockType();
        BlockPos at = getPos();
        if (type == legacyconnector.v1_12_2.net.minecraft.init.Blocks.ENCHANTING_TABLE) return new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(at, at.add(1, 1, 1));
        if (type == legacyconnector.v1_12_2.net.minecraft.init.Blocks.CHEST || type == legacyconnector.v1_12_2.net.minecraft.init.Blocks.TRAPPED_CHEST) {
            return new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(at.add(-1, 0, -1), at.add(2, 2, 2));
        }
        if (type == null || type == legacyconnector.v1_12_2.net.minecraft.init.Blocks.STRUCTURE_BLOCK || type == legacyconnector.v1_12_2.net.minecraft.init.Blocks.BEACON) return INFINITE_EXTENT_AABB;
        try {
            return world.getBlockState(at).getCollisionBoundingBox(world, at).offset(at);
        } catch (Exception e) {
            return new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(at.add(-1, 0, -1), at.add(1, 1, 1));
        }
    }

    public boolean shouldRenderInPass(int pass) {
        return pass == 0;
    }

    /** Whether the block's model shows no cracks while it is broken: chests, signs and skulls are drawn by their tile entity's renderer. */
    public boolean canRenderBreaking() {
        Block block = getBlockType();
        return block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockChest || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockEnderChest
                || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockSign || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockSkull;
    }

    public boolean hasFastRenderer() {
        return false;
    }

    public boolean onlyOpsCanSetNbt() {
        return false;
    }

    public void onChunkUnloadForge() {
        onChunkUnload();
    }

    public boolean restrictNBTCopy() {
        return false;
    }

    @Override
    public NBTTagCompound serializeNBT() {
        return writeToNBT(new NBTTagCompound());
    }

    @Override
    public void deserializeNBT(NBTTagCompound nbt) {
        readFromNBT(nbt);
    }

    /** The registered name of a tile entity class. */
    public static legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getKey(Class<? extends TileEntity> cls) {
        String name = org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122.nameOf(cls);
        return name == null ? null : new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name);
    }

    /** A tile entity made from saved data by its "id" (null when the id is unknown). */
    public static TileEntity create(World world, NBTTagCompound compound) {
        // one local of this type, stored null first: mixins change it (1.12's create had the same)
        TileEntity te = null;
        try {
            var cls = org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122.classOf(compound.getString("id"));
            if (cls != null) {
                var ctor = Declared.constructor(cls);
                ctor.setAccessible(true);
                te = ctor.newInstance();
            } else if (org.kylebeep.legacyconnector.core.MovedBlockEntities.in(compound.mcc$modern())) {
                te = new org.kylebeep.legacyconnector.v1_12_2.bridge.AnsweredTile1122(); // a modern machine's, which a mod carries
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            mcc$createFailed(compound, e);
        }
        if (te != null) {
            try {
                te.setWorld(world);
                te.mcc$worldCreate(world);
                te.readFromNBT(compound);
            } catch (RuntimeException | LinkageError e) {
                mcc$createFailed(compound, e);
                return null;
            }
        }
        return te;
    }

    private static void mcc$createFailed(NBTTagCompound compound, Throwable e) {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").warn("Could not create the tile entity {}: {}", compound.getString("id"), e.toString());
    }

    /**
     * What a client gets with the chunk: id, place and what others (Forge) keep with the tile entity, not its own data. One that shows more overrides this.
     */
    public NBTTagCompound getUpdateTag() {
        return writeInternal(new NBTTagCompound());
    }

    public void handleUpdateTag(NBTTagCompound tag) {
        readFromNBT(tag);
    }

    /** The packet that tells clients about this tile entity when its block is updated; null, the default, sends nothing. */
    public legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() {
        return null;
    }

    /**
     * 1.8.9's {@code getDescriptionPacket}, which could answer any packet (a mod's own channel packet too). The game asks this one: a 1.8 tile entity
     * overrides it (the 1.8.9 member table gives it this name, so a leftover method of a later mod is not taken for it), for any other it is the update packet.
     */
    public legacyconnector.v1_12_2.net.minecraft.network.Packet mcc$getDescriptionPacket() {
        return getUpdatePacket();
    }

    /** Whether the client loads the data of an update packet of this type itself: the game's own tile entities, each by its type (1 to 11). */
    public boolean mcc$loadsPacket(int type) {
        return false;
    }

    /** Takes an update packet as the 1.12 client did: loaded by the game's own kinds, handed to {@link #onDataPacket} for any other. */
    public final void mcc$take(legacyconnector.v1_12_2.net.minecraft.network.NetworkManager net,
            legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity packet) {
        if (mcc$loadsPacket(packet.getTileEntityType()) && packet.getNbtCompound() != null) readFromNBT(packet.getNbtCompound());
        else onDataPacket(net, packet);
    }

    /** Receives the packet {@link #getUpdatePacket} made, on the client. */
    public void onDataPacket(legacyconnector.v1_12_2.net.minecraft.network.NetworkManager net,
            legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity pkt) {
    }

    public void markDirty() {
        if (mcc$host != null) org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(mcc$host);
    }

    public Block getBlockType() {
        if (blockType == null && mcc$host != null) blockType = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.legacyBlock(mcc$host.getBlockState());
        return blockType;
    }

    public int getBlockMetadata() {
        if (mcc$host == null) return blockMetadata < 0 ? 0 : blockMetadata;
        var modern = mcc$host.hasLevel() ? org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(mcc$host.getLevel(), mcc$host.getBlockPos()).getBlockState(mcc$host.getBlockPos()) : mcc$host.getBlockState();
        var state = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(modern);
        var block = state == null ? null : state.getBlock();
        blockMetadata = block == null ? 0 : block.getMetaFromState(state);
        return blockMetadata;
    }

    public boolean isInvalid() {
        return tileEntityInvalid;
    }

    public void invalidate() {
        var site = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122.TILE_INVALIDATE; // coremod hook site (no-op unless listed)
        if (site.listed() && site.active()) site.fire(this);
        this.tileEntityInvalid = true;
    }

    public void validate() {
        var site = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122.TILE_VALIDATE; // coremod hook site (no-op unless listed)
        if (site.listed() && site.active()) site.fire(this);
        this.tileEntityInvalid = false;
    }

    public void onLoad() {
    }

    public void onChunkUnload() {
    }

    /**
     * Whether a state change of the block gives it a new tile entity. Forge's default: the game's own only for another block, a mod's for every other
     * state unless it overrides this ({@code Legacy1122BlockEntity} keeps one the block would only replace by its like).
     */
    public boolean shouldRefresh(World world, BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState oldState,
            legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState newState) {
        String name = getClass().getName();
        boolean vanilla = name.startsWith("legacyconnector.") || name.startsWith("org.kylebeep.legacyconnector.");
        return vanilla ? oldState.getBlock() != newState.getBlock() : oldState != newState;
    }

    /** The name shown for this tile entity (container titles); none for plain tile entities. */
    public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getDisplayName() {
        return null;
    }

    /** Structure placement turned the block: tile entities that store directions turn them too. */
    public void rotate(legacyconnector.v1_12_2.net.minecraft.util.Rotation rotationIn) {
    }

    public void mirror(legacyconnector.v1_12_2.net.minecraft.util.Mirror mirrorIn) {
    }

    /** Sets the world while the tile entity is created (before it is added; chunk loading). */
    protected void setWorldCreate(World worldIn) {
        this.world = worldIn;
    }

    /** {@code TileEntity.create} called {@code setWorldCreate} before {@code readFromNBT} (the bridges loading saved tile entities do the same). */
    public final void mcc$worldCreate(World worldIn) {
        setWorldCreate(worldIn);
    }

    /** 1.12's tile entity logger (mods fetch it by reflection or method handle to report load failures). */
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger();

    /** Vanilla's own registration of a tile entity class under a name. */
    public static void register(String id, Class<? extends TileEntity> clazz) {
        if (id == null || clazz == null) return;
        REGISTRY.putObject(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id), clazz);
    }

    /** Tile entity classes by id. Mods that put into it directly (instead of {@link #register}) register the class too. */
    public static final legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespaced<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, Class<? extends TileEntity>> REGISTRY =
            new legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespaced<>() {
                @Override
                public synchronized void putObject(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation key, Class<? extends TileEntity> value) {
                    if (key == null || value == null) return;
                    super.putObject(key, value);
                    org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122.registerClass(value, key.toString());
                }
            };

    // the game's own. Not through register(): 1.12 ran this before any mod, when a mod's injection there had nothing to look at yet, and here the
    // class can be initialised in the middle of mod loading
    private static void mcc$own(String id, Class<? extends TileEntity> clazz) {
        REGISTRY.putObject(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id), clazz);
    }

    static {
        mcc$own("furnace", TileEntityFurnace.class);
        mcc$own("chest", TileEntityChest.class);
        mcc$own("ender_chest", TileEntityEnderChest.class);
        mcc$own("jukebox", legacyconnector.v1_12_2.net.minecraft.block.BlockJukebox.TileEntityJukebox.class);
        mcc$own("dispenser", TileEntityDispenser.class);
        mcc$own("dropper", TileEntityDropper.class);
        mcc$own("sign", TileEntitySign.class);
        mcc$own("mob_spawner", TileEntityMobSpawner.class);
        mcc$own("noteblock", TileEntityNote.class);
        mcc$own("piston", TileEntityPiston.class);
        mcc$own("enchanting_table", TileEntityEnchantmentTable.class);
        mcc$own("end_portal", TileEntityEndPortal.class);
        mcc$own("beacon", TileEntityBeacon.class);
        mcc$own("skull", TileEntitySkull.class);
        mcc$own("daylight_detector", TileEntityDaylightDetector.class);
        mcc$own("hopper", TileEntityHopper.class);
        mcc$own("comparator", TileEntityComparator.class);
        mcc$own("flower_pot", TileEntityFlowerPot.class);
        mcc$own("banner", TileEntityBanner.class);
        mcc$own("structure_block", TileEntityStructure.class);
        mcc$own("end_gateway", TileEntityEndGateway.class);
        mcc$own("command_block", TileEntityCommandBlock.class);
        mcc$own("shulker_box", TileEntityShulkerBox.class);
        mcc$own("bed", TileEntityBed.class);
        mcc$own("brewing_stand", TileEntityBrewingStand.class);
    }

    /** Places a legacy view of a game block entity at its world and position (see {@code TileViews1122}). */
    public void mcc$bind(World worldIn, BlockPos posIn, net.minecraft.world.level.block.entity.BlockEntity host) {
        this.world = worldIn;
        this.pos = posIn;
        this.mcc$host = host;
    }

    /**
     * A mod set this tile entity on a block of the game: from here on it shows that one's block entity, which has taken over what it held, and no longer
     * the one it was read from. A class that keeps its block entity, or something of it, in fields of its own changes them here.
     */
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        mcc$host = be;
    }

    // ------------------------------------------------------------------ capabilities

    /** What AttachCapabilitiesEvent attached (Forge gathered it in the constructor; here on first use). Null until then. */
    private volatile java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, ICapabilityProvider> mcc$caps;

    /**
     * Posts {@code AttachCapabilitiesEvent<TileEntity>} once and returns what handlers attached. Mods attach capabilities to tile entities
     * this way (OpenComputers' network node: without it, cases, screens and cables never found each other's nodes and did not connect).
     */
    private java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, ICapabilityProvider> mcc$caps() {
        var caps = mcc$caps;
        if (caps != null) return caps;
        synchronized (this) {
            if (mcc$caps != null) return mcc$caps;
            caps = new java.util.LinkedHashMap<>();
            var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            if (bus.mcc$hasListeners(legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent.TileEntity.class)) {
                legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side side = world == null ? null
                        : world.isRemote ? legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.CLIENT
                        : legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.SERVER;
                var previousSide = legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler.mcc$enterEffectiveSide(side);
                try {
                    var event = new legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent.TileEntity(this);
                    bus.post(event);
                    caps.putAll(event.getCapabilities());
                } catch (RuntimeException | LinkageError e) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").warn("Attaching capabilities to {} failed: {}", getClass().getName(), e.toString());
                } finally {
                    legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler.mcc$restoreEffectiveSide(previousSide);
                }
            }
            mcc$caps = caps;
            return caps;
        }
    }

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        for (ICapabilityProvider p : mcc$caps().values()) {
            if (p.hasCapability(capability, facing)) return true;
        }
        return mcc$oldFluids(capability, facing) != null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        for (ICapabilityProvider p : mcc$caps().values()) {
            T t = p.getCapability(capability, facing);
            if (t != null) return t;
        }
        return (T) mcc$oldFluids(capability, facing);
    }

    /** A tile of Minecraft 1.8 to 1.10 that implements the side-aware {@code fluids.IFluidHandler} answers the fluid handler capability through a view of it. */
    private Object mcc$oldFluids(Capability<?> capability, EnumFacing facing) {
        if (!(this instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.IFluidHandler)) return null;
        if (capability == null || capability != legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return null;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.OldFluidHandlers1122.of(this, facing);
    }

    /** What mods keep on a view of one of the game's block entities: their attached capabilities' data and {@code getTileData()}. */
    public final NBTTagCompound mcc$saveAttached() {
        NBTTagCompound tag = new NBTTagCompound();
        if (customTileData != null && !customTileData.getKeySet().isEmpty()) tag.setTag("ForgeData", customTileData);
        mcc$writeCaps(tag);
        return tag;
    }

    public final void mcc$loadAttached(NBTTagCompound tag) {
        if (tag.hasKey("ForgeData", 10)) this.customTileData = tag.getCompoundTag("ForgeData");
        if (tag.hasKey("ForgeCaps", 10)) mcc$readCaps(tag.getCompoundTag("ForgeCaps"));
    }

    /** What a capability or property could not read, saved again as it was. */
    private final org.kylebeep.legacyconnector.core.UnreadData mcc$unread = new org.kylebeep.legacyconnector.core.UnreadData();

    private static net.minecraft.nbt.Tag mcc$saved(legacyconnector.v1_12_2.net.minecraftforge.common.util.INBTSerializable<?> s) {
        var nbt = s.serializeNBT();
        return nbt == null ? null : nbt.mcc$modern();
    }

    /** What was read for a mod that is missing, written again as it was. */
    private net.minecraft.nbt.CompoundTag mcc$absent;

    /** Writes the serializable attached capabilities under "ForgeCaps" (1.12 layout). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void mcc$writeCaps(NBTTagCompound compound) {
        var attached = mcc$caps();
        if (attached.isEmpty() && mcc$absent == null) return;
        NBTTagCompound caps = new NBTTagCompound();
        if (mcc$absent != null) for (String name : mcc$absent.getAllKeys())
            caps.setTag(name, legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase.mcc$wrap(mcc$absent.get(name).copy(), null));
        attached.forEach((key, p) -> {
            if (!(p instanceof legacyconnector.v1_12_2.net.minecraftforge.common.util.INBTSerializable s)) return;
            try {
                var nbt = mcc$unread.write(key.toString(), () -> mcc$saved(s));
                if (nbt != null) caps.setTag(key.toString(), legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase.mcc$wrap(nbt, null));
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").warn("Saving capability {} of {} failed: {}", key, getClass().getName(), e.toString());
            }
        });
        if (!caps.getKeySet().isEmpty()) compound.setTag("ForgeCaps", caps);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void mcc$readCaps(NBTTagCompound caps) {
        var others = org.kylebeep.legacyconnector.core.AbsentModData.unattached(caps.mcc$modern(),
                mcc$caps().keySet().stream().map(Object::toString).toList());
        mcc$absent = others.isEmpty() ? null : others;
        mcc$caps().forEach((key, p) -> {
            if (!(p instanceof legacyconnector.v1_12_2.net.minecraftforge.common.util.INBTSerializable s)) return;
            if (!caps.hasKey(key.toString())) {
                mcc$unread.forget(key.toString());
                return;
            }
            var saved = caps.getTag(key.toString());
            Throwable e = mcc$unread.read(key.toString(), saved.mcc$modern(), () -> s.deserializeNBT(saved), () -> mcc$saved(s));
            if (e != null) org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").warn("Loading capability {} of {} failed: {}", key, getClass().getName(), e.toString());
        });
    }

    /** Adds the tile entity's name and its block to a crash report section. */
    public void addInfoToCrashReport(legacyconnector.v1_12_2.net.minecraft.crash.CrashReportCategory reportCategory) {
        reportCategory.addDetail("Name", () -> getKey(getClass()) + " // " + getClass().getCanonicalName());
        if (world != null) {
            legacyconnector.v1_12_2.net.minecraft.crash.CrashReportCategory.addBlockInfo(reportCategory, pos, getBlockType(), getBlockMetadata());
            reportCategory.addDetail("Actual block", () -> String.valueOf(world.getBlockState(pos)));
        }
    }

    /** 1.8: a tile entity from saved data, its world set later. */
    public static TileEntity createAndLoadEntity(NBTTagCompound compound) {
        return create(null, compound);
    }
}
