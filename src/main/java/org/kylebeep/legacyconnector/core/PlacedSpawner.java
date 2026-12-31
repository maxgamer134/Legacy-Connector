package org.kylebeep.legacyconnector.core;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * The monster spawner an old mod puts into the world. Up to 1.12.2 it started with a pig (to 1.4.7 the tile entity's mob is "Pig"; 1.5.2 to 1.8.9:
 * MobSpawnerBaseLogic's; since 1.9.4 new spawn data has a pig's id): shown turning in the cage and spawned until something else was set. 1.21.1's starts empty.
 * Only spawners that old code places get the pig; the ones of players and of today's game stay empty.
 */
public final class PlacedSpawner {
    private PlacedSpawner() {}

    /** Whether writing {@code state} over {@code before} makes a new spawner. */
    public static boolean made(BlockState before, BlockState state) {
        return state.is(Blocks.SPAWNER) && !before.is(Blocks.SPAWNER);
    }

    public static void pig(BlockGetter level, BlockPos pos) {
        var there = level.getBlockEntity(pos);
        if (there == null && level instanceof ChunkAccess chunk && chunk.getBlockState(pos).is(Blocks.SPAWNER)) {
            // a chunk that is being generated only notes that one is due
            there = new SpawnerBlockEntity(pos.immutable(), chunk.getBlockState(pos));
            chunk.setBlockEntity(there);
        }
        if (!(there instanceof SpawnerBlockEntity spawner) || spawner.getSpawner().nextSpawnData != null) return;
        var pig = new CompoundTag();
        pig.putString("id", "minecraft:pig");
        spawner.getSpawner().nextSpawnData = new SpawnData(pig, Optional.empty(), Optional.empty());
        spawner.setChanged();
    }

    /**
     * The mob old code names is none the game has (its mod is missing): the spawner holds nobody. The old game looked the name up at every spawn and made
     * nothing. The entry is emptied where it is, since a spawner without a list draws the same one again.
     */
    public static void nobody(BaseSpawner spawner) {
        var next = spawner.nextSpawnData;
        if (next == null) {
            spawner.nextSpawnData = new SpawnData();
            return;
        }
        var mob = next.getEntityToSpawn();
        for (String key : List.copyOf(mob.getAllKeys())) mob.remove(key);
    }
}
