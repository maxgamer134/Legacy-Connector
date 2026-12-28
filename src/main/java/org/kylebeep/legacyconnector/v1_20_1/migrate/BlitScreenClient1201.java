package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.io.IOException;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * 1.20.1's {@code DefaultVertexFormat.BLIT_SCREEN} (position, uv, colour) and its {@code blit_screen} program, as a mod reaches it through
 * {@code GameRenderer.blitShader}.
 * <p>
 * 1.21.1 kept both names but changed them: its {@code BLIT_SCREEN} is position only and its {@code blit_screen} program takes a position in 0..1,
 * derives the texture coordinate from it and has no matrices, colour or blending. A 1.20.1 mod that fills a buffer of this format (position in its own
 * projection, uv, colour) lost the uv and colour on the 1.21.1 format and drew it wrongly with the 1.21.1 program. The layer keeps 1.20.1's format
 * (attribute names {@code Position}, {@code UV}, {@code Color} in this order) and its own program {@code legacyconnector:blit_screen} with 1.20.1's
 * behaviour: projection times model view times position, {@code DiffuseSampler} times vertex colour times {@code ColorModulator}, alpha blending.
 * Minecraft's own screen blit keeps the 1.21.1 field and program.
 */
public final class BlitScreenClient1201 {
    /** 1.20.1's element order and attribute names. */
    public static final VertexFormat FORMAT = VertexFormat.builder()
            .add("Position", VertexFormatElement.POSITION)
            .add("UV", VertexFormatElement.UV0)
            .add("Color", VertexFormatElement.COLOR)
            .build();

    private static volatile ShaderInstance shader;

    private BlitScreenClient1201() {}

    /** The field row's helper for {@code DefaultVertexFormat.BLIT_SCREEN}. */
    public static VertexFormat format() {
        return FORMAT;
    }

    /** The registration on the mod bus ({@code Forge1201Client}). */
    public static void register(RegisterShadersEvent event) {
        shader = null; // a resource reload closes the previous program
        try {
            event.registerShader(new PositionTexColorNormalShaderClient1201.Blending(event.getResourceProvider(),
                    Identifier.fromNamespaceAndPath("legacyconnector", "blit_screen"), FORMAT), loaded -> shader = loaded);
        } catch (IOException | RuntimeException error) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("Could not load the 1.20.1 blit_screen shader", error);
        }
    }

    /**
     * The field row's helper for {@code GameRenderer.blitShader} read by a mod: the layer's program, or (when it did not load) vanilla's
     * {@code position_tex_color}, whose attributes are position, uv and colour in this order (APPROXIMATION: it samples {@code Sampler0}, not
     * {@code DiffuseSampler}, and blends only as the caller set it).
     */
    public static ShaderInstance blitShader(GameRenderer renderer) {
        ShaderInstance current = shader;
        return current != null ? current : GameRenderer.getPositionTexColorShader();
    }
}
