package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.kylebeep.legacyconnector.core.worldgen.KnownStarts;

/**
 * What 1.7.10's own structure finders answer where the modern game builds the structures. The nearest one comes from the saved list of those laid out
 * ({@link KnownStarts}), as 1.7.10 read it from its saved starts. Whether a place is inside one comes from the game's own starts, for a loaded place and
 * on the server thread only.
 */
public final class GameStructures1710 {
    private static final Map<String, List<String>> KINDS = Map.of(
            "Village", List.of("village_plains", "village_desert", "village_savanna", "village_snowy", "village_taiga"),
            "Stronghold", List.of("stronghold"),
            "Mineshaft", List.of("mineshaft", "mineshaft_mesa"),
            "Temple", List.of("desert_pyramid", "jungle_pyramid", "swamp_hut"),
            "Fortress", List.of("fortress"));
    public static final List<String> HUT = List.of("swamp_hut");

    private GameStructures1710() {}

    public static List<String> kinds(String name) {
        return KINDS.getOrDefault(name, List.of());
    }

    /** In modern heights; null when none is known. */
    public static BlockPos nearest(World world, String name, int x, int y, int z) {
        Object level = world == null ? null : world.mcc$level();
        ServerLevel of = level instanceof ServerLevel s ? s : level instanceof WorldGenRegion r ? r.getLevel() : null;
        return of == null ? null : KnownStarts.nearest(of, kinds(name), x, y, z);
    }

    /** Whether the place is in a piece of such a structure. */
    public static boolean inPiece(World world, List<String> kinds, BlockPos at) {
        return any(world, kinds, at, start -> start.getBoundingBox().isInside(at) && start.getPieces().stream().anyMatch(p -> p.getBoundingBox().isInside(at)));
    }

    /** Whether the column is in the box round such a structure. */
    public static boolean inBox(World world, List<String> kinds, BlockPos at) {
        return any(world, kinds, at, start -> start.getBoundingBox().intersects(at.getX(), at.getZ(), at.getX(), at.getZ()));
    }

    private static boolean any(World world, List<String> kinds, BlockPos at, Predicate<StructureStart> test) {
        if (world == null || !(world.mcc$level() instanceof ServerLevel level) || !level.getServer().isSameThread()) return false;
        if (level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) == null) return false;
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (String kind : kinds) {
            var structure = registry.get(ResourceKey.create(Registries.STRUCTURE, ResourceLocation.withDefaultNamespace(kind)));
            if (structure == null) continue;
            for (StructureStart start : level.structureManager().startsForStructure(SectionPos.of(at), structure)) {
                if (start.isValid() && test.test(start)) return true;
            }
        }
        return false;
    }
}
