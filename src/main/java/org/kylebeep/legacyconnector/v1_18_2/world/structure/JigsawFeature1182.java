package org.kylebeep.legacyconnector.v1_18_2.world.structure;

import com.mojang.serialization.Codec;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;

/**
 * Minecraft 1.18.2's {@code JigsawFeature}: a structure assembled from template pools, which mods extended for their own jigsaw structures. It starts
 * where the mod's predicate allows, at the chunk's corner and the given height, and is put together as the game assembles a jigsaw.
 */
public class JigsawFeature1182 extends StructureFeature1182<JigsawConfiguration1182> {
    public JigsawFeature1182(Codec<JigsawConfiguration1182> codec, int startY, boolean expansionHack, boolean projectStartToHeightmap,
            Predicate<PieceGeneratorSupplier1182.Context<JigsawConfiguration1182>> predicate) {
        super(codec, context -> predicate.test(context)
                ? JigsawPlacement1182.addPieces(context, null, new BlockPos(context.chunkPos().getMinBlockX(), startY, context.chunkPos().getMinBlockZ()),
                        expansionHack, projectStartToHeightmap)
                : Optional.empty());
    }
}
