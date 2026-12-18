package org.kylepitcock.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * Core programs for vertex formats 1.21.1 still has but no longer draws with a program of its own, so 1.16.5 immediate-mode draws
 * ({@code Render1165.begin}) in them get a shader whose attributes match: {@code POSITION_TEX_LIGHTMAP_COLOR} (its program and
 * {@code GameRenderer.getPositionTexLightmapColorShader} went in 1.20.5).
 */
public final class CoreShaders1165 {
    private static volatile ShaderInstance positionTexLightmapColor;

    private CoreShaders1165() {}

    /** On the mod bus ({@code Client1165.install}). */
    public static void register(RegisterShadersEvent event) {
        positionTexLightmapColor = null; // a resource reload closes the previous program
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath("legacyconnector", "position_tex_lightmap_color"), DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR),
                    loaded -> positionTexLightmapColor = loaded);
        } catch (IOException | RuntimeException error) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("Could not load the position_tex_lightmap_color shader", error);
        }
    }

    /** The program, or null while it is not loaded (the caller's shader then stays, as before). */
    public static ShaderInstance positionTexLightmapColor() {
        return positionTexLightmapColor;
    }
}
