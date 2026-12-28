package org.kylebeep.legacyconnector.v1_18_2.world;

import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.ChunkGenerator;

/**
 * Forge 1.18.2's {@code ForgeWorldPreset}, the entry type of Forge's world type registry ({@code forge:world_types}). 1.19 made world presets data
 * driven and Forge dropped the class; Forge 40 still posted a {@code RegistryEvent.Register<ForgeWorldPreset>}, as the last registry event, and libraries
 * compare the event's type with this class to run work after every registry had its event (Architectury's vanilla registry post step).
 * {@link org.kylebeep.legacyconnector.v1_18_2.Registry1182#afterRegisterEvents} posts that event with an empty registry of its own: a world type a mod
 * registers there becomes a data world preset on the create-world screen ({@link WorldPresets1182}), whose generator the type's factory builds per
 * world seed ({@link WorldPresetGenerator1182}). A mod builds its type from a chunk generator factory (Forge 40's constructors below).
 */
public class ForgeWorldPreset1182 {
    /** Forge 40's {@code IChunkGeneratorFactory}: the overworld generator of a world of this type. */
    public interface IChunkGeneratorFactory {
        ChunkGenerator createChunkGenerator(RegistryAccess registryAccess, long seed, String generatorSettings);
    }

    /** Forge 40's {@code IBasicChunkGeneratorFactory}: a factory that takes no generator settings. */
    public interface IBasicChunkGeneratorFactory extends IChunkGeneratorFactory {
        ChunkGenerator createChunkGenerator(RegistryAccess registryAccess, long seed);

        @Override
        default ChunkGenerator createChunkGenerator(RegistryAccess registryAccess, long seed, String generatorSettings) {
            return createChunkGenerator(registryAccess, seed);
        }
    }

    private final IChunkGeneratorFactory factory;

    public ForgeWorldPreset1182() {
        this((IChunkGeneratorFactory) null);
    }

    public ForgeWorldPreset1182(IChunkGeneratorFactory factory) {
        this.factory = factory;
    }

    public ForgeWorldPreset1182(IBasicChunkGeneratorFactory factory) {
        this((IChunkGeneratorFactory) factory);
    }

    /** The generator the type's factory makes; null for a type made without one. */
    public ChunkGenerator createChunkGenerator(RegistryAccess registryAccess, long seed, String generatorSettings) {
        return factory == null ? null : factory.createChunkGenerator(registryAccess, seed, generatorSettings);
    }

    /** Forge 40: {@code generator.<namespace>.<path>} of the registry name (a mod overrides it for its own key). */
    public String getTranslationKey() {
        Identifier name = org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182.getRegistryName(this);
        return name == null ? "generator.unnamed" : "generator." + name.getNamespace() + "." + name.getPath();
    }

    public Component getDisplayName() {
        return Component.translatable(getTranslationKey());
    }
}
