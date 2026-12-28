package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * 1.20.1's core program {@code position_tex_lightmap_color} and its getter {@code GameRenderer.getPositionTexLightmapColorShader()}, both removed in
 * 1.20.5 (the vertex format {@code POSITION_TEX_LIGHTMAP_COLOR} stayed). The program files are the layer's copy that 1.16.5 immediate-mode draws use
 * (texture times vertex colour, fragments under alpha 0.1 dropped, times {@code ColorModulator}; the lightmap coordinates are read and not applied, as
 * in 1.20.1's program); this instance also turns on the alpha blending 1.20.1's program file asked for, which a 1.21.1 program file cannot
 * ({@link PositionTexColorNormalShaderClient1201.Blending}), and has a name of its own beside the 1.16.5 one.
 */
public final class PositionTexLightmapColorClient1201 {
    private static volatile ShaderInstance shader;

    private PositionTexLightmapColorClient1201() {}

    /** The registration on the mod bus ({@code Forge1201Client}). */
    public static void register(RegisterShadersEvent event) {
        shader = null; // a resource reload closes the previous program
        try {
            event.registerShader(new PositionTexColorNormalShaderClient1201.Blending(event.getResourceProvider(),
                    Identifier.fromNamespaceAndPath("legacyconnector", "position_tex_lightmap_color_1201"), DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR),
                    loaded -> shader = loaded);
        } catch (IOException | RuntimeException error) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("Could not load the 1.20.1 position_tex_lightmap_color shader", error);
        }
    }

    /**
     * The call row's helper for {@code GameRenderer.getPositionTexLightmapColorShader()}: the program, or (when it did not load) the 1.16.5
     * instance of the same files (no blending of its own), or as a last resort vanilla's position_tex_color program (the same code; a draw in this
     * format is then repacked without the lightmap, {@link LightmapColorDraws1201}, as it is under a shader pack).
     */
    /** The program when it loaded (the draw path tells it from vanilla's). */
    static ShaderInstance loaded() {
        return shader;
    }

    public static ShaderInstance get() {
        ShaderInstance current = shader;
        if (current != null) return current;
        ShaderInstance legacy = org.kylebeep.legacyconnector.v1_16_5.client.CoreShaders1165.positionTexLightmapColor();
        return legacy != null ? legacy : GameRenderer.getPositionTexColorShader();
    }
}
