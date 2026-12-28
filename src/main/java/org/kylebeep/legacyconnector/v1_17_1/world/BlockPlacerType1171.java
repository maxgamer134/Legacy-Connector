package org.kylebeep.legacyconnector.v1_17_1.world;

import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;

/**
 * 1.16/1.17's {@code BlockPlacerType}: the codec of a kind of block placer ({@link BlockPlacer1171}); 1.18 dropped placers. Stand-in of forward stage
 * A2. Mods register their own in Forge's {@code ForgeRegistries.BLOCK_PLACER_TYPES}: a registry of the layer ({@code legacyconnector:block_placer_type_1171},
 * not synced) holds them, and a mod placer's {@code type()} names its codec when a random patch configuration is written or read as data.
 */
public class BlockPlacerType1171<P extends BlockPlacer1171> {
    public static final ResourceKey<Registry<BlockPlacerType1171<?>>> KEY =
            ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("legacyconnector", "block_placer_type_1171"));
    static final Registry<BlockPlacerType1171<?>> REGISTRY = new net.neoforged.neoforge.registries.RegistryBuilder<>(KEY).sync(false).create();

    private final Codec<P> codec;

    public BlockPlacerType1171(Codec<P> codec) {
        this.codec = codec;
    }

    public Codec<P> codec() {
        return codec;
    }

    /** Forge 36/37's {@code ForgeRegistries.BLOCK_PLACER_TYPES}. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry registry() {
        return new legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper(REGISTRY);
    }

    /** {@code Registry.BLOCK_PLACER_TYPES}. */
    public static Registry<BlockPlacerType1171<?>> vanillaRegistry() {
        return REGISTRY;
    }

    /** The registered name of {@code type}, or null. */
    static Identifier key(BlockPlacerType1171<?> type) {
        return type == null ? null : REGISTRY.getKey(type);
    }

    static BlockPlacerType1171<?> byName(String name) {
        Identifier id = Identifier.tryParse(name);
        return id == null ? null : REGISTRY.getValue(id);
    }
}
