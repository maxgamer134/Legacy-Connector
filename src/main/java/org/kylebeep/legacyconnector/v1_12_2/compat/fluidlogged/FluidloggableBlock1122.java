package org.kylebeep.legacyconnector.v1_12_2.compat.fluidlogged;

import legacyconnector.v1_12_2.git.jbredwards.fluidlogged_api.api.block.IFluidloggable;
import legacyconnector.v1_12_2.git.jbredwards.fluidlogged_api.api.util.FluidState;
import legacyconnector.v1_12_2.git.jbredwards.fluidlogged_api.api.util.FluidloggedUtils;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * The host of a mod block implementing the library's {@link IFluidloggable}: a {@link Legacy1122PlainBlock} with vanilla's waterlogged state
 * beside its metadata, a {@link SimpleWaterloggedBlock}. Buckets, water flow, sponges, swimming and the chunk renderer treat it as any
 * waterlogged block; the legacy block's callbacks decide ({@code isFluidloggable}, {@code onFluidChange}). As the library did, water stays
 * when such a block is set where a water source was or replaces itself with another of its states.
 */
public class FluidloggableBlock1122 extends Legacy1122PlainBlock implements SimpleWaterloggedBlock {
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    public FluidloggableBlock1122(Block legacy, BlockBehaviour.Properties properties) {
        super(legacy, properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    public void mcc$registerDefaultState(BlockState state) {
        super.mcc$registerDefaultState(state.hasProperty(WATERLOGGED) ? state.setValue(WATERLOGGED, false) : state);
    }

    @Override
    public Legacy1122Block mcc$sibling(Block legacy, BlockBehaviour.Properties properties) {
        return new FluidloggableBlock1122(legacy, properties);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(WATERLOGGED);
    }

    @Override
    protected net.minecraft.world.level.material.FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        if (state == null || !state.is(this) || state.getValue(WATERLOGGED)) return state;
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        return level.getFluidState(pos).isSourceOfType(Fluids.WATER) && accepts(level, pos, state) ? state.setValue(WATERLOGGED, true) : state;
    }

    /**
     * Keeps the water a block was set into (legacy code places with World.setBlockState, which 1.21.1 does not waterlog) and the water of the
     * state it replaces itself with (a metadata change), unless the bridge itself drained it.
     */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        if (level.isClientSide() || state.getValue(WATERLOGGED) || FluidloggedBridge1122.explicit()) return;
        boolean water = oldState.is(this) ? oldState.getValue(WATERLOGGED) : oldState.getFluidState().isSourceOfType(Fluids.WATER);
        if (!water || !accepts(level, pos, state)) return;
        if (level.setBlock(pos, state.setValue(WATERLOGGED, true), net.minecraft.world.level.block.Block.UPDATE_CLIENTS)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
    }

    @Override
    public boolean canPlaceLiquid(Player player, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return SimpleWaterloggedBlock.super.canPlaceLiquid(player, level, pos, state, fluid) && accepts(level, pos, state);
    }

    /** A bucket or flowing source fills the block: the legacy onFluidChange may handle it (SUCCESS) or refuse (FAIL). */
    @Override
    public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, net.minecraft.world.level.material.FluidState fluid) {
        if (state.getValue(WATERLOGGED) || fluid.getType() != Fluids.WATER) return false;
        if (!level.isClientSide()) {
            EnumActionResult result = callback(level, pos, state, FluidState.of(FluidRegistry.WATER));
            if (result != EnumActionResult.PASS) return result == EnumActionResult.SUCCESS;
        }
        return FluidloggedBridge1122.explicitly(() -> SimpleWaterloggedBlock.super.placeLiquid(level, pos, state, fluid));
    }

    /** A bucket or sponge drains the block: the legacy onFluidChange (drain) may handle or refuse it. */
    @Override
    public ItemStack pickupBlock(Player player, LevelAccessor level, BlockPos pos, BlockState state) {
        if (!state.getValue(WATERLOGGED)) return ItemStack.EMPTY;
        if (!level.isClientSide()) {
            EnumActionResult result = callback(level, pos, state, FluidState.EMPTY);
            if (result == EnumActionResult.FAIL) return ItemStack.EMPTY;
            if (result == EnumActionResult.SUCCESS) {
                return level.getFluidState(pos).isSourceOfType(Fluids.WATER) ? ItemStack.EMPTY : new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET);
            }
        }
        ItemStack[] out = new ItemStack[1];
        FluidloggedBridge1122.explicitly(() -> {
            out[0] = SimpleWaterloggedBlock.super.pickupBlock(player, level, pos, state);
            return true;
        });
        return out[0];
    }

    /** Whether the legacy block takes water here (the library's isStateFluidloggable: its event, then the block's isFluidloggable). */
    boolean accepts(BlockGetter level, BlockPos pos, BlockState state) {
        try {
            var legacyState = StatesBridge1122.toLegacy(state);
            return legacyState != null && FluidloggedUtils.isStateFluidloggable(legacyState, WorldBridge1122.access(level),
                    legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), FluidState.of(FluidRegistry.WATER));
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private EnumActionResult callback(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
        try {
            var legacyState = StatesBridge1122.toLegacy(state);
            if (legacyState == null || !(legacy() instanceof IFluidloggable fluidloggable)) return EnumActionResult.PASS;
            var result = fluidloggable.onFluidChange(WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos),
                    legacyState, fluid, 3);
            return result == null ? EnumActionResult.PASS : result;
        } catch (RuntimeException | LinkageError e) {
            return EnumActionResult.PASS;
        }
    }
}
