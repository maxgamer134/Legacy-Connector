package legacyconnector.v1_12_2.net.minecraft.tileentity;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockPistonBase;
import legacyconnector.v1_12_2.net.minecraft.block.BlockPistonExtension;
import legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.MoverType;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ITickable;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

/**
 * 1.12.2's moving block of a piston: the block moved, the direction, whether it extends and the progress. A moving block of the game is
 * seen through a view of it (renderers of mods' blocks and movement checks read it); a legacy one advances by half a block a tick and takes the
 * entities in its way along.
 */
public class TileEntityPiston extends TileEntity implements ITickable {
    private IBlockState pistonState;
    private EnumFacing pistonFacing;
    private boolean extending;
    private boolean shouldHeadBeRendered;
    private float progress;
    private float lastProgress;
    private net.minecraft.world.level.block.piston.PistonMovingBlockEntity mcc$moving;
    /** The direction an entity is being pushed in: it does not collide with the block that pushes it. */
    private static final ThreadLocal<EnumFacing> MOVING_ENTITY = new ThreadLocal<>();

    public TileEntityPiston() {
        this.mcc$moving = null;
    }

    public TileEntityPiston(IBlockState pistonStateIn, EnumFacing pistonFacingIn, boolean extendingIn, boolean shouldHeadBeRenderedIn) {
        this.mcc$moving = null;
        this.pistonState = pistonStateIn;
        this.pistonFacing = pistonFacingIn;
        this.extending = extendingIn;
        this.shouldHeadBeRendered = shouldHeadBeRenderedIn;
    }

    /** A view of a game moving block. */
    public TileEntityPiston(net.minecraft.world.level.block.piston.PistonMovingBlockEntity moving) {
        this.mcc$moving = moving;
    }

    public IBlockState getPistonState() {
        return mcc$moving != null ? StatesBridge1122.toLegacy(mcc$moving.getMovedState()) : pistonState;
    }

    public boolean isExtending() {
        return mcc$moving != null ? mcc$moving.isExtending() : extending;
    }

    public EnumFacing getFacing() {
        return mcc$moving != null ? EnumFacing.byIndex(mcc$moving.getDirection().get3DDataValue()) : pistonFacing;
    }

    public boolean shouldPistonHeadBeRendered() {
        return mcc$moving != null ? mcc$moving.isSourcePiston() : shouldHeadBeRendered;
    }

    public float getProgress(float ticks) {
        if (mcc$moving != null) return mcc$moving.getProgress(ticks);
        if (ticks > 1.0F) ticks = 1.0F;
        return lastProgress + (progress - lastProgress) * ticks;
    }

    private float getExtendedProgress(float p) {
        return isExtending() ? p - 1.0F : 1.0F - p;
    }

    public float getOffsetX(float ticks) {
        if (mcc$moving != null) return mcc$moving.getXOff(ticks);
        return (float) pistonFacing.getXOffset() * getExtendedProgress(getProgress(ticks));
    }

    public float getOffsetY(float ticks) {
        if (mcc$moving != null) return mcc$moving.getYOff(ticks);
        return (float) pistonFacing.getYOffset() * getExtendedProgress(getProgress(ticks));
    }

    public float getOffsetZ(float ticks) {
        if (mcc$moving != null) return mcc$moving.getZOff(ticks);
        return (float) pistonFacing.getZOffset() * getExtendedProgress(getProgress(ticks));
    }

    /** Set in the world it is the game's moving block from there on: this object stays its view. */
    public net.minecraft.world.level.block.piston.PistonMovingBlockEntity mcc$toModern(net.minecraft.core.BlockPos at, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.core.HolderLookup.Provider registries) {
        if (mcc$moving != null && mcc$moving.getBlockPos().equals(at) && !mcc$moving.isRemoved()) return mcc$moving;
        IBlockState carried = getPistonState();
        EnumFacing facing = getFacing();
        if (carried == null || facing == null) return null;
        var made = new net.minecraft.world.level.block.piston.PistonMovingBlockEntity(at, state, StatesBridge1122.toModern(carried),
                net.minecraft.core.Direction.from3DDataValue(facing.getIndex()), isExtending(), shouldPistonHeadBeRendered());
        float under = getProgress(0.0F);
        if (under > 0.0F && registries != null) {
            var tag = made.saveCustomOnly(registries);
            tag.putFloat("progress", under);
            made.loadCustomOnly(tag, registries);
        }
        return made;
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity moving)) return;
        mcc$become(moving);
    }

    public void mcc$become(net.minecraft.world.level.block.piston.PistonMovingBlockEntity moving) {
        this.mcc$moving = moving;
    }

    @Override
    public int getBlockMetadata() {
        return 0;
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        return writeToNBT(new NBTTagCompound());
    }

    /** Where the block is between the last tick and this one, relative to its position. */
    public AxisAlignedBB getAABB(IBlockAccess world, BlockPos at) {
        return getAABB(world, at, getProgress(1.0F)).union(getAABB(world, at, getProgress(0.0F)));
    }

    public AxisAlignedBB getAABB(IBlockAccess world, BlockPos at, float p) {
        p = getExtendedProgress(p);
        EnumFacing facing = getFacing();
        return getCollisionRelatedBlockState().getBoundingBox(world, at).offset(p * facing.getXOffset(), p * facing.getYOffset(), p * facing.getZOffset());
    }

    /** The head of a piston that retracts, else the block carried. */
    private IBlockState getCollisionRelatedBlockState() {
        IBlockState carried = getPistonState();
        if (isExtending() || !shouldPistonHeadBeRendered()) return carried;
        return Blocks.PISTON_HEAD.getDefaultState()
                .withProperty(BlockPistonExtension.TYPE, carried.getBlock() == Blocks.STICKY_PISTON ? BlockPistonExtension.EnumPistonType.STICKY : BlockPistonExtension.EnumPistonType.DEFAULT)
                .withProperty(BlockPistonExtension.FACING, carried.getValue(BlockPistonBase.FACING));
    }

    /** Entities in the way of the block are moved along; a sticky one (slime) gives them its speed. */
    private void moveCollidedEntities(float to) {
        EnumFacing way = extending ? pistonFacing : pistonFacing.getOpposite();
        double step = to - progress;
        List<AxisAlignedBB> boxes = new ArrayList<>();
        getCollisionRelatedBlockState().addCollisionBoxToList(world, BlockPos.ORIGIN, new AxisAlignedBB(BlockPos.ORIGIN), boxes, null, true);
        if (boxes.isEmpty()) return;
        AxisAlignedBB all = moveByPositionAndProgress(getMinMaxPiecesAABB(boxes));
        List<?> entities = world.getEntitiesWithinAABBExcludingEntity(null, getMovementArea(all, way, step).union(all));
        if (entities.isEmpty()) return;
        boolean sticky = pistonState.getBlock().isStickyBlock(pistonState);
        for (int i = 0; i < entities.size(); ++i) {
            Entity entity = (Entity) entities.get(i);
            if (entity.getPushReaction() == EnumPushReaction.IGNORE) continue;
            if (sticky) {
                switch (way.getAxis()) {
                    case X -> Entity.mcc$set$motionX(entity, way.getXOffset());
                    case Y -> Entity.mcc$set$motionY(entity, way.getYOffset());
                    case Z -> Entity.mcc$set$motionZ(entity, way.getZOffset());
                }
            }
            double far = 0.0D;
            for (AxisAlignedBB piece : boxes) {
                AxisAlignedBB area = getMovementArea(moveByPositionAndProgress(piece), way, step);
                AxisAlignedBB box = entity.getEntityBoundingBox();
                if (area.intersects(box)) {
                    far = Math.max(far, getMovement(area, way, box));
                    if (far >= step) break;
                }
            }
            if (far <= 0.0D) continue;
            far = Math.min(far, step) + 0.01D;
            push(entity, way, way, far);
            if (!extending && shouldHeadBeRendered) fixEntityWithinPistonBase(entity, way, step);
        }
    }

    private static void push(Entity entity, EnumFacing blockWay, EnumFacing way, double far) {
        MOVING_ENTITY.set(blockWay);
        try {
            entity.move(MoverType.PISTON, far * way.getXOffset(), far * way.getYOffset(), far * way.getZOffset());
        } finally {
            MOVING_ENTITY.remove();
        }
    }

    private static AxisAlignedBB getMinMaxPiecesAABB(List<AxisAlignedBB> pieces) {
        double x0 = 0.0D, y0 = 0.0D, z0 = 0.0D, x1 = 1.0D, y1 = 1.0D, z1 = 1.0D;
        for (AxisAlignedBB b : pieces) {
            x0 = Math.min(b.minX, x0);
            y0 = Math.min(b.minY, y0);
            z0 = Math.min(b.minZ, z0);
            x1 = Math.max(b.maxX, x1);
            y1 = Math.max(b.maxY, y1);
            z1 = Math.max(b.maxZ, z1);
        }
        return new AxisAlignedBB(x0, y0, z0, x1, y1, z1);
    }

    /** How far an entity has to go to be out of the area. */
    private static double getMovement(AxisAlignedBB area, EnumFacing way, AxisAlignedBB entity) {
        boolean positive = way.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE;
        return switch (way.getAxis()) {
            case X -> positive ? area.maxX - entity.minX : entity.maxX - area.minX;
            case Z -> positive ? area.maxZ - entity.minZ : entity.maxZ - area.minZ;
            default -> positive ? area.maxY - entity.minY : entity.maxY - area.minY;
        };
    }

    private AxisAlignedBB moveByPositionAndProgress(AxisAlignedBB box) {
        double p = getExtendedProgress(progress);
        return box.offset(pos.getX() + p * pistonFacing.getXOffset(), pos.getY() + p * pistonFacing.getYOffset(), pos.getZ() + p * pistonFacing.getZOffset());
    }

    /** What the face of the box in front sweeps over in this step. */
    private static AxisAlignedBB getMovementArea(AxisAlignedBB b, EnumFacing way, double step) {
        double d = step * way.getAxisDirection().getOffset();
        double from = Math.min(d, 0.0D);
        double to = Math.max(d, 0.0D);
        return switch (way) {
            case WEST -> new AxisAlignedBB(b.minX + from, b.minY, b.minZ, b.minX + to, b.maxY, b.maxZ);
            case EAST -> new AxisAlignedBB(b.maxX + from, b.minY, b.minZ, b.maxX + to, b.maxY, b.maxZ);
            case DOWN -> new AxisAlignedBB(b.minX, b.minY + from, b.minZ, b.maxX, b.minY + to, b.maxZ);
            case NORTH -> new AxisAlignedBB(b.minX, b.minY, b.minZ + from, b.maxX, b.maxY, b.minZ + to);
            case SOUTH -> new AxisAlignedBB(b.minX, b.minY, b.maxZ + from, b.maxX, b.maxY, b.maxZ + to);
            default -> new AxisAlignedBB(b.minX, b.maxY + from, b.minZ, b.maxX, b.maxY + to, b.maxZ);
        };
    }

    /** One that the head of a retracting piston would push into the piston itself goes back out of it. */
    private void fixEntityWithinPistonBase(Entity entity, EnumFacing way, double step) {
        AxisAlignedBB box = entity.getEntityBoundingBox();
        AxisAlignedBB base = Block.FULL_BLOCK_AABB.offset(pos);
        if (!box.intersects(base)) return;
        EnumFacing back = way.getOpposite();
        double whole = getMovement(base, back, box) + 0.01D;
        double part = getMovement(base, back, box.intersect(base)) + 0.01D;
        if (Math.abs(whole - part) < 0.01D) push(entity, way, back, Math.min(whole, step) + 0.01D);
    }

    /** The boxes the block in motion (and the piston a head goes back into) has at its position, in world coordinates. */
    public void addCollissionAABBs(World worldIn, BlockPos at, AxisAlignedBB entityBox, List<AxisAlignedBB> boxes, Entity entity) {
        IBlockState carried = getPistonState();
        boolean out = isExtending(), source = shouldPistonHeadBeRendered();
        EnumFacing facing = getFacing();
        if (!out && source) carried.withProperty(BlockPistonBase.EXTENDED, true).addCollisionBoxToList(worldIn, at, entityBox, boxes, entity, false);
        float now = getProgress(1.0F);
        EnumFacing pushed = MOVING_ENTITY.get();
        if (now < 1.0D && pushed == (out ? facing : facing.getOpposite())) return;
        int before = boxes.size();
        IBlockState solid = carried;
        if (source) {
            solid = Blocks.PISTON_HEAD.getDefaultState().withProperty(BlockPistonExtension.FACING, facing).withProperty(BlockPistonExtension.SHORT, out != 1.0F - now < 0.25F);
        }
        float p = getExtendedProgress(now);
        double x = facing.getXOffset() * p, y = facing.getYOffset() * p, z = facing.getZOffset() * p;
        solid.addCollisionBoxToList(worldIn, at, entityBox.offset(-x, -y, -z), boxes, entity, true);
        for (int i = before; i < boxes.size(); ++i) boxes.set(i, boxes.get(i).offset(x, y, z));
    }

    public static void registerFixesPiston(legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer fixer) {}

    /** The moving block is still there (nothing else was put in its place). */
    private boolean mcc$still() {
        return pistonState != null && world.getBlockState(pos).getBlock() == Blocks.PISTON_EXTENSION;
    }

    /** Finishes the move: the moved block is put in place. */
    public void clearPistonTileEntity() {
        if (mcc$moving != null) {
            mcc$moving.finalTick();
            return;
        }
        if (lastProgress < 1.0F && world != null) {
            progress = 1.0F;
            lastProgress = progress;
            world.removeTileEntity(pos);
            invalidate();
            if (mcc$still()) {
                // coremod hook site (no-op unless listed)
                if (!org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.legacyPistonSetBlock(world, pos, pistonState, 3)) world.setBlockState(pos, pistonState, 3);
                // coremod hook site (no-op unless listed)
                org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.legacyPiston(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.PISTON_PLACED, this);
                world.neighborChanged(pos, pistonState.getBlock(), pos);
            }
        }
    }

    @Override
    public void update() {
        if (mcc$moving != null) return; // the game's moving block: its tick is the hook place (PistonMovingGame1122Mixin)
        // coremod hook site (no-op unless listed)
        org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.legacyPiston(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.PISTON_TICK, this);
        lastProgress = progress;
        if (lastProgress >= 1.0F) {
            if (world == null) return;
            world.removeTileEntity(pos);
            invalidate();
            if (mcc$still()) {
                // coremod hook site (no-op unless listed)
                org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.legacyPistonFinishing(world, pos);
                // coremod hook site (no-op unless listed)
                if (!org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.legacyPistonSetBlock(world, pos, pistonState, 3)) world.setBlockState(pos, pistonState, 3);
                // coremod hook site (no-op unless listed)
                org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.legacyPiston(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.PISTON_PLACED, this);
                world.neighborChanged(pos, pistonState.getBlock(), pos);
            }
        } else {
            float to = progress + 0.5F;
            if (world != null && pistonState != null && pistonFacing != null) moveCollidedEntities(to);
            progress = Math.min(1.0F, to);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        pistonState = Block.getBlockById(compound.getInteger("blockId")).getStateFromMeta(compound.getInteger("blockData"));
        pistonFacing = EnumFacing.byIndex(compound.getInteger("facing"));
        progress = compound.getFloat("progress");
        lastProgress = progress;
        extending = compound.getBoolean("extending");
        shouldHeadBeRendered = compound.getBoolean("source");
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        IBlockState carried = getPistonState();
        if (carried != null) {
            compound.setInteger("blockId", Block.getIdFromBlock(carried.getBlock()));
            compound.setInteger("blockData", carried.getBlock().getMetaFromState(carried));
        }
        EnumFacing facing = getFacing();
        if (facing != null) compound.setInteger("facing", facing.getIndex());
        compound.setFloat("progress", getProgress(0.0F));
        compound.setBoolean("extending", isExtending());
        compound.setBoolean("source", shouldPistonHeadBeRendered());
        return compound;
    }
}
