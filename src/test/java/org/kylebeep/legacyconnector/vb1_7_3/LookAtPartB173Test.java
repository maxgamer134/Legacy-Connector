package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import legacyconnector.vb1_7_3.net.minecraft.block.Block;
import legacyconnector.vb1_7_3.net.minecraft.block.material.Material;
import legacyconnector.vb1_7_3.net.minecraft.util.hit.HitResult;
import legacyconnector.vb1_7_3.net.minecraft.util.math.Vec3d;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Where a look ends at a Beta block with a trace of its own that puts its bounds back before it answers. */
class LookAtPartB173Test {
    /** A post in the middle of the cell. */
    static class Post extends Block {
        boolean resets;

        private Post() {
            super(254, Material.STONE);
        }

        @Override
        public HitResult raycast(World world, int x, int y, int z, Vec3d from, Vec3d to) {
            setBoundingBox(0.375F, 0, 0.375F, 0.625F, 1, 0.625F);
            var hit = super.raycast(world, x, y, z, from, to);
            if (resets) setBoundingBox(0, 0, 0, 1, 1, 1);
            return hit;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    @Test
    void theLookEndsAtTheHit() throws ReflectiveOperationException {
        var post = Allocated.of(Post.class); // claims no block id
        post.mcc$initVanilla(254, 0, Material.STONE, 1, Block.DEFAULT_SOUND_GROUP, "fixture");
        post.setBoundingBox(0, 0, 0, 1, 1, 1);
        var host = Allocated.of(LegacyB173Block.class);
        Allocated.set(host, LegacyB173Block.class, "legacy", post);
        var part = LegacyB173Block.class.getDeclaredMethod("targetedPart", Level.class, BlockPos.class, Player.class, boolean.class);
        part.setAccessible(true);
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        var at = new BlockPos(3, 70, 5);
        var player = AServerPlayer.source(level);
        player.setPos(3.5, 70.5 - player.getEyeHeight(), 3);
        player.setYHeadRot(0); // which a player is made with at random, and looks by
        player.setXRot(0);
        for (boolean resets : new boolean[] {false, true}) {
            post.resets = resets;
            var shape = (VoxelShape) part.invoke(host, level, at, player, false);
            assertNotNull(shape);
            var eye = player.getEyePosition();
            assertEquals(5.375, shape.clip(eye, eye.add(0, 0, 5), at).getLocation().z, 1e-5, "resets: " + resets);
            var drawn = host.mcc$drawnWhole(level, at, player);
            if (resets) assertEquals(new net.minecraft.world.phys.AABB(0, 0, 0, 1, 1, 1), drawn.bounds());
            else assertNull(drawn);
        }
    }
}
