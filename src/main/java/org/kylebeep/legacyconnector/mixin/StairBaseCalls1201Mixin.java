package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.v1_20_1.migrate.StairCalls1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** A legacy mod's stairs pass on to their base block what stairs up to 1.20.1 did ({@link StairCalls1201}). */
@Mixin(StairBlock.class)
public abstract class StairBaseCalls1201Mixin extends Block {
    @Shadow
    @Final
    private Block base;
    @Shadow
    @Final
    protected BlockState baseState;

    private StairBaseCalls1201Mixin(Properties properties) {
        super(properties);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (StairCalls1201.passesOn(this)) this.base.animateTick(state, level, pos, random);
        else super.animateTick(state, level, pos, random);
    }

    @Override
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (StairCalls1201.passesOn(this)) this.baseState.attack(level, pos, player);
        else super.attack(state, level, pos, player);
    }

    @Override
    public void destroy(LevelAccessor level, BlockPos pos, BlockState state) {
        if (StairCalls1201.passesOn(this)) this.base.destroy(level, pos, state);
        else super.destroy(level, pos, state);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        super.onRemove(state, level, pos, now, moved);
        if (!state.is(now.getBlock()) && StairCalls1201.passesOn(this)) this.baseState.onRemove(level, pos, now, moved);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (StairCalls1201.passesOn(this)) this.base.stepOn(level, pos, state, entity);
        else super.stepOn(level, pos, state, entity);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return StairCalls1201.asksBaseAtRandom(this) ? StairCalls1201.ticksRandomly(this, this.base, state) : super.isRandomlyTicking(state);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (StairCalls1201.passesOn(this)) StairCalls1201.randomTick(this, this.base, state, level, pos, random);
        else super.randomTick(state, level, pos, random);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (StairCalls1201.passesOn(this)) StairCalls1201.tick(this, this.base, state, level, pos, random);
        else super.tick(state, level, pos, random);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        return StairCalls1201.passesOn(this) ? this.baseState.useItemOn(stack, level, player, hand, hit)
                : super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return StairCalls1201.passesOn(this) ? this.baseState.useWithoutItem(level, player, hit) : super.useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    public void wasExploded(Level level, BlockPos pos, Explosion explosion) {
        if (StairCalls1201.passesOn(this)) this.base.wasExploded(level, pos, explosion);
        else super.wasExploded(level, pos, explosion);
    }
}
