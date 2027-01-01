package org.kylebeep.legacyconnector.core.worldgen;

import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** The codec of the generator that code dimensions are written with, registered as the mod does it when the game starts: nothing is written without it. */
public final class CodeDimensionCodecs {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("legacyconnector", "code_dimension");

    private CodeDimensionCodecs() {}

    public static synchronized void register() {
        if (BuiltInRegistries.CHUNK_GENERATOR.containsKey(ID)) return;
        MappedRegistry<?> generators = (MappedRegistry<?>) BuiltInRegistries.CHUNK_GENERATOR;
        generators.unfreeze();
        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, ID, CodeDimensionGenerator.CODEC);
        generators.freeze();
    }
}
