package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** Item.getMovingObjectPositionFromPlayer (1.12.2: rayTrace) and EntityLivingBase.rayTrace go by rotationYaw: a machine turns its player's body, never its head. */
class BucketAim1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        GameForTests.living();
    }

    static class Bucket extends Item {
        MovingObjectPosition aim(World world, EntityPlayer player) {
            return getMovingObjectPositionFromPlayer(world, player, false);
        }
    }

    static class Bucket1122 extends legacyconnector.v1_12_2.net.minecraft.item.Item {
        legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult aim(legacyconnector.v1_12_2.net.minecraft.world.World world,
                legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
            return rayTrace(world, player, false);
        }
    }

    /** The body looks west (yaw 90), the head still south (yaw 0); a wall stands at each side. */
    private static AServerPlayer turned() throws Exception {
        var walls = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (int y = 63; y < 68; y++) {
            walls.put(new BlockPos(-3, y, 0), Blocks.STONE.defaultBlockState());
            walls.put(new BlockPos(0, y, 3), Blocks.STONE.defaultBlockState());
        }
        var player = AServerPlayer.of(BlocksLevel.of(walls).withWorldData().withServer(), GameType.SURVIVAL);
        player.setPos(0.5, 64, 0.5);
        player.setYRot(90);
        player.yRotO = 90;
        player.setXRot(0);
        player.yHeadRot = player.yHeadRotO = 0;
        return player;
    }

    @Test
    void anItemOf1710AimsWhereTheBodyLooks() throws Exception {
        var player = turned();
        var hit = new Bucket().aim(World.mcc$wrap(player.level()), (EntityPlayer) EntityBridge.wrap(player));
        assertNotNull(hit);
        assertEquals(-3, hit.blockX);
        assertEquals(0, hit.blockZ);
    }

    @Test
    void aLivingEntitysOwnTraceGoesThereToo() throws Exception {
        var hit = ((EntityPlayer) EntityBridge.wrap(turned())).rayTrace(5, 1.0F);
        assertNotNull(hit);
        assertEquals(-3, hit.blockX);
        assertEquals(0, hit.blockZ);
    }

    @Test
    void anItemOf1122AimsWhereTheBodyLooks() throws Exception {
        var player = turned();
        var hit = new Bucket1122().aim(WorldBridge1122.wrap(player.level()), (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) EntityBridge1122.wrap(player));
        assertNotNull(hit);
        assertEquals(-3, hit.getBlockPos().getX());
        assertEquals(0, hit.getBlockPos().getZ());
    }
}
