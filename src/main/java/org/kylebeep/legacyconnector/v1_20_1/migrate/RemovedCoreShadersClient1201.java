package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * {@code GameRenderer.getBlockShader()} and {@code getNewEntityShader()} (1.17-1.19.4): the core programs of the {@code BLOCK} and {@code NEW_ENTITY}
 * vertex formats, which 1.20 removed with their getters. Mods drew models and textured quads in those formats with them; without a program the
 * draw shows nothing. Both programs multiplied the texture by the vertex colour and {@code ColorModulator}, with alpha blending (the program files'
 * {@code blend} block, which 1.20.5 dropped): the layer's programs {@code legacyconnector:block} and {@code legacyconnector:new_entity} do the same,
 * turning that blending on for their own draws.
 */
public final class RemovedCoreShadersClient1201 {
    private static volatile ShaderInstance block;
    private static volatile ShaderInstance newEntity;

    private RemovedCoreShadersClient1201() {}

    /** The registration on the mod bus ({@code Forge1201Client}). */
    public static void register(RegisterShadersEvent event) {
        block = null; // a resource reload closes the previous programs
        newEntity = null;
        load(event, "block", DefaultVertexFormat.BLOCK, loaded -> block = loaded);
        load(event, "new_entity", DefaultVertexFormat.NEW_ENTITY, loaded -> newEntity = loaded);
    }

    private static void load(RegisterShadersEvent event, String name, VertexFormat format, java.util.function.Consumer<ShaderInstance> sink) {
        try {
            event.registerShader(new PositionTexColorNormalShaderClient1201.Blending(event.getResourceProvider(),
                    Identifier.fromNamespaceAndPath("legacyconnector", name), format), sink);
        } catch (IOException | RuntimeException error) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("Could not load the legacy {} shader", name, error);
        }
    }

    /**
     * The call row's helper for {@code getBlockShader()}: the program, or vanilla's solid block program (same format) when it did not load or while
     * an Iris shader pack replaces the core shaders ({@link LayerPrograms1201}).
     */
    public static ShaderInstance block() {
        return LayerPrograms1201.pick(block, GameRenderer::getRendertypeSolidShader);
    }

    /**
     * The call row's helper for {@code getNewEntityShader()}: the program, or vanilla's translucent entity program (same format) when it did not load
     * or while an Iris shader pack replaces the core shaders ({@link LayerPrograms1201}).
     */
    public static ShaderInstance newEntity() {
        return LayerPrograms1201.pick(newEntity, GameRenderer::getRendertypeEntityTranslucentShader);
    }

    /**
     * The call row's helper for {@code getRendertypeTranslucentNoCrumblingShader()} (1.17-1.20.4): the same program, or vanilla's translucent block program
     * when it did not load or while an Iris shader pack replaces the core shaders (the solid one would draw glass opaque).
     */
    public static ShaderInstance noCrumbling() {
        return LayerPrograms1201.pick(block, GameRenderer::getRendertypeTranslucentShader);
    }

    private static RenderStateShard.ShaderStateShard noCrumbling;

    /**
     * {@code RenderStateShard.RENDERTYPE_TRANSLUCENT_NO_CRUMBLING_SHADER} (1.17-1.20.4). Its program had the {@code BLOCK} format, the blending, the
     * sources and the uniforms of {@link #block()}: texture by vertex colour, without the light map, fog and chunk offset of the translucent program.
     */
    public static synchronized RenderStateShard.ShaderStateShard noCrumblingShard() {
        if (noCrumbling == null) noCrumbling = new RenderStateShard.ShaderStateShard(RemovedCoreShadersClient1201::noCrumbling);
        return noCrumbling;
    }

    private static RenderType noCrumblingType;
    private static RenderType noCrumblingType1165;

    /**
     * {@code RenderType.translucentNoCrumbling()} of 1.17 to 1.20.4, as its static initialiser built it: the translucent state with the program above, not
     * affected by breaking blocks. It is no chunk layer: a block given it is not drawn with the chunk, as before.
     */
    public static synchronized RenderType translucentNoCrumbling() {
        if (noCrumblingType == null) noCrumblingType = noCrumblingType(noCrumblingShard());
        return noCrumblingType;
    }

    /** The one of 1.14.4 to 1.16.5, without a program of its own: the state's light map and the fog applied, which the translucent program does. */
    public static synchronized RenderType translucentNoCrumbling1165() {
        if (noCrumblingType1165 == null) noCrumblingType1165 = noCrumblingType(RenderStateShard.RENDERTYPE_TRANSLUCENT_SHADER);
        return noCrumblingType1165;
    }

    private static RenderType noCrumblingType(RenderStateShard.ShaderStateShard program) {
        return RenderType.create("translucent_no_crumbling", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 262144, false, true,
                RenderType.CompositeState.builder().setLightmapState(RenderStateShard.LIGHTMAP).setShaderState(program)
                        .setTextureState(RenderStateShard.BLOCK_SHEET_MIPPED).setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setOutputState(RenderStateShard.TRANSLUCENT_TARGET).createCompositeState(true));
    }
}
