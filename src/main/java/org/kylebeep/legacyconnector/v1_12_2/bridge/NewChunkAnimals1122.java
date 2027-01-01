package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData;
import legacyconnector.v1_12_2.net.minecraft.util.WeightedRandom;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldEntitySpawner;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.core.worldgen.OtherCreatures;
import org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122;

/**
 * 1.12.2's {@code WorldEntitySpawner.performWorldGenSpawning} for a mod's biome: its own list and chance, asked at every call, over the area the generator
 * names. The modern spawner knows only what the biome said when the data packs were built, and keeps to one whole chunk. The game's own biomes keep the
 * modern pass.
 */
public final class NewChunkAnimals1122 {
    private NewChunkAnimals1122() {}

    /** Whether the biome is a mod's, or answers the spawner itself. */
    public static boolean own(Biome biome) {
        return biome != null && (BiomeBridge1122.isModBiome(biome) || Hosts1122.overrides(biome.getClass(), "getSpawnableList", EnumCreatureType.class)
                || Hosts1122.overrides(biome.getClass(), "getSpawningChance"));
    }

    /** The old pass, draw for draw: a mob stands where the placement rule of the ground and the spawn check of Forge let it. */
    public static void place(World world, Biome biome, int x0, int z0, int width, int height, Random random) {
        List<Biome.SpawnListEntry> list = biome.getSpawnableList(EnumCreatureType.CREATURE);
        if (list.isEmpty()) return;
        while (random.nextFloat() < biome.getSpawningChance()) {
            Biome.SpawnListEntry entry = WeightedRandom.getRandomItem(world.rand, list);
            int count = entry.minGroupCount + random.nextInt(1 + entry.maxGroupCount - entry.minGroupCount);
            IEntityLivingData group = null;
            int x = x0 + random.nextInt(width), z = z0 + random.nextInt(height);
            int fromX = x, fromZ = z;
            for (int i = 0; i < count; i++) {
                boolean placed = false;
                for (int tries = 0; !placed && tries < 4; tries++) {
                    BlockPos top = world.getTopSolidOrLiquidBlock(new BlockPos(x, 0, z));
                    if (WorldEntitySpawner.canCreatureTypeSpawnAtLocation(EntityLiving.SpawnPlacementType.ON_GROUND, world, top)) {
                        EntityLiving mob;
                        try {
                            mob = entry.newInstance(world);
                        } catch (Exception | LinkageError e) {
                            LegacyCall.failed("performWorldGenSpawning", entry.entityClass, e, null);
                            continue; // tried again at the same place
                        }
                        // the check is told the place; the modern event reads it off the mob
                        var modern = mob.mcc$modern();
                        if (modern != null) modern.setPos(x + 0.5F, top.getY(), z + 0.5F);
                        if (ForgeEventFactory.canEntitySpawn(mob, world, x + 0.5F, top.getY(), z + 0.5F, false) == Event.Result.DENY) continue;
                        mob.setLocationAndAngles(x + 0.5F, top.getY(), z + 0.5F, random.nextFloat() * 360.0F, 0.0F);
                        world.spawnEntity(mob);
                        group = mob.onInitialSpawn(world.getDifficultyForLocation(new BlockPos(mob)), group);
                        placed = true;
                    }
                    x += random.nextInt(5) - random.nextInt(5);
                    z += random.nextInt(5) - random.nextInt(5);
                    while (x < x0 || x >= x0 + width || z < z0 || z >= z0 + width) { // the width for both, as it was
                        x = fromX + random.nextInt(5) - random.nextInt(5);
                        z = fromZ + random.nextInt(5) - random.nextInt(5);
                    }
                }
            }
        }
    }

    /** The creatures of the present game in this biome that the mod's list does not name ({@link OtherCreatures}). */
    public static void others(ServerLevelAccessor level, Holder<net.minecraft.world.level.biome.Biome> there, Biome biome, ChunkPos chunk) {
        var named = new HashSet<EntityType<?>>();
        for (var entry : biome.getSpawnableList(EnumCreatureType.CREATURE)) {
            var type = entry == null || entry.entityClass == null ? null : ProviderSpawns1122.modern(entry.entityClass);
            if (type != null) named.add(type);
        }
        OtherCreatures.place(level, there, named, chunk);
    }
}
