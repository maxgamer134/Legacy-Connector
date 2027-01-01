package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityPiston;
import legacyconnector.v1_12_2.net.minecraft.util.ITickable;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.core.HostedMovingPiston;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;

/**
 * The tile entity a 1.12.2 mod sets at the vanilla moving block. The game's moving block has no block entity until one is set, so a mod's tile entity had
 * nothing to go into and the block it carried was lost. 1.12.2's own {@code TileEntityPiston} becomes the game's; one of the mod's own (a subclass, or a tile
 * entity that is no moving piston at all) stays the mod's object in here, as {@code LegacyMovingPiston1710} does for 1.7.10.
 */
public final class LegacyMovingPiston1122 extends HostedMovingPiston {
    private final TileEntity legacy;
    private boolean unloaded;

    public LegacyMovingPiston1122(BlockPos pos, BlockState state, TileEntity legacy) {
        super(pos, state, moved(legacy), direction(legacy), !(legacy instanceof TileEntityPiston p) || p.isExtending(),
                legacy instanceof TileEntityPiston q && q.shouldPistonHeadBeRendered());
        this.legacy = legacy;
    }

    public TileEntity legacy() {
        return legacy;
    }

    /** {@code World.setTileEntity} at a moving block; false when there is none. */
    public static boolean put(World world, BlockPos at, TileEntity tile) {
        Level live = world.mcc$liveLevel();
        if (live == null) return false;
        BlockState there = org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(live, at).getBlockState(at);
        if (!(there.getBlock() instanceof MovingPistonBlock)) return false;
        var old = live.getBlockEntity(at);
        if (old instanceof LegacyMovingPiston1122 own && own.legacy == tile) return true;
        var made = host(at, there, tile, live.registryAccess());
        if (made == null) return false;
        tile.setWorld(world);
        tile.setPos(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(at.getX(), at.getY(), at.getZ()));
        if (made != old) live.setBlockEntity(made);
        if (tile instanceof TileEntityPiston && !(made instanceof LegacyMovingPiston1122)) {
            TileViews1122.shows(world, made, tile);
        }
        return true;
    }

    /** The block entity that stands for the tile entity at a moving block, or null when the tile entity carries nothing. */
    static PistonMovingBlockEntity host(BlockPos at, BlockState there, TileEntity tile, net.minecraft.core.HolderLookup.Provider registries) {
        if (tile.getClass() == TileEntityPiston.class) return ((TileEntityPiston) tile).mcc$toModern(at, there, registries);
        return new LegacyMovingPiston1122(at, there, tile);
    }

    static LegacyMovingPiston1122 read(BlockPos at, BlockState there, net.minecraft.nbt.CompoundTag tag) {
        try {
            TileEntity tile = TileEntityBridge1122.createAndLoad(null, null, null, new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag));
            return tile == null ? null : new LegacyMovingPiston1122(at, there, tile);
        } catch (RuntimeException | LinkageError failure) {
            return LegacyCall.failed("TileEntity.readFromNBT", tag.getString("id"), failure, null);
        }
    }

    @Override
    protected String version() {
        return "1.12.2";
    }

    @Override
    protected net.minecraft.nbt.CompoundTag write() {
        try {
            return legacy.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()).mcc$modern();
        } catch (RuntimeException | LinkageError failure) {
            return LegacyCall.failed("TileEntity.writeToNBT", legacy, failure, null);
        }
    }

    /** One read with its chunk gets the world then. */
    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        if (legacy.getWorld() == null) legacy.setWorld(WorldBridge1122.wrap(level));
    }

    @Override
    public void legacyTick(Level level) {
        if (legacy.isInvalid() || !(legacy instanceof ITickable ticks)) return;
        try {
            ticks.update();
        } catch (RuntimeException | LinkageError failure) {
            LegacyCall.failed("TileEntity.update", legacy, failure, null);
        }
    }

    /** What the mod's tile entity says it collides with, which leaves out the entity it is pushing. */
    @Override
    public VoxelShape getCollisionShape(BlockGetter getter, BlockPos at) {
        World world = legacy.getWorld();
        if (!(legacy instanceof TileEntityPiston piston) || world == null) return super.getCollisionShape(getter, at);
        try {
            List<AxisAlignedBB> boxes = new ArrayList<>();
            var p = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(at.getX(), at.getY(), at.getZ());
            piston.addCollissionAABBs(world, p, new AxisAlignedBB(p).grow(3.0D), boxes, null);
            VoxelShape shape = Shapes.empty();
            for (AxisAlignedBB b : boxes) shape = Shapes.or(shape, org.kylebeep.legacyconnector.core.FlatBoxes.collision(b.mcc$modern().move(-at.getX(), -at.getY(), -at.getZ())));
            return shape;
        } catch (RuntimeException | LinkageError failure) {
            return LegacyCall.failed("TileEntityPiston.addCollissionAABBs", legacy, failure, Shapes.empty());
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        unloaded = true;
        try {
            legacy.onChunkUnload();
        } catch (RuntimeException | LinkageError failure) {
            LegacyCall.failed("TileEntity.onChunkUnload", legacy, failure, null);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (unloaded || legacy.isInvalid()) return;
        try {
            legacy.invalidate();
        } catch (RuntimeException | LinkageError failure) {
            LegacyCall.failed("TileEntity.invalidate", legacy, failure, null);
        }
    }

    private static BlockState moved(TileEntity tile) {
        try {
            if (tile instanceof TileEntityPiston piston && piston.getPistonState() != null) return StatesBridge1122.toModern(piston.getPistonState());
        } catch (RuntimeException | LinkageError ignored) {
            // the mod's getter needs its world: none yet
        }
        return Blocks.AIR.defaultBlockState();
    }

    private static Direction direction(TileEntity tile) {
        return tile instanceof TileEntityPiston piston && piston.getFacing() != null ? Direction.from3DDataValue(piston.getFacing().getIndex()) : Direction.UP;
    }
}
