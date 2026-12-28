package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.io.IOException;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * 1.20.1's {@code DefaultVertexFormat.POSITION_COLOR_TEX} and its core program {@code position_color_tex}, both removed in 1.20.5.
 * <p>
 * A vertex format is an element order, not only a set: a buffer feeds element {@code i} of its own format to attribute {@code i}, and a
 * program numbers its attributes in the order of the format it was loaded with. Standing in {@code POSITION_TEX_COLOR} (same elements, other
 * order) is therefore wrong whenever the draw's program was loaded with another order: a render type of this format drawn with a vanilla
 * program of the {@code BLOCK} order (the beacon beam program, say) got its texture coordinates as colour and its colour as texture coordinates,
 * which mostly drew nothing. The layer keeps 1.20.1's order (position, colour, uv) in its own format, and its program
 * {@code legacyconnector:position_color_tex} is 1.20.1's (texture times vertex colour, fragments under alpha 0.1 dropped, times
 * {@code ColorModulator}), loaded with that format and with the alpha blending of 1.20.1's program file ({@link PositionTexColorNormalShaderClient1201.Blending}).
 */
public final class PositionColorTexClient1201 {
    /** 1.20.1's element order and attribute names. */
    public static final VertexFormat FORMAT = VertexFormat.builder()
            .add("Position", VertexFormatElement.POSITION)
            .add("Color", VertexFormatElement.COLOR)
            .add("UV0", VertexFormatElement.UV0)
            .build();

    private static volatile ShaderInstance shader;
    private static RenderStateShard.ShaderStateShard shard;

    private PositionColorTexClient1201() {}

    /** The field row's helper for {@code DefaultVertexFormat.POSITION_COLOR_TEX}. */
    public static VertexFormat format() {
        return FORMAT;
    }

    /** The registration on the mod bus ({@code Forge1201Client}). */
    public static void register(RegisterShadersEvent event) {
        shader = null; // a resource reload closes the previous program
        try {
            event.registerShader(new PositionTexColorNormalShaderClient1201.Blending(event.getResourceProvider(),
                    Identifier.fromNamespaceAndPath("legacyconnector", "position_color_tex"), FORMAT), loaded -> shader = loaded);
        } catch (IOException | RuntimeException error) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("Could not load the 1.20.1 position_color_tex shader", error);
        }
    }

    /**
     * The call row's helper for {@code GameRenderer.getPositionColorTexShader()}: the program, or vanilla's beacon beam program, whose first three
     * attributes are position, colour and uv in this order (APPROXIMATION: it adds fog), when the program did not load or while an Iris shader pack
     * replaces the core shaders: Iris skips a draw with a program it did not make there and answers its own for vanilla's getters, as it did
     * for 1.20.1's {@code position_color_tex} (a model drawn in this format drew nothing under a pack).
     */
    public static ShaderInstance get() {
        return LayerPrograms1201.pick(shader, GameRenderer::getRendertypeBeaconBeamShader);
    }

    /** The field rows' helper for {@code RenderStateShard.POSITION_COLOR_TEX_SHADER}. */
    public static synchronized RenderStateShard.ShaderStateShard shaderShard() {
        if (shard == null) shard = new RenderStateShard.ShaderStateShard(PositionColorTexClient1201::get);
        return shard;
    }
}
