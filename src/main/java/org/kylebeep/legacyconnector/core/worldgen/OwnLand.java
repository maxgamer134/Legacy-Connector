package org.kylebeep.legacyconnector.core.worldgen;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.StructureSpawnOverride;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Which chunks of the Nether a mod's generator made. A mod that replaced the Nether's world provider makes only the chunks that did not exist yet, so the
 * game's own land, its fortresses and their mobs stand beside the mod's. The mark is saved with the chunk.
 */
public final class OwnLand {
    static Supplier<AttachmentType<Boolean>> type;

    private OwnLand() {}

    static void register(DeferredRegister<AttachmentType<?>> types) {
        type = types.register("own_land", OwnLand::newType);
    }

    static AttachmentType<Boolean> newType() {
        return AttachmentType.builder(() -> Boolean.FALSE).serialize(com.mojang.serialization.Codec.BOOL).build();
    }

    /** A mod's generator made the land of {@code chunk} in the old dimension {@code dimension}. */
    public static void made(ChunkAccess chunk, int dimension) {
        if (dimension == -1) chunk.setData(type, Boolean.TRUE);
    }

    /** Whether the game made the land at {@code pos} though a mod's generator has the level now; on the server's thread. No other dimension has both. */
    public static boolean isTheGames(ServerLevel level, BlockPos pos) {
        if (level.dimension() != Level.NETHER) return false;
        ChunkAccess chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null || !chunk.hasData(type);
    }

    /**
     * Whether the game answers for the mobs at {@code pos} in a Nether that a mod's generator makes: on its own land, and inside a modern structure on the mod's
     * land that names its mobs. On the server's thread.
     */
    public static boolean keepsItsMobs(ServerLevel level, BlockPos pos, MobCategory category) {
        if (level.dimension() != Level.NETHER) return false;
        if (isTheGames(level, pos)) return true;
        StructureManager structures = level.structureManager();
        ChunkAccess chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        for (var reaching : chunk.getAllReferences().entrySet()) {
            StructureSpawnOverride mobs = reaching.getKey().spawnOverrides().get(category);
            if (mobs == null) continue;
            boolean[] inside = {false};
            structures.fillStartsForStructure(reaching.getKey(), reaching.getValue(), start -> inside[0] |= mobs.boundingBox() == StructureSpawnOverride.BoundingBoxType.PIECE
                    ? structures.structureHasPieceAt(pos, start) : start.getBoundingBox().isInside(pos));
            if (inside[0]) return true;
        }
        return false;
    }
}
