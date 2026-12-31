package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122;

/** The spawner a spawn event names: the one the mod knows from the block. */
class Spawners1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theGamesSpawnerIsTheLogicOfItsTile() {
        var block = new SpawnerBlockEntity(new net.minecraft.core.BlockPos(1, 2, 3), Blocks.SPAWNER.defaultBlockState());
        var logic = Spawners1122.logic(block.getSpawner());
        assertNotNull(logic);
        assertSame(((TileEntityMobSpawner) TileViews1122.view(null, block)).getSpawnerBaseLogic(), logic);
        assertEquals(new BlockPos(1, 2, 3), logic.getSpawnerPosition());
        assertSame(logic, Spawners1122.ofOwner(block.getSpawner().getOwner()));
    }

    @Test
    void aModsLogicIsItself() {
        var own = new MobSpawnerBaseLogic() {
            @Override
            public void broadcastEvent(int id) {}

            @Override
            public World getSpawnerWorld() {
                return null;
            }

            @Override
            public BlockPos getSpawnerPosition() {
                return null;
            }
        };
        assertSame(own, Spawners1122.logic(own.mcc$modern()));
    }

    @Test
    void aSpawnerWithoutAnOwnerIsStillOne() {
        assertNotNull(Spawners1122.logic(new BaseSpawner() {
            @Override
            public void broadcastEvent(Level level, net.minecraft.core.BlockPos pos, int id) {}
        }));
        assertNull(Spawners1122.logic(null));
        assertNull(Spawners1122.ofOwner(null));
    }
}
