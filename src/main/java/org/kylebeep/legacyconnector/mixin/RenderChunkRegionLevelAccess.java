package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The level a chunk meshing region was copied from (for {@link BlockAndTintGetterSkyLightHookMixin}). */
@Mixin(RenderSectionRegion.class)
public interface RenderChunkRegionLevelAccess {
    @Accessor("level")
    Level legacyconnector$level();
}
