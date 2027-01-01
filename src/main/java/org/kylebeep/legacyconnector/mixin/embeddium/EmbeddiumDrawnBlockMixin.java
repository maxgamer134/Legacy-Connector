package org.kylebeep.legacyconnector.mixin.embeddium;

import org.kylebeep.legacyconnector.compat.DrawnBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): the block being drawn can be asked for its place ({@link DrawnBlock}). */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.api.render.chunk.BlockRenderContext", remap = false)
public abstract class EmbeddiumDrawnBlockMixin implements DrawnBlock {
}
