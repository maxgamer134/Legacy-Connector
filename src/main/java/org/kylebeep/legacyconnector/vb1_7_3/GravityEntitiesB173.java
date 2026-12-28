package org.kylebeep.legacyconnector.vb1_7_3;

import legacyconnector.vb1_7_3.net.minecraft.entity.Entity;
import legacyconnector.vb1_7_3.net.minecraft.entity.FallingBlockEntity;
import legacyconnector.vb1_7_3.net.minecraft.entity.TntEntity;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Beta's own falling block and lit TNT when a mod spawns them (a mod's kind of sand does, through {@code BlockSand}): the game's own entities, with the
 * object the mod made as their view. A mod's subclass is hosted with its own code instead ({@link NeutralEntitiesB173}).
 *
 * <p>The rules after the spawn are the modern entities': a block that finds no ground drops after 600 ticks (Beta: 100), and the explosion follows the
 * game rule for TNT.</p>
 */
public final class GravityEntitiesB173 {
    private GravityEntitiesB173() {}

    public static boolean handles(Class<?> type) {
        return type == FallingBlockEntity.class || type == TntEntity.class;
    }

    public static boolean spawn(World world, Entity legacy) {
        Level level = world.mcc$level();
        if (level == null || level.isClientSide() || legacy.mcc$modern != null) return false;
        var host = host(level, legacy);
        legacy.mcc$modern = host;
        boolean added = false;
        try {
            added = world.mcc$spawnNative(host);
            if (added) {
                EntityViewsB173.spawned(host, legacy);
                if (legacy instanceof FallingBlockEntity falling) takeBlock(world, falling);
            }
            return added;
        } finally {
            if (!added) {
                legacy.mcc$modern = null;
                host.discard();
            }
        }
    }

    /** Beta's entity took the block it was made for out of the world itself, in its first tick; the modern one expects it to be gone. */
    private static void takeBlock(World world, FallingBlockEntity falling) {
        int x = Mth.floor(falling.x), y = Mth.floor(falling.y), z = Mth.floor(falling.z);
        if (falling.blockId != 0 && world.getBlockId(x, y, z) == falling.blockId) world.setBlock(x, y, z, 0);
    }

    static net.minecraft.world.entity.Entity host(Level level, Entity legacy) {
        net.minecraft.world.entity.Entity host;
        if (legacy instanceof FallingBlockEntity falling) {
            var block = new net.minecraft.world.entity.item.FallingBlockEntity(EntityType.FALLING_BLOCK, level);
            // Beta's entity knew no metadata: the block lands with 0
            EntityFieldsB173.fallingState(block, BlocksB173.modernState(falling.blockId, 0));
            EntityFieldsB173.fallingTime(block, falling.timeFalling);
            block.blocksBuilding = true;
            host = block;
        } else {
            var tnt = new net.minecraft.world.entity.item.PrimedTnt(EntityType.TNT, level);
            tnt.setFuse(((TntEntity) legacy).fuse);
            host = tnt;
        }
        // Beta's position is the middle of these two, the modern one their foot
        host.setPos(legacy.x, legacy.y - legacy.standingEyeHeight, legacy.z);
        host.xo = host.getX();
        host.yo = host.getY();
        host.zo = host.getZ();
        if (host instanceof net.minecraft.world.entity.item.FallingBlockEntity block) block.setStartPos(block.blockPosition());
        host.setDeltaMovement(legacy.velocityX, legacy.velocityY, legacy.velocityZ);
        host.setYRot(legacy.yaw);
        host.setXRot(legacy.pitch);
        if (legacy.fireTicks > 0) host.setRemainingFireTicks(legacy.fireTicks);
        return host;
    }
}
