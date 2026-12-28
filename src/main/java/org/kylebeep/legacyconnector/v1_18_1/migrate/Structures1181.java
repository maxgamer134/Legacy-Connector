package org.kylebeep.legacyconnector.v1_18_1.migrate;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.StructureAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.StructureFeature1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.Structures1182;

import java.util.List;

/**
 * Structure questions as 1.18 and 1.18.1 asked them: by the structure feature (the kind), which 1.18.2 replaced by the configured structure. The kind
 * stands for every structure of it in the registry, the first that answers counts.
 */
public final class Structures1181 {
    private Structures1181() {}

    private static boolean is(Structure structure, StructureFeature1182<?> feature) {
        return Structures1182.featureOf(structure) == feature;
    }

    private static List<Holder.Reference<Structure>> of(RegistryAccess access, StructureFeature1182<?> feature) {
        return access.lookupOrThrow(Registries.STRUCTURE).listElements().filter(h -> is(h.value(), feature)).toList();
    }

    /** The server level a structure manager answers for (its generation region's), or null. */
    private static ServerLevel levelOf(StructureManager manager) {
        try {
            var field = StructureManager.class.getDeclaredField("level");
            field.setAccessible(true);
            Object level = field.get(manager);
            return level instanceof ServerLevel server ? server : level instanceof WorldGenLevel region ? region.getLevel() : null;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    public static StructureStart getStartForFeature(StructureManager manager, SectionPos section, StructureFeature1182<?> feature, StructureAccess chunk) {
        for (var structure : of(manager.registryAccess(), feature)) {
            StructureStart start = chunk.getStartForStructure(structure.value());
            if (start != null) return start;
        }
        return null;
    }

    public static StructureStart getStartForFeature(ChunkAccess chunk, StructureFeature1182<?> feature) {
        for (var e : chunk.getAllStarts().entrySet()) if (is(e.getKey(), feature)) return e.getValue();
        return null;
    }

    public static StructureStart getStructureAt(StructureManager manager, BlockPos pos, StructureFeature1182<?> feature) {
        for (var structure : of(manager.registryAccess(), feature)) {
            StructureStart start = manager.getStructureAt(pos, structure.value());
            if (start.isValid()) return start;
        }
        return StructureStart.INVALID_START;
    }

    public static StructureCheckResult checkStructurePresence(StructureManager manager, ChunkPos chunk, StructureFeature1182<?> feature, boolean skipKnown) {
        ServerLevel level = levelOf(manager);
        if (level == null) return StructureCheckResult.START_NOT_PRESENT;
        for (var structure : of(manager.registryAccess(), feature)) {
            for (var placement : level.getChunkSource().getGeneratorState().getPlacementsForStructure(structure)) {
                StructureCheckResult result = manager.checkStructurePresence(chunk, structure.value(), placement, skipKnown);
                if (result != StructureCheckResult.START_NOT_PRESENT) return result;
            }
        }
        return StructureCheckResult.START_NOT_PRESENT;
    }

    public static List<StructureStart> startsForFeature(WorldGenLevel level, SectionPos section, StructureFeature1182<?> feature) {
        return level.getLevel().structureManager().forWorldGenRegion((net.minecraft.server.level.WorldGenRegion) level)
                .startsForStructure(section.chunk(), s -> is(s, feature));
    }

    public static StructureFeature1182<?> getFeature(StructureStart start) {
        return Structures1182.featureOf(start.getStructure());
    }

    public static BlockPos findNearestMapFeature(ChunkGenerator generator, ServerLevel level, StructureFeature1182<?> feature, BlockPos pos, int radius,
            boolean skipKnown) {
        var structures = of(level.registryAccess(), feature);
        if (structures.isEmpty()) return null;
        Pair<BlockPos, Holder<Structure>> found = generator.findNearestMapStructure(level, HolderSet.direct(structures), pos, radius, skipKnown);
        return found == null ? null : found.getFirst();
    }

    public static BlockPos findNearestMapFeature(ServerLevel level, StructureFeature1182<?> feature, BlockPos pos, int radius, boolean skipKnown) {
        return findNearestMapFeature(level.getChunkSource().getGenerator(), level, feature, pos, radius, skipKnown);
    }

    /** 1.18.1 made room around the structures that shape the terrain. */
    public static BoundingBox adjustBoundingBox(StructureFeature1182<?> feature, BoundingBox box) {
        boolean shapesTerrain = feature == StructureFeature1182.VILLAGE || feature == StructureFeature1182.PILLAGER_OUTPOST
                || feature == StructureFeature1182.NETHER_FOSSIL || feature == StructureFeature1182.STRONGHOLD;
        return shapesTerrain ? box.inflatedBy(12) : box;
    }

    /** {@code RegistryOps.create} and {@code createAndLoad}: the game loads the data packs itself now, so only the ops remain. */
    public static <T> RegistryOps<T> registryOps(DynamicOps<T> ops, Object resources, RegistryAccess access) {
        return RegistryOps.create(ops, access);
    }
}
