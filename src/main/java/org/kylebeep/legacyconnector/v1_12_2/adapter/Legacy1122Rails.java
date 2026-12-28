package org.kylebeep.legacyconnector.v1_12_2.adapter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase;
import legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.EnumRailDirection;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.RailShape;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * What a mod's 1.12.2 track ({@link Legacy1122RailBlock}) answers as a modern rail, from its legacy {@code BlockRailBase}: the shape a cart
 * follows (Forge's {@code getRailDirection}, which may depend on the cart: switch tracks), the top speed ({@code getRailMaxSpeed}), the pass
 * callback (boosters, detectors, launchers: {@code onMinecartPass}), flexibility and slopes. A 1.12 track keeps its shape in its own
 * {@code EnumRailDirection} property ({@code getShapeProperty}), whose order is {@link RailShape}'s, packed into the metadata by the track's own
 * {@code getMetaFromState}; the shape property of the modern state follows the metadata, and a shape vanilla's rail logic gives the track (a
 * vanilla rail connecting to it) is written back to its metadata through the track's state.
 */
public final class Legacy1122Rails {
    private Legacy1122Rails() {
    }

    /** The shape property of every legacy track's states (all ten shapes; tracks that cannot curve never take a curve). */
    public static final EnumProperty<RailShape> SHAPE = RailBlock.SHAPE;

    private static final RailShape[] SHAPES = RailShape.values();
    /** The shape of each metadata value of a track (its state's shape property never depends on the world). */
    private static final Map<BlockRailBase, RailShape[]> BY_META = new ConcurrentHashMap<>();

    /** Whether the legacy track cannot curve (1.12's {@code isPowered}: powered, detector and activator rails and their kind). */
    static boolean straight(legacyconnector.v1_12_2.net.minecraft.block.Block legacy) {
        return legacy instanceof BlockRailBase rail && rail.mcc$isPowered();
    }

    static boolean isCurve(RailShape shape) {
        return shape.ordinal() >= 6;
    }

    private static RailShape modern(@Nullable EnumRailDirection direction) {
        if (direction == null) return null;
        int i = direction.getMetadata();
        return i >= 0 && i < SHAPES.length ? SHAPES[i] : null;
    }

    @Nullable
    private static IProperty<EnumRailDirection> shapeProperty(BlockRailBase rail) {
        try {
            return rail.getShapeProperty();
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getShapeProperty", rail, e, null);
            return null;
        }
    }

    /** The shape of a legacy state of the track (its shape property), or null when it has none. */
    @Nullable
    private static RailShape shapeOf(BlockRailBase rail, @Nullable IBlockState state) {
        IProperty<EnumRailDirection> property = shapeProperty(rail);
        if (state == null || property == null || !state.getPropertyKeys().contains(property)) return null;
        return modern(state.getValue(property));
    }

    /** The shape a track's metadata stands for. */
    static RailShape shapeOfMeta(BlockRailBase rail, int meta) {
        RailShape[] table = BY_META.get(rail);
        if (table == null) {
            table = new RailShape[16];
            for (int m = 0; m < 16; m++) {
                RailShape shape = null;
                try {
                    shape = shapeOf(rail, rail.getStateFromMeta(m));
                } catch (RuntimeException | LinkageError e) {
                    LegacyCall.failed("getStateFromMeta", rail, e, null);
                }
                table[m] = shape != null ? shape : RailShape.NORTH_SOUTH;
            }
            BY_META.put(rail, table);
        }
        return table[meta & 15];
    }

    /** The state with its shape set from its metadata. */
    static BlockState synced(BlockRailBase rail, BlockState state) {
        if (!state.hasProperty(SHAPE) || !state.hasProperty(Legacy1122Block.META)) return state;
        RailShape shape = shapeOfMeta(rail, state.getValue(Legacy1122Block.META));
        return state.getValue(SHAPE) == shape ? state : state.setValue(SHAPE, shape);
    }

    /**
     * A state change that set the track's shape without its metadata (vanilla's rail logic connecting a vanilla rail to the track): the track's
     * own state takes the shape (keeping its other properties: powered) and its metadata is written, so the legacy code sees the track as it now
     * lies. A shape the track's state or metadata cannot hold is left to the next shape update, which brings it back. True when the block was
     * set again.
     */
    static boolean syncMetaToShape(Legacy1122RailBlock host, BlockState state, Level level, BlockPos pos, BlockState old) {
        if (level.isClientSide() || old.getBlock() != state.getBlock() || !state.hasProperty(SHAPE)) return false;
        BlockRailBase rail = (BlockRailBase) host.legacy();
        int meta = state.getValue(Legacy1122Block.META);
        RailShape shape = state.getValue(SHAPE);
        if (shape == shapeOfMeta(rail, meta)) return false;
        if (straight(rail) && isCurve(shape)) return false;
        IProperty<EnumRailDirection> property = shapeProperty(rail);
        if (property == null) return false;
        int updated;
        try {
            EnumRailDirection direction = EnumRailDirection.byMetadata(shape.ordinal());
            if (!property.getAllowedValues().contains(direction)) return false;
            IBlockState legacyState = rail.getStateFromMeta(meta);
            if (!legacyState.getPropertyKeys().contains(property)) return false;
            updated = rail.getMetaFromState(legacyState.withProperty(property, direction)) & 15;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getMetaFromState", rail, e, null);
            return false;
        }
        if (shapeOfMeta(rail, updated) != shape) return false;
        level.setBlock(pos, host.stateForMeta(updated), 2);
        return true;
    }

    @Nullable
    private static EntityMinecart cart(@Nullable AbstractMinecart cart) {
        return cart != null && EntityBridge1122.wrap(cart) instanceof EntityMinecart legacy ? legacy : null;
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos(BlockPos pos) {
        return legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos);
    }

    /** The track's own {@code getRailDirection} (Forge's, with the cart), else the shape of its metadata. */
    static RailShape shape(BlockRailBase rail, BlockState state, BlockGetter level, BlockPos pos, @Nullable AbstractMinecart cart) {
        try {
            IBlockState legacyState = StatesBridge1122.toLegacy(state);
            RailShape shape = modern(rail.getRailDirection(WorldBridge1122.access(level), pos(pos), legacyState, cart(cart)));
            if (shape != null) return shape;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getRailDirection", rail, e, null);
        }
        return state.hasProperty(SHAPE) ? state.getValue(SHAPE) : shapeOfMeta(rail, state.getValue(Legacy1122Block.META));
    }

    static float maxSpeed(BlockRailBase rail, Level level, BlockPos pos, AbstractMinecart cart) {
        try {
            return rail.getRailMaxSpeed(WorldBridge1122.wrap(level), cart(cart), pos(pos));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getRailMaxSpeed", rail, e, null);
            return 0.4F;
        }
    }

    static void pass(BlockRailBase rail, Level level, BlockPos pos, AbstractMinecart cart) {
        try {
            rail.onMinecartPass(WorldBridge1122.wrap(level), cart(cart), pos(pos));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onMinecartPass", rail, e, null);
        }
    }

    static boolean flexible(BlockRailBase rail, BlockGetter level, BlockPos pos) {
        try {
            return rail.isFlexibleRail(WorldBridge1122.access(level), pos(pos));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isFlexibleRail", rail, e, null);
            return !straight(rail);
        }
    }

    static boolean slopes(BlockRailBase rail, BlockGetter level, BlockPos pos) {
        try {
            return rail.canMakeSlopes(WorldBridge1122.access(level), pos(pos));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canMakeSlopes", rail, e, null);
            return true;
        }
    }
}
