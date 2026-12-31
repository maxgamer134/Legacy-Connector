package org.kylebeep.legacyconnector.mixin;

import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.Map;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The maps of a chunk's structure starts and references themselves, to put a new one in the place of one that others may be reading ({@code StructureMarks}). */
@Mixin(ChunkAccess.class)
public interface ChunkStructuresAccess {
    @Accessor("structureStarts")
    Map<Structure, StructureStart> legacyconnector$starts();

    @Mutable
    @Accessor("structureStarts")
    void legacyconnector$setStarts(Map<Structure, StructureStart> starts);

    @Accessor("structuresRefences")
    Map<Structure, LongSet> legacyconnector$references();

    @Mutable
    @Accessor("structuresRefences")
    void legacyconnector$setReferences(Map<Structure, LongSet> references);
}
