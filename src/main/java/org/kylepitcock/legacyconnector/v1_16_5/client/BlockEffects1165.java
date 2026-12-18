package org.kylepitcock.legacyconnector.v1_16_5.client;

import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions;
import org.joml.Vector3d;

/**
 * Forge 36's client-side block hooks ({@code addHitEffects}, {@code addDestroyEffects}, {@code getFogColor}) called on a block state or a block. Forge 37
 * moved them to the block's client extensions (NeoForge {@link IClientBlockExtensions}), which these ask (forward stage A1). Client classes only.
 */
public final class BlockEffects1165 {
    private BlockEffects1165() {}

    /** {@code state.addHitEffects(world, hit, manager)}: true when the block drew its own particles. */
    public static boolean addHitEffects(BlockState state, Level level, HitResult hit, ParticleEngine engine) {
        return IClientBlockExtensions.of(state).addHitEffects(state, level, hit, engine);
    }

    /** {@code state.addDestroyEffects(world, pos, manager)}. */
    public static boolean addDestroyEffects(BlockState state, Level level, BlockPos pos, ParticleEngine engine) {
        return IClientBlockExtensions.of(state).addDestroyEffects(state, level, pos, engine);
    }

    /** {@code block.addHitEffects(state, world, hit, manager)} (a call, or Forge's default through a super call: no own particles). */
    public static boolean addHitEffects(Block block, BlockState state, Level level, HitResult hit, ParticleEngine engine) {
        return IClientBlockExtensions.of(block).addHitEffects(state, level, hit, engine);
    }

    public static boolean addDestroyEffects(Block block, BlockState state, Level level, BlockPos pos, ParticleEngine engine) {
        return IClientBlockExtensions.of(block).addDestroyEffects(state, level, pos, engine);
    }

    /** {@code state.getFogColor(world, pos, entity, original, partialTicks)}: the colour as 1.16's {@code Vec3}. */
    public static Vec3 fogColor(BlockState state, LevelReader level, BlockPos pos, Entity entity, Vec3 original, float partialTick) {
        Vector3d c = IClientBlockExtensions.of(state).getFogColor(state, level, pos, entity, new Vector3d(original.x, original.y, original.z), partialTick);
        return c == null ? original : new Vec3(c.x, c.y, c.z);
    }

    /** {@code block.getFogColor(state, world, pos, entity, original, partialTicks)} (a call on a block). */
    public static Vec3 fogColor(Block block, BlockState state, LevelReader level, BlockPos pos, Entity entity, Vec3 original, float partialTick) {
        Vector3d c = IClientBlockExtensions.of(block).getFogColor(state, level, pos, entity, new Vector3d(original.x, original.y, original.z), partialTick);
        return c == null ? original : new Vec3(c.x, c.y, c.z);
    }
}
