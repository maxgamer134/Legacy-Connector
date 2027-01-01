package org.kylebeep.legacyconnector.v1_18_2.world.structure;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.structure.StructureSpawnOverride;

/**
 * Forge 1.18.2's {@code StructureSpawnListGatherEvent}: mods add the mobs that spawn in a structure feature's structures (NeoForge has structure
 * modifiers instead). The layer posts it once per 1.18.2 structure feature, on the game bus, when the spawns of one of its structures are first
 * asked; what mods added joins the structure's spawn overrides ({@link ConfiguredStructureFeature1182#spawnOverrides}), inside the pieces when
 * {@link #isInsideOnly()}, else in the whole structure, as Forge's structure spawn manager placed them.
 */
public class StructureSpawnListGatherEvent1182 extends net.neoforged.bus.api.Event {
    private final StructureFeature1182<?> structure;
    private final Map<MobCategory, List<MobSpawnSettings.SpawnerData>> spawns = new EnumMap<>(MobCategory.class);
    private boolean insideOnly;

    public StructureSpawnListGatherEvent1182(StructureFeature1182<?> structure) {
        this.structure = structure;
    }

    /** Forge 36's shape. */
    public StructureSpawnListGatherEvent1182(org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171<?> structure) {
        this((StructureFeature1182<?>) structure);
    }

    public StructureFeature1182<?> getStructure() {
        return structure;
    }

    public void setInsideOnly(boolean insideOnly) {
        this.insideOnly = insideOnly;
    }

    public boolean isInsideOnly() {
        return insideOnly;
    }

    public List<MobSpawnSettings.SpawnerData> getEntitySpawns(MobCategory category) {
        return Collections.unmodifiableList(spawns.getOrDefault(category, List.of()));
    }

    public Map<MobCategory, List<MobSpawnSettings.SpawnerData>> getEntitySpawns() {
        return Collections.unmodifiableMap(spawns);
    }

    public void addEntitySpawn(MobCategory category, MobSpawnSettings.SpawnerData spawn) {
        spawns.computeIfAbsent(category, c -> new ArrayList<>()).add(spawn);
    }

    public void addEntitySpawns(MobCategory category, List<MobSpawnSettings.SpawnerData> list) {
        spawns.computeIfAbsent(category, c -> new ArrayList<>()).addAll(list);
    }

    public void removeEntitySpawn(MobCategory category, MobSpawnSettings.SpawnerData spawn) {
        List<MobSpawnSettings.SpawnerData> l = spawns.get(category);
        if (l != null) l.remove(spawn);
    }

    /** The gathered spawns as 1.21.1 spawn overrides. */
    Map<MobCategory, StructureSpawnOverride> overrides() {
        Map<MobCategory, StructureSpawnOverride> out = new EnumMap<>(MobCategory.class);
        StructureSpawnOverride.BoundingBoxType box = insideOnly ? StructureSpawnOverride.BoundingBoxType.PIECE : StructureSpawnOverride.BoundingBoxType.STRUCTURE;
        spawns.forEach((category, list) -> {
            if (!list.isEmpty()) out.put(category, new StructureSpawnOverride(box, WeightedRandomList.create(list)));
        });
        return out;
    }
}
