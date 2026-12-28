package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * {@code GameRenderer.getPositionTexColorNormalShader()} (1.20.1): the core program of the {@code POSITION_TEX_COLOR_NORMAL} format, which 1.20.1 drew its
 * clouds with and mods draw skies and rendered textures with. 1.20.5 renamed the program {@code rendertype_clouds} (same vertex and fragment code but an unused
 * normal output) and dropped the {@code blend} block of program files, which turned on alpha blending (source alpha, one minus source alpha) whenever
 * 1.20.1 applied the program. The layer's program {@code legacyconnector:position_tex_color_normal} uses vanilla's {@code rendertype_clouds} sources, and
 * this instance turns that blending on for its own draws and puts the previous blend state back afterwards.
 */
public final class PositionTexColorNormalShaderClient1201 {
    private static volatile ShaderInstance shader;

    private PositionTexColorNormalShaderClient1201() {}

    /** The registration on the mod bus ({@code Forge1201Client}). */
    public static void register(RegisterShadersEvent event) {
        shader = null; // a resource reload closes the previous program
        try {
            event.registerShader(new Blending(event.getResourceProvider(), Identifier.fromNamespaceAndPath("legacyconnector", "position_tex_color_normal"),
                    DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL),
                    loaded -> shader = loaded);
        } catch (IOException | RuntimeException error) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("Could not load the 1.20.1 position_tex_color_normal shader", error);
        }
    }

    /**
     * The call row's helper: the program, or vanilla's clouds program (the same code, without the blending) when it did not load or while an Iris
     * shader pack replaces the core shaders ({@link LayerPrograms1201}).
     */
    public static ShaderInstance get() {
        return LayerPrograms1201.pick(shader, GameRenderer::getRendertypeCloudsShader);
    }

    /**
     * The 1.17-1.20.4 program files' {@code "blend": {"func": "add", "srcrgb": "srcalpha", "dstrgb": "1-srcalpha"}} while the program draws (also
     * {@link RemovedCoreShadersClient1201}).
     */
    static final class Blending extends ShaderInstance {
        private boolean wasEnabled;
        private int srcRgb;
        private int dstRgb;
        private int srcAlpha;
        private int dstAlpha;
        private boolean applied;

        Blending(ResourceProvider resources, Identifier name, com.mojang.blaze3d.vertex.VertexFormat format) throws IOException {
            super(resources, name, format);
        }

        @Override
        public void apply() {
            if (!applied) {
                GlStateManager.BlendState blend = GlStateManager.BLEND;
                wasEnabled = blend.mode.enabled;
                srcRgb = blend.srcRgb;
                dstRgb = blend.dstRgb;
                srcAlpha = blend.srcAlpha;
                dstAlpha = blend.dstAlpha;
                applied = true;
            }
            RenderSystem.enableBlend();
            RenderSystem.blendEquation(org.lwjgl.opengl.GL14.GL_FUNC_ADD);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            super.apply();
        }

        @Override
        public void clear() {
            super.clear();
            if (!applied) return;
            applied = false;
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (wasEnabled) RenderSystem.enableBlend();
            else RenderSystem.disableBlend();
        }
    }
}
