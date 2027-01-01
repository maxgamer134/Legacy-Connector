package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandom;
import legacyconnector.v1_7_10.net.minecraft.world.SpawnerAnimals;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.core.worldgen.OtherCreatures;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;
import org.kylebeep.legacyconnector.v1_7_10.entity.VanillaEntities;

/**
 * 1.7.10's {@code SpawnerAnimals.performWorldGenSpawning} for a mod's biome: its own list and chance, asked at every call, over the area the generator names.
 * The modern spawner knows only what the biome said when the data packs were built, keeps to one whole chunk and asks the present game's rules of the ground,
 * so a biome that answers by its mood, or a mob on a mod's own ground, had no animals. The game's own biomes keep the modern pass.
 */
public final class NewChunkAnimals1710 {
    private NewChunkAnimals1710() {}

    /** Whether the biome is a mod's, or answers the spawner itself. */
    public static boolean own(BiomeGenBase biome) {
        return biome != null && (biome.mcc$isModBiome() || LegacyHosts.overrides(biome.getClass(), "getSpawnableList", EnumCreatureType.class)
                || LegacyHosts.overrides(biome.getClass(), "getSpawningChance"));
    }

    /** The old pass, draw for draw: a mob stands where {@code canCreatureTypeSpawnAtLocation} lets it, and nobody else is asked. */
    public static void place(World world, BiomeGenBase biome, int x0, int z0, int width, int height, Random random) {
        List<BiomeGenBase.SpawnListEntry> list = biome.getSpawnableList(EnumCreatureType.creature);
        if (list == null || list.isEmpty()) return;
        while (random.nextFloat() < biome.getSpawningChance()) {
            var entry = (BiomeGenBase.SpawnListEntry) WeightedRandom.getRandomItem(world.rand, list);
            IEntityLivingData group = null;
            int count = entry.minGroupCount + random.nextInt(1 + entry.maxGroupCount - entry.minGroupCount);
            int x = x0 + random.nextInt(width), z = z0 + random.nextInt(height);
            int fromX = x, fromZ = z;
            for (int i = 0; i < count; i++) {
                boolean placed = false;
                for (int tries = 0; !placed && tries < 4; tries++) {
                    int y = world.getTopSolidOrLiquidBlock(x, z);
                    if (SpawnerAnimals.canCreatureTypeSpawnAtLocation(EnumCreatureType.creature, world, x, y, z)) {
                        EntityLiving mob;
                        try {
                            mob = (EntityLiving) entry.entityClass.getConstructor(World.class).newInstance(world);
                        } catch (Exception | LinkageError e) {
                            LegacyCall.failed("performWorldGenSpawning", entry.entityClass, e, null);
                            continue; // tried again at the same place
                        }
                        mob.setLocationAndAngles(x + 0.5F, y, z + 0.5F, random.nextFloat() * 360.0F, 0.0F);
                        world.spawnEntityInWorld(mob);
                        group = mob.onSpawnWithEgg(group);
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
    public static void others(ServerLevelAccessor level, Holder<Biome> there, BiomeGenBase biome, ChunkPos chunk) {
        var named = new HashSet<EntityType<?>>();
        List<BiomeGenBase.SpawnListEntry> list = biome.getSpawnableList(EnumCreatureType.creature);
        if (list != null) for (var entry : list) {
            var info = LegacyHosts.info(entry.entityClass);
            var type = info != null ? info.type() : VanillaEntities.typeOf(entry.entityClass);
            if (type != null) named.add(type);
        }
        OtherCreatures.place(level, there, named, chunk);
    }
}
