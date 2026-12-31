package org.kylebeep.legacyconnector.core.worldgen;

import java.util.function.Supplier;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * A legacy mod's refusal of a new chunk's animals ({@code PopulateChunkEvent.Populate}, {@code ANIMALS}). Forge asked while it populated the chunk and put the
 * animals there at once; the game puts them there in a later step ({@code spawnOriginalMobs}), so the answer stays with the chunk until then, also when the world
 * is saved and closed in between. Switch: {@code worldgen.deniedKinds}.
 */
public final class RefusedAnimals {
    static Supplier<AttachmentType<Boolean>> type;

    private RefusedAnimals() {}

    static void register(DeferredRegister<AttachmentType<?>> types) {
        type = types.register("refused_animals", RefusedAnimals::make);
    }

    static AttachmentType<Boolean> make() {
        return AttachmentType.builder(() -> Boolean.FALSE).serialize(com.mojang.serialization.Codec.BOOL).build();
    }

    /** Notes the refusal; a chunk that is not being generated has had its animals. */
    public static void refuse(LevelAccessor level, int chunkX, int chunkZ) {
        if (type == null || !(level instanceof WorldGenRegion region) || !org.kylebeep.legacyconnector.core.LegacyConfig.deniedKinds()) return;
        region.getChunk(chunkX, chunkZ).setData(type, Boolean.TRUE);
    }

    /** Whether the chunk whose animals would come now gets none. The refusal is used up with it. */
    public static boolean take(ChunkAccess chunk) {
        return type != null && chunk.hasData(type) && Boolean.TRUE.equals(chunk.removeData(type));
    }
}
