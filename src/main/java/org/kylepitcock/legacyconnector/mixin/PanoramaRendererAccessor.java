package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.client.renderer.CubeMap;
import net.minecraft.client.renderer.PanoramaRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The panorama renderer's own cube map ({@link PanoramaRenderer1201Mixin}). */
@Mixin(PanoramaRenderer.class)
public interface PanoramaRendererAccessor {
    @Accessor("cubeMap")
    CubeMap legacyconnector$getCubeMap();
}
