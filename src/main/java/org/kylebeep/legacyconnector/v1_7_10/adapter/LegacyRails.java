package org.kylebeep.legacyconnector.v1_7_10.adapter;

import javax.annotation.Nullable;
import legacyconnector.v1_7_10.net.minecraft.block.BlockRailBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.RailShape;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * What a mod's track ({@link LegacyRailBlockAdapter}) answers as a modern rail, from its legacy {@code BlockRailBase}: the shape a cart follows
 * (Forge's {@code getBasicRailMetadata}, which may depend on the cart: switch tracks), the top speed ({@code getRailMaxSpeed}), the pass
 * callback (boosters, detectors, launchers: {@code onMinecartPass}), flexibility and slopes. 1.7.10's track metadata 0-9 is {@link RailShape}'s
 * order, with bit 8 the powered flag of tracks that cannot curve; the shape property of the state follows the metadata, and a shape vanilla's
 * rail logic gives the track (a vanilla rail connecting to it) is written back to its metadata.
 */
public final class LegacyRails {
    private LegacyRails() {
    }

    /** The shape property of every legacy track's states (all ten shapes; tracks that cannot curve never take a curve). */
    public static final EnumProperty<RailShape> SHAPE = RailBlock.SHAPE;

    private static final RailShape[] SHAPES = RailShape.values();

    /** Whether the legacy track cannot curve (1.7.10's {@code isPowered()}: powered, detector and activator rails and their kind). */
    static boolean straight(legacyconnector.v1_7_10.net.minecraft.block.Block legacy) {
        try {
            return legacy instanceof BlockRailBase rail && rail.isPowered();
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isPowered", legacy, e, null);
            return false;
        }
    }

    static boolean isCurve(RailShape shape) {
        return shape.ordinal() >= 6;
    }

    /** The shape a track's metadata stands for (without the powered bit of a straight track). */
    private static RailShape shapeOfMeta(BlockRailBase rail, int meta) {
        int basic = straight(rail) ? meta & 7 : meta;
        return basic >= 0 && basic < SHAPES.length ? SHAPES[basic] : RailShape.NORTH_SOUTH;
    }

    /** The state with its shape set from its metadata. */
    static BlockState synced(BlockRailBase rail, BlockState state) {
        if (!state.hasProperty(SHAPE)) return state;
        RailShape shape = shapeOfMeta(rail, LegacyBlockAdapter.metaOf(state));
        return state.getValue(SHAPE) == shape ? state : state.setValue(SHAPE, shape);
    }

    /**
     * A state change that set the track's shape without its metadata (vanilla's rail logic connecting a vanilla rail to the track): the metadata
     * takes the shape, keeping the powered bit, so the legacy code sees the track as it now lies. True when the block was set again.
     */
    static boolean syncMetaToShape(LegacyRailBlockAdapter host, BlockState state, Level level, BlockPos pos, BlockState old) {
        if (level.isClientSide() || old.getBlock() != state.getBlock() || !state.hasProperty(SHAPE)) return false;
        BlockRailBase rail = (BlockRailBase) host.legacy();
        int meta = LegacyBlockAdapter.metaOf(state);
        RailShape shape = state.getValue(SHAPE);
        if (shape == shapeOfMeta(rail, meta)) return false;
        boolean straight = straight(rail);
        if (straight && isCurve(shape)) return false;
        int updated = shape.ordinal() | (straight ? meta & 8 : 0);
        level.setBlock(pos, host.stateForMeta(updated), 2);
        return true;
    }

    @Nullable
    private static EntityMinecart cart(@Nullable AbstractMinecart cart) {
        return cart != null && EntityBridge.wrap(cart) instanceof EntityMinecart legacy ? legacy : null;
    }

    static RailShape shape(BlockRailBase rail, BlockState state, BlockGetter level, BlockPos pos, @Nullable AbstractMinecart cart) {
        if (level instanceof LevelAccessor accessor) {
            try {
                int basic = rail.getBasicRailMetadata(World.mcc$wrap(accessor), cart(cart), pos.getX(), pos.getY(), pos.getZ());
                if (basic >= 0 && basic < SHAPES.length) return SHAPES[basic];
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("getBasicRailMetadata", rail, e, null);
            }
        }
        return state.hasProperty(SHAPE) ? state.getValue(SHAPE) : shapeOfMeta(rail, LegacyBlockAdapter.metaOf(state));
    }

    static float maxSpeed(BlockRailBase rail, Level level, BlockPos pos, AbstractMinecart cart) {
        try {
            return rail.getRailMaxSpeed(World.mcc$wrap(level), cart(cart), pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getRailMaxSpeed", rail, e, null);
            return 0.4F;
        }
    }

    static void pass(BlockRailBase rail, Level level, BlockPos pos, AbstractMinecart cart) {
        try {
            rail.onMinecartPass(World.mcc$wrap(level), cart(cart), pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onMinecartPass", rail, e, null);
        }
    }

    static boolean flexible(BlockRailBase rail, BlockGetter level, BlockPos pos) {
        if (!(level instanceof LevelAccessor accessor)) return !straight(rail);
        try {
            return rail.isFlexibleRail(World.mcc$wrap(accessor), pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isFlexibleRail", rail, e, null);
            return !straight(rail);
        }
    }

    static boolean slopes(BlockRailBase rail, BlockGetter level, BlockPos pos) {
        if (!(level instanceof LevelAccessor accessor)) return true;
        try {
            return rail.canMakeSlopes(World.mcc$wrap(accessor), pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canMakeSlopes", rail, e, null);
            return true;
        }
    }

    /** {@code CoremodSitesWorld.RAIL_POWERED} / {@code RAIL_DEPOWERED}: a cart's "boost" or "brake" flag on a track after coremod hooks. */
    public static boolean railFlag(CoremodSites.Site site, AbstractMinecart cart, BlockPos pos, BlockState state, boolean flag) {
        if (!site.active() || cart.level().isClientSide()) return flag;
        Object legacyCart = EntityBridge.wrap(cart);
        Object block = BlockBridge.legacyBlock(state);
        if (legacyCart == null || block == null) return flag;
        Object[] a = site.answer(legacyCart, pos.getX(), pos.getY(), pos.getZ(), block, flag);
        return a != null && a[0] instanceof Boolean b ? b : flag;
    }
}
