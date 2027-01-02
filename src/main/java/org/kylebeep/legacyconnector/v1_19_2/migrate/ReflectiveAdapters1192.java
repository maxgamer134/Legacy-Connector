package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

/**
 * Forward stage C (1.19.2 to 1.20.1): stand-ins for 1.19.2 INSTANCE members that mods look up by reflection and that 1.19.3 moved elsewhere. As
 * {@code ReflectiveAdapters1201}: each is static and takes the old receiver first ({@code Reflect1201.methodInvoke} passes it).
 */
public final class ReflectiveAdapters1192 {
    private ReflectiveAdapters1192() {
    }

    /** The stand-in for a reflective lookup of a 1.19.2 member, or null. */
    public static Method find(Class<?> owner, String name, Class<?>... params) {
        try {
            if (owner == ChunkGenerator.class && "getPlacementsForStructure".equals(name) && params.length == 2 && params[0] == Holder.class
                    && params[1] == RandomState.class)
                return ReflectiveAdapters1192.class.getMethod("getPlacementsForStructure", ChunkGenerator.class, Holder.class, RandomState.class);
            // 1.18.2's private RegistryAccess.blankWriteable(): libraries make their own copy of the built-in registries with it
            if (owner == net.minecraft.core.RegistryAccess.class && "blankWriteable".equals(name) && params.length == 0)
                return org.kylebeep.legacyconnector.v1_18_2.world.WritableAccess1182.View.class.getMethod("builtinCopy");
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
        return null;
    }

    /**
     * {@code ChunkGenerator.getPlacementsForStructure(structure, randomState)} (1.19.2): 1.19.3 moved the structure placements of a generator to the level's
     * {@code ChunkGeneratorStructureState}; it is the one of the level this generator generates (none before a world runs: no placements, as 1.19.2
     * answered for a generator without the structure).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List<StructurePlacement> getPlacementsForStructure(ChunkGenerator generator, Holder structure, RandomState randomState) {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            for (ServerLevel level : server.getAllLevels()) {
                if (level.getChunkSource().getGenerator() == generator) {
                    return level.getChunkSource().getGeneratorState().getPlacementsForStructure((Holder<Structure>) structure);
                }
            }
        }
        return List.of();
    }
}
