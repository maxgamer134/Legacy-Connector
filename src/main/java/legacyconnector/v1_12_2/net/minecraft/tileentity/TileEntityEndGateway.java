package legacyconnector.v1_12_2.net.minecraft.tileentity;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;

/** 1.12.2's end gateway: where it sends entities. A gateway of the game is seen through a view that sets the modern gateway's exit. */
public class TileEntityEndGateway extends TileEntityEndPortal implements legacyconnector.v1_12_2.net.minecraft.util.ITickable {
    private BlockPos exitPortal;
    private boolean exactTeleport;
    private long age;
    private int teleportCooldown;
    private net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity mcc$gateway;

    public TileEntityEndGateway() {
        this.mcc$gateway = null;
    }

    /** A view of a game end gateway. */
    public TileEntityEndGateway(net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
        this.mcc$gateway = gateway;
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway)) return;
        mcc$gateway = gateway;
    }

    private net.minecraft.core.HolderLookup.Provider mcc$lookup() {
        return mcc$gateway.getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : mcc$gateway.getLevel().registryAccess();
    }

    /** The faces no solid block covers. */
    @Override
    public boolean shouldRenderFace(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        return world != null && getBlockType().getDefaultState().shouldSideBeRendered(world, getPos(), facing);
    }

    /** Sends entities to exactly this position (not the nearest safe spot). */
    public void setExactPosition(BlockPos p_190603_1_) {
        exactTeleport = true;
        exitPortal = p_190603_1_;
        if (mcc$gateway != null && p_190603_1_ != null) {
            mcc$gateway.setExitPosition(new net.minecraft.core.BlockPos(p_190603_1_.getX(), p_190603_1_.getY(), p_190603_1_.getZ()), true);
        }
        markDirty();
    }

    /** Sends the entity through the gateway to its exit, unless the gateway rests. */
    public void teleportEntity(Entity entityIn) {
        if (entityIn == null || world == null || world.isRemote || isCoolingDown()) return;
        teleportCooldown = 100;
        BlockPos target;
        if (mcc$gateway != null) {
            // the game's gateway looks for its exit itself
            var exit = world.mcc$level() instanceof net.minecraft.server.level.ServerLevel server ? mcc$gateway.getPortalPosition(server, mcc$gateway.getBlockPos()) : null;
            target = exit == null ? null : new BlockPos((int) Math.floor(exit.x), (int) Math.floor(exit.y), (int) Math.floor(exit.z));
        } else {
            if (exitPortal == null && legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$provider(world) instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldProviderEnd) findExitPortal();
            target = exitPortal == null || exactTeleport ? exitPortal : findExitPosition();
        }
        if (target != null) entityIn.setPositionAndUpdate(target.getX() + 0.5D, target.getY() + 0.5D, target.getZ() + 0.5D);
        triggerCooldown();
    }

    /** Every tick it ages, rests or takes what is in it through; every 2400 ticks it shows its beam. */
    @Override
    public void update() {
        if (mcc$gateway != null) {
            var level = mcc$gateway.getLevel();
            if (level == null) return;
            var at = mcc$gateway.getBlockPos();
            if (level.isClientSide) net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity.beamAnimationTick(level, at, mcc$gateway.getBlockState(), mcc$gateway);
            else net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity.portalTick(level, at, mcc$gateway.getBlockState(), mcc$gateway);
            return;
        }
        boolean spawning = isSpawning();
        boolean resting = isCoolingDown();
        ++age;
        if (resting) {
            --teleportCooldown;
        } else if (!world.isRemote) {
            java.util.List<Entity> inside = world.getEntitiesWithinAABB(Entity.class, new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(getPos()));
            if (!inside.isEmpty()) teleportEntity(inside.get(0));
            if (age % 2400L == 0L) triggerCooldown();
        }
        if (spawning != isSpawning() || resting != isCoolingDown()) markDirty();
    }

    public boolean isSpawning() {
        return mcc$gateway != null ? mcc$gateway.isSpawning() : age < 200L;
    }

    public boolean isCoolingDown() {
        return mcc$gateway != null ? mcc$gateway.isCoolingDown() : teleportCooldown > 0;
    }

    public float getSpawnPercent(float partialTicks) {
        return mcc$gateway != null ? mcc$gateway.getSpawnPercent(partialTicks) : net.minecraft.util.Mth.clamp((age + partialTicks) / 200.0F, 0.0F, 1.0F);
    }

    public float getCooldownPercent(float partialTicks) {
        return mcc$gateway != null ? mcc$gateway.getCooldownPercent(partialTicks) : 1.0F - net.minecraft.util.Mth.clamp((teleportCooldown - partialTicks) / 40.0F, 0.0F, 1.0F);
    }

    /** Rests for 40 ticks and shows it to the players. */
    public void triggerCooldown() {
        if (mcc$gateway != null) {
            var level = mcc$gateway.getLevel();
            if (level != null) net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity.triggerCooldown(level, mcc$gateway.getBlockPos(), mcc$gateway.getBlockState(), mcc$gateway);
            return;
        }
        if (world.isRemote) return;
        teleportCooldown = 40;
        world.addBlockEvent(getPos(), getBlockType(), 1, 0);
        markDirty();
    }

    @Override
    public boolean receiveClientEvent(int id, int type) {
        if (mcc$gateway != null) return mcc$gateway.triggerEvent(id, type);
        if (id != 1) return super.receiveClientEvent(id, type);
        teleportCooldown = 40;
        return true;
    }

    public int getParticleAmount() {
        int faces = 0;
        for (var side : legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.values()) if (shouldRenderFace(side)) ++faces;
        return faces;
    }

    private BlockPos findExitPosition() {
        return findHighestBlock(world, exitPortal, 5, false).up();
    }

    /** The first island 1024 blocks out from the middle of the End, with a gateway back above it; an island is made where there is none. */
    private void findExitPortal() {
        Vec3d out = new Vec3d(getPos().getX(), 0.0D, getPos().getZ()).normalize();
        Vec3d at = out.scale(1024.0D);
        for (int i = 16; getChunk(world, at).getTopFilledSegment() > 0 && i-- > 0; at = at.add(out.scale(-16.0D))) { }
        for (int i = 16; getChunk(world, at).getTopFilledSegment() == 0 && i-- > 0; at = at.add(out.scale(16.0D))) { }
        exitPortal = findSpawnpointInChunk(getChunk(world, at));
        if (exitPortal == null) {
            exitPortal = new BlockPos(at.x + 0.5D, 75.0D, at.z + 0.5D);
            new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenEndIsland().generate(world, new java.util.Random(exitPortal.toLong()), exitPortal);
        }
        exitPortal = findHighestBlock(world, exitPortal, 16, true).up(10);
        createExitPortal(exitPortal);
        markDirty();
    }

    private static legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk getChunk(legacyconnector.v1_12_2.net.minecraft.world.World world, Vec3d at) {
        return world.getChunk((int) Math.floor(at.x / 16.0D), (int) Math.floor(at.z / 16.0D));
    }

    private static BlockPos findHighestBlock(legacyconnector.v1_12_2.net.minecraft.world.World world, BlockPos around, int radius, boolean bedrockToo) {
        BlockPos best = null;
        for (int dx = -radius; dx <= radius; ++dx) {
            for (int dz = -radius; dz <= radius; ++dz) {
                if (dx == 0 && dz == 0 && !bedrockToo) continue;
                for (int y = 255; y > (best == null ? 0 : best.getY()); --y) {
                    BlockPos at = new BlockPos(around.getX() + dx, y, around.getZ() + dz);
                    var state = world.getBlockState(at);
                    if (state.isBlockNormalCube() && (bedrockToo || state.getBlock() != legacyconnector.v1_12_2.net.minecraft.init.Blocks.BEDROCK)) {
                        best = at;
                        break;
                    }
                }
            }
        }
        return best == null ? around : best;
    }

    /** The end stone with two free blocks above it that is nearest to the middle of the world, from height 30 up. */
    private static BlockPos findSpawnpointInChunk(legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk chunk) {
        BlockPos from = new BlockPos(chunk.x * 16, 30, chunk.z * 16);
        BlockPos to = new BlockPos(chunk.x * 16 + 15, chunk.getTopFilledSegment() + 15, chunk.z * 16 + 15);
        BlockPos best = null;
        double nearest = 0.0D;
        for (BlockPos at : BlockPos.getAllInBox(from, to)) {
            if (chunk.getBlockState(at).getBlock() != legacyconnector.v1_12_2.net.minecraft.init.Blocks.END_STONE) continue;
            if (chunk.getBlockState(at.up(1)).isBlockNormalCube() || chunk.getBlockState(at.up(2)).isBlockNormalCube()) continue;
            double distance = at.distanceSqToCenter(0.0D, 0.0D, 0.0D);
            if (best == null || distance < nearest) {
                best = at;
                nearest = distance;
            }
        }
        return best;
    }

    /** The gateway at the other end leads back here. */
    private void createExitPortal(BlockPos at) {
        new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenEndGateway().generate(world, new java.util.Random(), at);
        if (world.getTileEntity(at) instanceof TileEntityEndGateway other) other.mcc$leadTo(new BlockPos(getPos()));
        else org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gateway").warn("Couldn't save exit portal at {}", at);
    }

    private void mcc$leadTo(BlockPos exit) {
        exitPortal = exit;
        if (mcc$gateway != null) mcc$gateway.setExitPosition(exit.mcc$modern(), false);
        markDirty();
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound writeToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound compound) {
        super.writeToNBT(compound);
        if (mcc$gateway != null) {
            var saved = mcc$gateway.saveCustomOnly(mcc$lookup());
            compound.setLong("Age", saved.getLong("Age"));
            net.minecraft.nbt.NbtUtils.readBlockPos(saved, "exit_portal").ifPresent(exit -> compound.setTag("ExitPortal",
                    legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil.createPosTag(new BlockPos(exit.getX(), exit.getY(), exit.getZ()))));
            if (saved.getBoolean("ExactTeleport")) compound.setBoolean("ExactTeleport", true);
            return compound;
        }
        compound.setLong("Age", age);
        if (exitPortal != null) compound.setTag("ExitPortal", legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil.createPosTag(exitPortal));
        if (exactTeleport) compound.setBoolean("ExactTeleport", true);
        return compound;
    }

    @Override
    public void readFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound compound) {
        super.readFromNBT(compound);
        if (mcc$gateway != null) {
            if (!compound.hasKey("Age")) return;
            var saved = mcc$gateway.saveCustomOnly(mcc$lookup());
            saved.putLong("Age", compound.getLong("Age"));
            saved.putBoolean("ExactTeleport", compound.getBoolean("ExactTeleport"));
            mcc$gateway.loadCustomOnly(saved, mcc$lookup());
            if (!compound.hasKey("ExitPortal", 10)) return;
            BlockPos exit = legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil.getPosFromTag(compound.getCompoundTag("ExitPortal"));
            mcc$gateway.setExitPosition(new net.minecraft.core.BlockPos(exit.getX(), exit.getY(), exit.getZ()), compound.getBoolean("ExactTeleport"));
            return;
        }
        age = compound.getLong("Age");
        if (compound.hasKey("ExitPortal", 10)) exitPortal = legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil.getPosFromTag(compound.getCompoundTag("ExitPortal"));
        exactTeleport = compound.getBoolean("ExactTeleport");
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound getUpdateTag() {
        return writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() {
        return new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 8, getUpdateTag());
    }

    @Override
    public boolean mcc$loadsPacket(int type) {
        return type == 8;
    }
}
