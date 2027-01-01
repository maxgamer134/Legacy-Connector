package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

/** The first animals of a new chunk that the present game has in an old mod's biome and the mod's own list does not name. */
public final class OtherCreatures {
    private OtherCreatures() {}

    /**
     * By the modern spawner, for what a pack or another mod put there. They come as often as their share of all weights says, and draw from numbers of their
     * own: the land and its old animals are the same with and without them.
     */
    public static void place(ServerLevelAccessor level, Holder<Biome> there, Set<EntityType<?>> named, ChunkPos chunk) {
        var settings = there.value().getMobSettings();
        var more = new ArrayList<SpawnerData>();
        int weight = 0, total = 0;
        for (SpawnerData data : settings.getMobs(MobCategory.CREATURE).unwrap()) {
            total += data.getWeight().asInt();
            if (named.contains(data.type)) continue;
            more.add(data);
            weight += data.getWeight().asInt();
        }
        if (weight == 0) return;
        NaturalSpawner.spawnMobsForChunkGeneration(level, NetherAdditions.withCreatures(there, more, share(settings.getCreatureProbability(), (float) weight / total)), chunk,
                new LegacyRandomSource(TerrainRandom.seed(level.getLevel().getSeed(), chunk.x, chunk.z)));
    }

    /** The spawner makes another group with {@code probability} each time; so that of these only the {@code share} comes, the rest being nobody's. */
    public static float share(float probability, float share) {
        return probability * share / (1.0F - probability + probability * share);
    }
}
