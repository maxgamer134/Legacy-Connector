package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.util.function.Supplier;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;

/**
 * The fixed-function OpenGL state 1.17 removed (forward stage A1, 1.16.5 -> 1.17.1), translated to what replaced it:
 * <ul>
 *   <li>the current color ({@code color4f}) is the shader color;</li>
 *   <li>the GL model-view matrix ({@code pushMatrix}, {@code translatef}, ...) is {@link RenderSystem#getModelViewStack()}, applied after each change;</li>
 *   <li>the bound texture ({@code TextureManager.bind}) is shader texture 0;</li>
 *   <li>{@code BufferBuilder.begin(int glMode, format)} takes a {@link VertexFormat.Mode}, and the draw needs a shader: the one of the format, as
 *       1.17's own code picks it;</li>
 *   <li>alpha test, lighting, normal rescaling, shade model and color material have no state any more (the core shaders discard transparent
 *       fragments and light per vertex themselves): no-ops.</li>
 * </ul>
 */
public final class Render1165 {
    private Render1165() {}

    private static final int GL_POINTS = 0, GL_LINES = 1, GL_LINE_LOOP = 2, GL_LINE_STRIP = 3, GL_TRIANGLES = 4, GL_TRIANGLE_STRIP = 5,
            GL_TRIANGLE_FAN = 6, GL_QUADS = 7, GL_QUAD_STRIP = 8, GL_POLYGON = 9;
    private static final int GL_MODELVIEW = 0x1700;
    private static final int GL_PROJECTION = 0x1701;
    private static final int GL_TEXTURE = 0x1702;

    /**
     * {@code glMatrixMode}: the model-view and projection matrices exist as state the layer can reach; the texture matrix of the active unit is kept for
     * the fixed-function programs ({@link GlFixed1165#textureMatrix}).
     */
    private static int matrixMode = GL_MODELVIEW;

    // ------------------------------------------------------------------ color

    /** The GL current colour a 1.16.5 or older mod set last, when it is not white. */
    private static float[] glColor;

    public static void color4f(float r, float g, float b, float a) {
        if (org.kylebeep.legacyconnector.v1_16_5.client.Immediate1165.color(r, g, b, a)) return; // inside glBegin: the next vertices' colour
        currentColor(r, g, b, a);
    }

    /** Makes this the GL current colour (outside glBegin). */
    public static void currentColor(float r, float g, float b, float a) {
        glColor = r == 1.0F && g == 1.0F && b == 1.0F && a == 1.0F ? null : new float[] {r, g, b, a};
        RenderSystem.setShaderColor(r, g, b, a);
    }

    /**
     * Before text or a plain fill, whose vertices carry their colour: up to 1.16.5 the GL current colour had no part in those, the 1.17 shaders multiply by the
     * shader colour. A colour left by {@link #color4f} is put aside (the answer, for {@link #endVertexColor}); one a 1.17+ mod set as shader colour stays.
     */
    public static float[] beginVertexColor() {
        float[] gl = glColor;
        if (gl == null || !java.util.Arrays.equals(gl, RenderSystem.getShaderColor())) return null;
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        return gl;
    }

    public static void endVertexColor(float[] aside) {
        if (aside != null) RenderSystem.setShaderColor(aside[0], aside[1], aside[2], aside[3]);
    }

    public static void color3f(float r, float g, float b) {
        if (org.kylebeep.legacyconnector.v1_16_5.client.Immediate1165.color(r, g, b, 1.0F)) return;
        currentColor(r, g, b, 1.0F);
    }

    // ------------------------------------------------------------------ texture

    /**
     * {@code TextureManager.bind(location)}: 1.16 bound the texture in GL, on the active unit. Bound there too, not only in slot 0, which the next draw
     * with a shader of the game's samples: a mod's own program samples the unit, and {@code glTexParameteri} after the bind means this texture.
     */
    public static void bind(TextureManager manager, ResourceLocation location) {
        RenderSystem.setShaderTexture(0, location);
        if (RenderSystem.isOnRenderThread()) bindTexture(manager.getTexture(location).getId());
    }

    /** The shader texture slots ({@code RenderSystem.setShaderTexture}): 1.21.1 binds slot {@code i} to the program's {@code Sampler<i>}. */
    private static final int SHADER_TEXTURES = 12;

    /**
     * A mod's raw texture bind on the active unit: {@code GlStateManager.bindTexture}, {@code RenderSystem.bindTexture}, {@code Texture.bindTexture},
     * {@code GL11.glBindTexture(GL_TEXTURE_2D, id)}. 1.16's draws sampled the texture bound to each unit in GL; 1.17+ programs sample the shader
     * texture slots, bound by {@code ShaderInstance.apply}. So the texture also goes to the slot of the unit it was bound on: unit 0 is the texture,
     * units 1 and 2 the overlay and the lightmap in both versions (1.16 bound them to GL_TEXTURE1/2, 1.21.1 to Sampler1/2). A draw then samples what
     * the mod bound last, as in 1.16, until a render type's shard or another bind sets the slot again.
     */
    public static void bindTexture(int texture) {
        RenderSystem.bindTexture(texture);
        shaderTextureOfActiveUnit(texture);
    }

    /** {@code texture.bindTexture()} (1.16 {@code Texture.bindTexture}, 1.21.1 {@code AbstractTexture.bind}): see {@link #bindTexture(int)}. */
    public static void bindTexture(net.minecraft.client.renderer.texture.AbstractTexture texture) {
        texture.bind();
        shaderTextureOfActiveUnit(texture.getId());
    }

    private static void shaderTextureOfActiveUnit(int texture) {
        int unit = com.mojang.blaze3d.platform.GlStateManager._getActiveTexture() - org.lwjgl.opengl.GL13.GL_TEXTURE0;
        if (unit >= 0 && unit < SHADER_TEXTURES) RenderSystem.setShaderTexture(unit, texture);
    }

    /**
     * {@code Framebuffer.bindRead()}: 1.16 bound the target's colour texture in GL, and the fixed-function draw after it sampled
     * that. 1.17+ shaders sample {@link RenderSystem}'s slot 0 instead, so the target's texture goes there too (else the quad
     * samples whatever texture was set last, e.g. the block atlas).
     */
    public static void bindRead(com.mojang.blaze3d.pipeline.RenderTarget target) {
        target.bindRead();
        RenderSystem.setShaderTexture(0, target.getColorTextureId());
    }

    // ------------------------------------------------------------------ model-view matrix

    private static Matrix4fStack stack() {
        return RenderSystem.getModelViewStack();
    }

    private static boolean modelView() {
        return matrixMode == GL_MODELVIEW;
    }

    /** The projection matrix is reachable too (1.21.1's {@code RenderSystem} projection, see {@link Projection1165}). */
    static boolean projection() {
        return matrixMode == GL_PROJECTION;
    }

    /** A push or pop of the texture matrix stack: GL ignores one that over- or underflows (a stack error), so does this. */
    private static void stackOp(Runnable op) {
        try {
            op.run();
        } catch (IllegalStateException e) {
            // GL_STACK_OVERFLOW / GL_STACK_UNDERFLOW: the matrix stays
        }
    }

    /** The texture matrix of the active unit while {@code matrixMode(GL_TEXTURE)} is in force, or null. */
    private static org.joml.Matrix4fStack texture() {
        return matrixMode == GL_TEXTURE ? GlFixed1165.textureMatrix() : null;
    }

    public static void pushMatrix() {
        if (!modelView()) {
            if (projection()) Projection1165.push();
            else if (texture() != null) stackOp(() -> texture().pushMatrix());
            return;
        }
        stack().pushMatrix();
    }

    public static void popMatrix() {
        if (!modelView()) {
            if (projection()) Projection1165.pop();
            else if (texture() != null) stackOp(() -> texture().popMatrix());
            return;
        }
        stack().popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    public static void translatef(float x, float y, float z) {
        if (!modelView()) {
            if (projection()) Projection1165.mul(new Matrix4f().translation(x, y, z));
            else if (texture() != null) texture().translate(x, y, z);
            return;
        }
        stack().translate(x, y, z);
        RenderSystem.applyModelViewMatrix();
    }

    public static void translated(double x, double y, double z) {
        translatef((float) x, (float) y, (float) z);
    }

    public static void scalef(float x, float y, float z) {
        if (!modelView()) {
            if (projection()) Projection1165.mul(new Matrix4f().scaling(x, y, z));
            else if (texture() != null) texture().scale(x, y, z);
            return;
        }
        stack().scale(x, y, z);
        RenderSystem.applyModelViewMatrix();
    }

    public static void scaled(double x, double y, double z) {
        scalef((float) x, (float) y, (float) z);
    }

    /** {@code glRotatef(angle in degrees, axis)}; GL normalizes the axis, so the rotation does too. */
    public static void rotatef(float degrees, float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        if (length == 0.0F) return;
        if (!modelView()) {
            if (projection()) Projection1165.mul(new Matrix4f().rotation((float) Math.toRadians(degrees), x / length, y / length, z / length));
            else if (texture() != null) texture().rotate((float) Math.toRadians(degrees), x / length, y / length, z / length);
            return;
        }
        stack().rotate((float) Math.toRadians(degrees), x / length, y / length, z / length);
        RenderSystem.applyModelViewMatrix();
    }

    public static void multMatrix(Matrix4f matrix) {
        if (!modelView()) {
            if (projection()) Projection1165.mul(matrix);
            else if (texture() != null) texture().mul(matrix);
            return;
        }
        stack().mul(matrix);
        RenderSystem.applyModelViewMatrix();
    }

    public static void loadIdentity() {
        if (!modelView()) {
            if (projection()) Projection1165.identity();
            else if (texture() != null) texture().identity();
            return;
        }
        stack().identity();
        RenderSystem.applyModelViewMatrix();
    }

    /** The matrix mode set last ({@code GL_MODELVIEW} at start), for an attribute push of {@code GL_TRANSFORM_BIT}. */
    public static int currentMatrixMode() {
        return matrixMode;
    }

    public static void matrixMode(int mode) {
        matrixMode = mode;
    }

    public static int matrixMode() {
        return matrixMode;
    }

    // ------------------------------------------------------------------ lighting and state that no longer exists

    /** A white lightmap: what a lightmap lookup gives with the lightmap switched off in GL 1.x. Made on first use (render thread). */
    private static net.minecraft.resources.ResourceLocation fullBright;

    /**
     * 1.16's {@code LightTexture.turnOffLightLayer()} (MCP {@code disableLightmap}): GL 1.x switched the lightmap's texture unit off, so what was
     * drawn next took its vertex colour as it is, full bright (IE's glowing shader layers, say). 1.21.1's binds texture 0 to the lightmap
     * sampler instead, which the core shaders that read the lightmap ({@code rendertype_translucent} and the rest) sample as black: the layer
     * drew dark. A white lightmap gives GL's result in every shader, a pack's too. {@code turnOnLightLayer} binds the game's lightmap back.
     */
    public static void turnOffLightLayer(net.minecraft.client.renderer.LightTexture lights) {
        RenderSystem.setShaderTexture(2, fullBright());
    }

    static net.minecraft.resources.ResourceLocation fullBright() {
        if (fullBright == null) {
            com.mojang.blaze3d.platform.NativeImage white = new com.mojang.blaze3d.platform.NativeImage(16, 16, false);
            white.fillRect(0, 0, 16, 16, 0xFFFFFFFF);
            net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "lightmap_full_bright");
            Minecraft.getInstance().getTextureManager().register(id, new net.minecraft.client.renderer.texture.DynamicTexture(white));
            fullBright = id;
        }
        return fullBright;
    }

    /** {@code Lighting.turnBackOn()} (1.16's standard item lighting): the two item lights of 1.21.1. */
    public static void turnBackOn() {
        Lighting.setupFor3DItems();
    }

    /** The fog start {@code disableFog()} replaced (NaN: fog is on). */
    private static float fogStartBeforeOff = Float.NaN;

    /** {@code disableFog()}: 1.17's fog is shader state; turned off the way 1.17 code does it, keeping the start for {@link #enableFog}. */
    public static void noFog() {
        if (Float.isNaN(fogStartBeforeOff)) fogStartBeforeOff = RenderSystem.getShaderFogStart();
        FogRenderer.setupNoFog();
    }

    /** Whether fog is switched off by {@code disableFog()} and nothing has set fog since (the fog switch 1.16's {@code GL_ENABLE_BIT} saved). */
    public static boolean fogOff() {
        return !Float.isNaN(fogStartBeforeOff) && RenderSystem.getShaderFogStart() == Float.MAX_VALUE;
    }

    /** {@code enableFog()}: the fog start {@code disableFog()} replaced comes back (1.16 fog stayed configured while switched off). */
    public static void enableFog() {
        if (Float.isNaN(fogStartBeforeOff)) return;
        // vanilla's fog setup may have run since: only an untouched "no fog" start is put back
        if (RenderSystem.getShaderFogStart() == Float.MAX_VALUE) RenderSystem.setShaderFogStart(fogStartBeforeOff);
        fogStartBeforeOff = Float.NaN;
    }

    /** A fixed-function switch 1.17 removed: nothing to do. */
    public static void none() {}

    public static void none(int a) {}

    public static void none(int a, int b) {}

    public static void none(int a, int b, int c) {}

    public static void none(int a, float b) {}

    public static void none(float a, float b, float c) {}

    public static void none(int a, float b, float c) {}

    // ------------------------------------------------------------------ immediate drawing

    /** {@code BufferBuilder.begin(int glMode, VertexFormat)}: the mode as 1.17's enum, and the shader of the format (fixed function needed none). */
    public static void begin(CompatBufferBuilder builder, int glMode, VertexFormat format) {
        useShader(format);
        builder.begin(mode(glMode, format), format);
    }

    /** The core shader that draws vertices of {@code format}, as fixed-function GL drew whatever it was handed. */
    public static void useShader(VertexFormat format) {
        // the 1.16 alpha test where it differs from what the format's core shader discards (AlphaTest1165)
        ShaderInstance tested = org.kylebeep.legacyconnector.v1_16_5.client.AlphaTest1165.program(format);
        Supplier<ShaderInstance> shader = tested != null ? () -> tested : shaderFor(format);
        if (shader != null) RenderSystem.setShader(shader);
    }

    static VertexFormat.Mode mode(int glMode, VertexFormat format) {
        boolean normal = format.contains(VertexFormatElement.NORMAL);
        return switch (glMode) {
            case GL_QUADS -> VertexFormat.Mode.QUADS;
            case GL_TRIANGLES -> VertexFormat.Mode.TRIANGLES;
            case GL_TRIANGLE_STRIP -> VertexFormat.Mode.TRIANGLE_STRIP;
            case GL_TRIANGLE_FAN -> VertexFormat.Mode.TRIANGLE_FAN;
            // 1.17 dropped these two. The same vertices in the same order cover the same area, facing the same way
            case GL_QUAD_STRIP -> VertexFormat.Mode.TRIANGLE_STRIP;
            case GL_POLYGON -> VertexFormat.Mode.TRIANGLE_FAN;
            case GL_LINES -> normal ? VertexFormat.Mode.LINES : VertexFormat.Mode.DEBUG_LINES;
            case GL_LINE_STRIP, GL_LINE_LOOP -> normal ? VertexFormat.Mode.LINE_STRIP : VertexFormat.Mode.DEBUG_LINE_STRIP;
            // points have no 1.17 mode: drawn as line pieces rather than failing the frame
            case GL_POINTS -> VertexFormat.Mode.DEBUG_LINES;
            default -> throw new IllegalArgumentException("Unknown OpenGL primitive mode " + glMode);
        };
    }

    /** The core shader 1.17's own code uses with a format, or null (the mod's or the caller's current shader stays). */
    public static Supplier<ShaderInstance> shaderFor(VertexFormat format) {
        if (format == DefaultVertexFormat.POSITION) return GameRenderer::getPositionShader;
        if (format == DefaultVertexFormat.POSITION_COLOR) return GameRenderer::getPositionColorShader;
        if (format == DefaultVertexFormat.POSITION_TEX) return GameRenderer::getPositionTexShader;
        if (format == DefaultVertexFormat.POSITION_TEX_COLOR) return GameRenderer::getPositionTexColorShader;
        if (format == DefaultVertexFormat.POSITION_COLOR_LIGHTMAP) return GameRenderer::getPositionColorLightmapShader;
        if (format == DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP) return GameRenderer::getPositionColorTexLightmapShader;
        if (format == DefaultVertexFormat.POSITION_COLOR_NORMAL) return GameRenderer::getRendertypeLinesShader;
        // formats whose own program 1.20.5 removed: vanilla's clouds program has position_tex_color_normal's code and attributes;
        // position_tex_lightmap_color is the layer's (CoreShaders1165). Without them the previous shader drew with mismatched attributes.
        if (format == DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL) return GameRenderer::getRendertypeCloudsShader;
        // 1.16-1.20.1's POSITION_COLOR_TEX is the layer's format in its own element order, drawn by the layer's position_color_tex program
        if (format == org.kylebeep.legacyconnector.v1_20_1.migrate.PositionColorTexClient1201.FORMAT)
            return org.kylebeep.legacyconnector.v1_20_1.migrate.PositionColorTexClient1201::get;
        if (format == DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR && org.kylebeep.legacyconnector.v1_16_5.client.CoreShaders1165.positionTexLightmapColor() != null)
            return org.kylebeep.legacyconnector.v1_16_5.client.CoreShaders1165::positionTexLightmapColor;
        return null;
    }

    // ------------------------------------------------------------------ item rendering (1.17 added a random seed, 1.19.4 the level)

    public static void renderStatic(ItemRenderer renderer, ItemStack stack, ItemDisplayContext context, int light, int overlay, PoseStack pose,
            MultiBufferSource buffers) {
        renderer.renderStatic(stack, context, light, overlay, pose, buffers, Minecraft.getInstance().level, 0);
    }

    public static void renderStatic(ItemRenderer renderer, LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
            MultiBufferSource buffers, Level level, int light, int overlay) {
        renderer.renderStatic(entity, stack, context, leftHand, pose, buffers, level, light, overlay, entity == null ? 0 : entity.getId());
    }

    public static BakedModel getModel(ItemRenderer renderer, ItemStack stack, Level level, LivingEntity entity) {
        return renderer.getModel(stack, level, entity, 0);
    }

    // ------------------------------------------------------------------ renderer constructors (1.17: a provider context instead of the dispatcher)

    /** The context a 1.17+ block entity renderer is built with, for a legacy renderer built with the dispatcher. */
    public static BlockEntityRendererProvider.Context blockEntityContext(BlockEntityRenderDispatcher dispatcher) {
        Minecraft mc = Minecraft.getInstance();
        return new BlockEntityRendererProvider.Context(dispatcher != null ? dispatcher : mc.getBlockEntityRenderDispatcher(), mc.getBlockRenderer(),
                mc.getItemRenderer(), mc.getEntityRenderDispatcher(), entityModels(), mc.font);
    }

    /**
     * The context a 1.17+ entity renderer is built with, for a legacy renderer built with the dispatcher. 1.16 mods built renderers during client
     * setup, before the game's model set has its layers; the context's models are {@link #entityModels()} (the early set until then), so a 1.17
     * super constructor that bakes layers (a humanoid renderer's head layer bakes the skull models) builds instead of failing on an empty set.
     * A renderer built in a client entrypoint comes before the game has its dispatcher: the mod got none then either, and none is handed on.
     */
    public static EntityRendererProvider.Context entityContext(EntityRenderDispatcher dispatcher) {
        Minecraft mc = Minecraft.getInstance();
        EntityRenderDispatcher d = dispatcher != null ? dispatcher : mc.getEntityRenderDispatcher();
        return new EntityRendererProvider.Context(d, mc.getItemRenderer(), mc.getBlockRenderer(), d == null ? null : d.getItemInHandRenderer(), mc.getResourceManager(),
                entityModels(), mc.font);
    }

    /** {@code new ItemStackTileEntityRenderer()}: 1.17's item renderer is built with the block entity dispatcher and the entity models. */
    public static BlockEntityRenderDispatcher itemRendererDispatcher() {
        return Minecraft.getInstance().getBlockEntityRenderDispatcher();
    }

    public static net.minecraft.client.model.geom.EntityModelSet itemRendererModels() {
        return Minecraft.getInstance().getEntityModels();
    }

    // ---- batch 4 (2026-12-14)

    /** {@code BlockEntityRenderDispatcher.instance} (static until 1.17): the game's dispatcher. */
    public static BlockEntityRenderDispatcher blockEntityDispatcher() {
        return Minecraft.getInstance().getBlockEntityRenderDispatcher();
    }

    /** {@code Minecraft.getItemInHandRenderer()} (1.16): the entity render dispatcher's since 1.17. */
    public static ItemInHandRenderer itemInHandRenderer(Minecraft mc) {
        return mc.getEntityRenderDispatcher().getItemInHandRenderer();
    }

    /**
     * Forge 36's {@code GuiUtils.drawHoveringText(poseStack, lines, mouseX, mouseY, screenWidth, screenHeight, maxTextWidth, font)}: the vanilla tooltip
     * (which wraps and keeps itself on screen) at the pose the caller drew with, wrapped to the call's maximum width
     * ({@link org.kylebeep.legacyconnector.v1_16_5.client.gui.Gui1165#drawHoveringText}).
     */
    @SuppressWarnings("rawtypes")
    public static void drawHoveringText(PoseStack poseStack, List lines, int mouseX, int mouseY, int screenWidth, int screenHeight, int maxTextWidth, Font font) {
        org.kylebeep.legacyconnector.v1_16_5.client.gui.Gui1165.drawHoveringText(ItemStack.EMPTY, poseStack, lines, mouseX, mouseY, screenWidth,
                screenHeight, maxTextWidth, font);
    }

    /**
     * Forge 36's current render layer ({@code ForgeHooksClient.renderLayer}, a thread-local): set while a block or fluid is drawn into one chunk
     * layer (section compile), while a falling or piston-moved block is drawn per layer, and while a layered item model draws each of its layers;
     * null elsewhere. The 1.21.1 places are wrapped by the {@code RenderLayer1165*Mixin} classes; models and blocks ask it from their draw code.
     */
    private static final ThreadLocal<RenderType> RENDER_LAYER = new ThreadLocal<>();

    /**
     * {@code MinecraftForgeClient.getRenderLayer()}: the layer this thread draws now (a mod's own 1.16 dispatcher override is called inside the
     * section's per-layer draw, so it sees that layer); null outside a per-layer draw, as in Forge 36.
     */
    public static RenderType getRenderLayer() {
        RenderType layer = RENDER_LAYER.get();
        // inside a hosted model's bridged getQuads: the render type the game or Sodium meshes now (Render1182.getQuads sets it for that call only)
        return layer != null ? layer : org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182.currentLayer();
    }

    /** {@code ForgeHooksClient.setRenderLayer(layer)}: sets this thread's current layer (null clears it), as Forge 36 did. */
    public static void setRenderLayer(RenderType layer) {
        if (layer == null) RENDER_LAYER.remove();
        else RENDER_LAYER.set(layer);
    }

    /** The per-layer draw places: sets the layer and answers the one it replaces, which {@link #setRenderLayer} puts back after the draw. */
    public static RenderType enterRenderLayer(RenderType layer) {
        RenderType before = RENDER_LAYER.get();
        setRenderLayer(layer);
        return before;
    }

    /** {@code BlockRenderDispatcher.renderBlock(state, pose, buffers, light, overlay, modelData)} (Forge 36): the single-block render with every render type. */
    public static void renderBlock(net.minecraft.client.renderer.block.BlockRenderDispatcher dispatcher, net.minecraft.world.level.block.state.BlockState state,
            PoseStack pose, MultiBufferSource buffers, int light, int overlay, net.neoforged.neoforge.client.model.data.ModelData data) {
        dispatcher.renderSingleBlock(state, pose, buffers, light, overlay, data, null);
    }

    /** The seed 1.17 added to {@code renderAndDecorateItem(entity, stack, x, y)}: 0, as the game's own overload without a seed passed. */
    public static int noSeed() {
        return 0;
    }

    /** {@code renderAndDecorateItem(entity, stack, x, y)}: 1.17 added a seed (0, as the overload without one passed); drawn as the 1.19.2 layer draws it. */
    public static void renderAndDecorateItem(Object renderer, LivingEntity entity, ItemStack stack, int x, int y) {
        org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.renderAndDecorateItem(renderer, entity, stack, x, y, 0);
    }

    /** {@code ScreenEvent.Init.Post.addListener(widget)} (Forge 36 took a widget, NeoForge any listener). */
    public static void addListener(net.neoforged.neoforge.client.event.ScreenEvent.Init event, net.minecraft.client.gui.components.AbstractWidget widget) {
        org.kylebeep.legacyconnector.client.InPlaceOptionRows.addUpTo1192(event, widget);
    }

    /**
     * Forge 36-40 {@code ForgeHooksClient.handlePerspective(model, transform, pose)}: applies the model's own {@code ItemTransforms} entry for the
     * context to the stack (right hand, as Forge 36-40 had no hand) and returns the model. It never asked the model again: a model's own
     * {@code handlePerspective} calls it with {@code this} (Silent Gear's tools), and going through {@code handleCameraTransforms} came back into that
     * override forever (a StackOverflowError on the first tool drawn).
     */
    public static net.minecraft.client.resources.model.BakedModel handlePerspective(net.minecraft.client.resources.model.BakedModel model,
            ItemDisplayContext context, PoseStack pose) {
        model.getTransforms().getTransform(context).apply(false, pose);
        return model;
    }

    /** {@code BlockEntityRenderDispatcher.getFont()}: the game's font. */
    public static Font dispatcherFont(BlockEntityRenderDispatcher dispatcher) {
        return Minecraft.getInstance().font;
    }

    /** {@code LocalPlayer.chat(message)}: a command when it starts with '/', else a chat message. */
    public static void chat(net.minecraft.client.player.LocalPlayer player, String message) {
        if (message.startsWith("/")) player.connection.sendCommand(org.kylebeep.legacyconnector.v1_20_1.migrate.GiveLines1201.now(message.substring(1)));
        else player.connection.sendChat(message);
    }

    /** Forge 36 {@code FMLClientSetupEvent.getMinecraftSupplier()}. */
    public static Supplier<Minecraft> minecraftSupplier(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        return Minecraft::getInstance;
    }

    /** {@code EntityRenderDispatcher.getFont()}: the game's font. */
    public static Font entityDispatcherFont(EntityRenderDispatcher dispatcher) {
        return Minecraft.getInstance().font;
    }

    // ---- batch 8 ------------------------------------------------------------------------------------------------------------------------------

    /** The root 1.16's {@code new HumanoidModel(scale)} built in code: the humanoid mesh inflated by {@code scale}, 64x32. */
    public static net.minecraft.client.model.geom.ModelPart humanoidRoot(float scale) {
        return humanoidRoot(scale, 0.0F, 64, 32);
    }

    /** {@code new HumanoidModel(scale, yOffset, texWidth, texHeight)}. */
    public static net.minecraft.client.model.geom.ModelPart humanoidRoot(float scale, float yOffset, int texWidth, int texHeight) {
        return Parts1165.bake(net.minecraft.client.model.geom.builders.LayerDefinition.create(net.minecraft.client.model.HumanoidModel.createMesh(
                new net.minecraft.client.model.geom.builders.CubeDeformation(scale), yOffset), texWidth, texHeight));
    }

    /** {@code new PlayerModel(scale, slim)}: the player mesh, 64x64. */
    public static net.minecraft.client.model.geom.ModelPart playerRoot(float scale, boolean slim) {
        return Parts1165.bake(net.minecraft.client.model.geom.builders.LayerDefinition.create(net.minecraft.client.model.PlayerModel.createMesh(
                new net.minecraft.client.model.geom.builders.CubeDeformation(scale), slim), 64, 64));
    }

    /** {@code new BookModel()}: the enchanting table's book. */
    public static net.minecraft.client.model.geom.ModelPart bookRoot() {
        return Parts1165.bake(net.minecraft.client.model.BookModel.createBodyLayer());
    }

    /**
     * The baked entity model layers, for layers 1.17 gave them ({@code new ElytraLayer(parent)}). 1.16 mods build their layers and renderers during
     * client setup, before the game's first resource reload has filled its set; until then they get a set loaded on the spot from the same layer
     * definitions (vanilla's and the ones mods registered), so a layer built that early bakes the parts the game's own would.
     */
    public static net.minecraft.client.model.geom.EntityModelSet entityModels() {
        net.minecraft.client.model.geom.EntityModelSet game = Minecraft.getInstance().getEntityModels();
        if (game == null) {
            // A client entrypoint, before the game has made its set: a set of its own, not kept, since mods still register layers.
            net.minecraft.client.model.geom.EntityModelSet now = new net.minecraft.client.model.geom.EntityModelSet();
            now.onResourceManagerReload(Minecraft.getInstance().getResourceManager());
            return now;
        }
        if (loaded(game)) return game;
        net.minecraft.client.model.geom.EntityModelSet early = earlyModels;
        if (early == null) {
            early = new net.minecraft.client.model.geom.EntityModelSet();
            early.onResourceManagerReload(Minecraft.getInstance().getResourceManager());
            earlyModels = early;
        }
        return early;
    }

    private static volatile net.minecraft.client.model.geom.EntityModelSet earlyModels;

    /** Whether the game's set has its layers (the leash knot: one small cube). */
    private static boolean loaded(net.minecraft.client.model.geom.EntityModelSet set) {
        try {
            set.bakeLayer(net.minecraft.client.model.geom.ModelLayers.LEASH_KNOT);
            return true;
        } catch (IllegalArgumentException notYet) {
            return false;
        }
    }

    /** The held-item renderer, for {@code new ItemInHandLayer(parent)}. */
    public static net.minecraft.client.renderer.ItemInHandRenderer itemInHandRenderer() {
        return Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer();
    }

    private static final ClassValue<java.lang.invoke.MethodHandle> TOOLTIPS = new ClassValue<>() {
        @Override
        protected java.lang.invoke.MethodHandle computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != net.minecraft.client.gui.components.AbstractWidget.class; c = c.getSuperclass()) {
                try {
                    java.lang.reflect.Method m = c.getDeclaredMethod("renderToolTip", com.mojang.blaze3d.vertex.PoseStack.class, int.class, int.class);
                    m.setAccessible(true);
                    return java.lang.invoke.MethodHandles.lookup().unreflect(m);
                } catch (NoSuchMethodException ignored) {
                    // not this class: its super
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return null;
                }
            }
            return null;
        }
    };

    /**
     * {@code widget.renderToolTip(pose, mouseX, mouseY)}: 1.16's tooltip hook, which mods override and screens call for the hovered widget. The
     * widget's own override runs; the vanilla widgets draw their tooltips themselves since 1.19.3, so for them it does nothing.
     */
    public static void renderToolTip(net.minecraft.client.gui.components.AbstractWidget widget, com.mojang.blaze3d.vertex.PoseStack pose, int mouseX, int mouseY) {
        java.lang.invoke.MethodHandle h = TOOLTIPS.get(widget.getClass());
        if (h == null) return;
        try {
            h.invoke(widget, pose, mouseX, mouseY);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    // ---- batch 9 ------------------------------------------------------------------------------------------------------------------------------

    /** The random a sound takes since 1.19 ({@code new SimpleSoundInstance(...)} built one itself). */
    public static net.minecraft.util.RandomSource soundRandom() {
        return net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom();
    }

    /** Forge 36's private {@code GuiUtils.cachedTooltipStack}; null until the first tooltip, so that loading this class loads no item class. */
    private static net.minecraft.world.item.ItemStack cachedTooltipStack;

    /** Forge 36 {@code GuiUtils.preItemToolTip(stack)}: remembered the stack for the tooltip events, which carry it themselves now; mods read it back. */
    public static void preItemToolTip(net.minecraft.world.item.ItemStack stack) {
        cachedTooltipStack = stack;
    }

    /** A read of {@code GuiUtils.cachedTooltipStack}: the stack whose tooltip is being drawn, by a mod's own screen or by the game's. */
    public static net.minecraft.world.item.ItemStack cachedTooltipStack() {
        return cachedTooltipStack != null && !cachedTooltipStack.isEmpty() ? cachedTooltipStack
                : org.kylebeep.legacyconnector.v1_19_2.migrate.GuiGaps1192.tooltipStack(null);
    }

    /** Forge 36 {@code GuiUtils.postItemToolTip()}. */
    public static void postItemToolTip() {
        cachedTooltipStack = net.minecraft.world.item.ItemStack.EMPTY;
    }

    /** 1.16 {@code particle.init(pos)}: the tint of the block there, which 1.21's particle takes from its own position. */
    public static net.minecraft.client.particle.TerrainParticle particleAt(net.minecraft.client.particle.TerrainParticle particle, net.minecraft.core.BlockPos pos) {
        return particle;
    }

    /** 1.16 {@code new VertexBuffer(VertexFormat)}: 1.17+ takes {@code VertexBuffer.Usage} instead of the format. */
    public static com.mojang.blaze3d.vertex.VertexBuffer newVertexBuffer(com.mojang.blaze3d.vertex.VertexFormat format) {
        return new com.mojang.blaze3d.vertex.VertexBuffer(com.mojang.blaze3d.vertex.VertexBuffer.Usage.STATIC);
    }

    /** 1.16 {@code new Framebuffer(w, h, useDepth, clearError)}: 1.17+ made {@code RenderTarget} abstract and moved the concrete constructor to {@code TextureTarget}. */
    public static com.mojang.blaze3d.pipeline.RenderTarget newRenderTarget(int width, int height, boolean useDepth, boolean clearError) {
        return new com.mojang.blaze3d.pipeline.TextureTarget(width, height, useDepth, clearError);
    }

    /** 1.16 {@code ActiveRenderInfo.getFluidInCamera()}: returned {@code FluidState} (1.17+ returns {@code FogType}). */
    public static net.minecraft.world.level.material.FluidState getFluidInCamera(net.minecraft.client.Camera camera) {
        if (camera != null && camera.getEntity() != null && camera.getEntity().level() != null) {
            return camera.getEntity().level().getFluidState(camera.getBlockPosition());
        }
        return net.minecraft.world.level.material.Fluids.EMPTY.defaultFluidState();
    }
}
