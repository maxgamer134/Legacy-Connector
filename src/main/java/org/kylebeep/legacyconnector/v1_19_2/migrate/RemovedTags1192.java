package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.Locale;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/**
 * Vanilla tag constants 1.20 removed (forward/1.19.2/mc-fields.tsv): the tag keeps its old id, and the layer's data pack gives it the 1.19.2 contents
 * (data/minecraft/tags/block), so a 1.19.2 data pack that adds to it still merges into it. {@code REPLACEABLE_PLANTS} became part of
 * {@code REPLACEABLE_BY_TREES}, which also holds leaves and water plants: not the same set.
 */
public final class RemovedTags1192 {
    private RemovedTags1192() {
    }

    /** {@code BlockTags.NAME} of a removed tag: {@code minecraft:name}. */
    public static TagKey<Block> blockTag(String field) {
        return TagKey.create(Registries.BLOCK, Identifier.withDefaultNamespace(field.toLowerCase(Locale.ROOT)));
    }
}
