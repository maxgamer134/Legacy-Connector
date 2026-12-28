package org.kylebeep.legacyconnector.v1_15_2.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Members of entities and players that later versions dropped or moved; mods that wrap a player pass all of them on. */
public final class OldMembers1152 {
    private OldMembers1152() {}

    /** MCP {@code spawnRunningParticles()}: the dust under a sprinting entity. */
    public static void updateSprintingState(Entity entity) {
        if (!entity.canSpawnSprintParticle()) return;
        BlockPos below = entity.getOnPosLegacy();
        BlockState state = entity.level().getBlockState(below);
        if (state.addRunningEffects(entity.level(), below, entity) || state.getRenderShape() == RenderShape.INVISIBLE) return;
        Vec3 motion = entity.getDeltaMovement();
        entity.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state).setPos(below),
                entity.getX() + (entity.getRandom().nextDouble() - 0.5D) * entity.getBbWidth(), entity.getY() + 0.1D,
                entity.getZ() + (entity.getRandom().nextDouble() - 0.5D) * entity.getBbWidth(), motion.x * -4.0D, 1.5D, motion.z * -4.0D);
    }

    /** A teleport is now sent when it happens, no flag waits for the tracker. */
    public static boolean checkAndResetTeleportedFlag(Entity entity) {
        return false;
    }

    /** Known to the server only. */
    public static boolean isRespawnForced(Player player) {
        return player instanceof ServerPlayer server && server.isRespawnForced();
    }

    /** MCP {@code preparePlayerToSpawn()}: up to the first free place above, at rest; a player alive and standing. */
    public static void resetPos(Entity entity) {
        if (entity instanceof Player) entity.setPose(Pose.STANDING);
        if (entity.level() != null) {
            for (double y = entity.getY(); y > entity.level().getMinY() && y < (entity.level().getMaxY() + 1); y++) {
                entity.setPos(entity.getX(), y, entity.getZ());
                if (entity.level().noCollision(entity)) break;
            }
            entity.setDeltaMovement(Vec3.ZERO);
            entity.setXRot(0.0F);
        }
        if (entity instanceof Player player) {
            player.setHealth(player.getMaxHealth());
            player.deathTime = 0;
        }
    }

    public static boolean rideableUnderWater(Entity entity) {
        return !entity.dismountsUnderwater();
    }

    /** The distances walked, swum and so on; a client keeps none. */
    public static void checkMovementStatistics(Player player, double x, double y, double z) {
        if (player instanceof ServerPlayer server) server.checkMovementStatistics(x, y, z);
    }
}
