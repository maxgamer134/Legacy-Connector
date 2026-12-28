package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/**
 * 1.12.2 {@code Minecraft.entityRenderer}: the world renderer's public helpers mapped onto the modern game renderer (post-processing
 * shaders, the totem animation, the lightmap switches of the emulated GL state) and the name plate drawing legacy renderers use.
 * The world itself is drawn by the modern game; {@link #updateCameraAndRender} and {@link #renderWorld} do nothing.
 */
public class EntityRenderer implements legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManagerReloadListener {
    // 1.12's fog and boss-sky state (mods read and set them by reflection; the modern renderer keeps its own)
    /** The third-person camera distance of the last frame: 4 blocks, which 1.12.2 never changed (the modern camera uses 4 too). */
    private float thirdPersonDistancePrev = 4.0F;
    private float bossColorModifier;
    private float bossColorModifierPrev;
    private boolean cloudFog;
    private float fogColor1;
    private float fogColor2;
    private static EntityRenderer instance;
    public static boolean anaglyphEnable;
    public static int anaglyphField;
    public final ItemRenderer itemRenderer;
    public boolean drawBlockOutline = true;
    public boolean renderHand = true;
    private final Minecraft mc;

    /** Phantom: the active post shader (redirected to {@link #mcc$get$shaderGroup}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.shader.ShaderGroup shaderGroup;
    /** Phantom: the render distance in blocks (redirected to {@link #mcc$get$farPlaneDistance}). */
    @Deprecated
    public float farPlaneDistance;
    /** Phantom: the magnification of the view (redirected to {@link #mcc$get$cameraZoom}). */
    @Deprecated
    public double cameraZoom;
    /** The two values of a renderer a mod made itself; the game's own renderer answers with the modern game's. */
    private float mcc$farPlaneDistance;
    private double mcc$cameraZoom = 1.0D;

    /** The field itself, without what a mod's mixin answers in {@link #getShaderGroup}. */
    public static legacyconnector.v1_12_2.net.minecraft.client.shader.ShaderGroup mcc$get$shaderGroup(EntityRenderer r) {
        return legacyconnector.v1_12_2.net.minecraft.client.shader.ShaderGroup.mcc$of(net.minecraft.client.Minecraft.getInstance().gameRenderer.currentEffect());
    }

    /** Taking the shader away works; a chain of a mod's own is not put into the game's renderer, which would close it as one of its own. */
    public static void mcc$set$shaderGroup(EntityRenderer r, legacyconnector.v1_12_2.net.minecraft.client.shader.ShaderGroup value) {
        if (value == null) net.minecraft.client.Minecraft.getInstance().gameRenderer.shutdownEffect();
    }

    /** 1.12.2 set it from the render distance at the start of every world pass, so on the game's renderer it is always that. */
    public static float mcc$get$farPlaneDistance(EntityRenderer r) {
        return r == instance ? net.minecraft.client.Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 : r.mcc$farPlaneDistance;
    }

    /** Without effect on the game's own renderer. */
    public static void mcc$set$farPlaneDistance(EntityRenderer r, float value) {
        r.mcc$farPlaneDistance = value;
    }

    /** The modern renderer has the same factor. */
    public static double mcc$get$cameraZoom(EntityRenderer r) {
        return r != instance ? r.mcc$cameraZoom : ((Number) org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.get(
                net.minecraft.client.renderer.GameRenderer.class, net.minecraft.client.Minecraft.getInstance().gameRenderer, "zoom")).doubleValue();
    }

    public static void mcc$set$cameraZoom(EntityRenderer r, double value) {
        r.mcc$cameraZoom = value;
        if (r == instance) org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(net.minecraft.client.renderer.GameRenderer.class,
                net.minecraft.client.Minecraft.getInstance().gameRenderer, "zoom", (float) value);
    }

    /** Phantom: redirected to {@link #mcc$get$lightmapColors}: the lightmap's pixels (the modern game keeps its own lightmap; this is a copy to read). */
    @Deprecated
    public int[] lightmapColors;
    /** Phantom: redirected to {@link #mcc$get$lightmapTexture}. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture lightmapTexture;
    private int[] mcc$lightmapColors;
    private legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture mcc$lightmapTexture;

    public static int[] mcc$get$lightmapColors(EntityRenderer r) {
        if (r.mcc$lightmapColors == null) {
            r.mcc$lightmapColors = new int[256];
            java.util.Arrays.fill(r.mcc$lightmapColors, 0xFFFFFFFF);
        }
        return r.mcc$lightmapColors;
    }

    public static void mcc$set$lightmapColors(EntityRenderer r, int[] v) {
        r.mcc$lightmapColors = v;
    }

    public static legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture mcc$get$lightmapTexture(EntityRenderer r) {
        if (r.mcc$lightmapTexture == null) r.mcc$lightmapTexture = new legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture(16, 16);
        return r.mcc$lightmapTexture;
    }

    public static void mcc$set$lightmapTexture(EntityRenderer r, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture v) {
        r.mcc$lightmapTexture = v;
    }

    /** Phantom: whether the lightmap is worked out anew before the next frame ({@link #mcc$get$lightmapUpdateNeeded}, the modern lightmap's flag). */
    @Deprecated
    public boolean lightmapUpdateNeeded;

    public static boolean mcc$get$lightmapUpdateNeeded(EntityRenderer r) {
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getBoolean(legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture.class,
                net.minecraft.client.Minecraft.getInstance().gameRenderer.lightTexture(), "updateLightTexture");
    }

    public static void mcc$set$lightmapUpdateNeeded(EntityRenderer r, boolean value) {
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture.class,
                net.minecraft.client.Minecraft.getInstance().gameRenderer.lightTexture(), "updateLightTexture", value);
    }

    public EntityRenderer(Minecraft mc, IResourceManager resourceManager) {
        this.mc = mc;
        this.itemRenderer = ItemRenderer.mcc$instance();
    }

    /** The game's ({@code Minecraft.entityRenderer}). */
    public static synchronized EntityRenderer mcc$instance() {
        if (instance == null) instance = new EntityRenderer(Minecraft.getMinecraft(), Minecraft.getMinecraft().getResourceManager());
        return instance;
    }

    @Override
    public void onResourceManagerReload(IResourceManager resourceManager) {
    }

    /** The renderer's tick count (the game renderer's own, set before the world pass hooks run: they time view wobbles with it). */
    public int rendererUpdateCount;

    /**
     * 1.12.2's view bobbing of a walking player, as GL calls on the current matrix (world pass hooks call it again with a stronger bob; the game's own bob is
     * 1.21's). The camera pitch bob of 1.12.2 is gone in 1.21 and left out.
     */
    public void applyBobbing(float partialTicks) {
        if (mc == null || !(mc.getRenderViewEntity() instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return;
        float walked = legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$distanceWalkedModified(player);
        float step = walked - legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$prevDistanceWalkedModified(player);
        float f1 = -(walked + step * partialTicks);
        float prevYaw = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$prevCameraYaw(player);
        float f2 = prevYaw + (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$cameraYaw(player) - prevYaw) * partialTicks;
        float angle = f1 * (float) Math.PI;
        GlStateManager.translate(legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(angle) * f2 * 0.5F,
                -Math.abs(legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(angle) * f2), 0.0F);
        GlStateManager.rotate(legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(angle) * f2 * 3.0F, 0.0F, 0.0F, 1.0F);
        GlStateManager.rotate(Math.abs(legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(angle - 0.2F) * f2) * 5.0F, 1.0F, 0.0F, 0.0F);
    }

    private legacyconnector.v1_12_2.net.minecraft.client.gui.MapItemRenderer mcc$mapItemRenderer;

    /** The map renderer (maps in item frames, held maps and map tooltips), drawing through the modern one. */
    /** 1.12's (private) field of view in degrees, which mods call by reflection: the one the modern renderer projects the world with. */
    public float getFOVModifier(float partialTicks, boolean useFOVSetting) {
        return org.kylebeep.legacyconnector.client.LegacyFov.degrees(partialTicks, useFOVSetting);
    }

    public legacyconnector.v1_12_2.net.minecraft.client.gui.MapItemRenderer getMapItemRenderer() {
        if (mcc$mapItemRenderer == null) {
            var made = new legacyconnector.v1_12_2.net.minecraft.client.gui.MapItemRenderer(mc == null ? null : mc.getTextureManager());
            mcc$mapItemRenderer = made;
            // 1.12's resetData: another world's maps have the same names
            org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(made::clearLoadedMaps);
        }
        return mcc$mapItemRenderer;
    }

    public boolean isShaderActive() {
        return net.minecraft.client.Minecraft.getInstance().gameRenderer.currentEffect() != null;
    }

    /** The number of post shaders the game had, which as an index means none (vanilla's own way through them, F4, was gone before 1.8). */
    public static final int SHADER_COUNT = 24;
    private int shaderIndex = SHADER_COUNT;

    /** Phantom: whether the loaded post shader is drawn ({@link #mcc$get$useShader}; the modern renderer's {@code effectActive}). */
    @Deprecated
    public boolean useShader;

    public static boolean mcc$get$useShader(EntityRenderer r) {
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getBoolean(net.minecraft.client.renderer.GameRenderer.class,
                net.minecraft.client.Minecraft.getInstance().gameRenderer, "effectActive");
    }

    public static void mcc$set$useShader(EntityRenderer r, boolean value) {
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(net.minecraft.client.renderer.GameRenderer.class,
                net.minecraft.client.Minecraft.getInstance().gameRenderer, "effectActive", value);
    }

    /** The active post-processing chain (a view of the modern one), or null. */
    public legacyconnector.v1_12_2.net.minecraft.client.shader.ShaderGroup getShaderGroup() {
        return legacyconnector.v1_12_2.net.minecraft.client.shader.ShaderGroup.mcc$of(net.minecraft.client.Minecraft.getInstance().gameRenderer.currentEffect());
    }

    /** Fits the post shaders' targets to the window size. */
    public void updateShaderGroupSize(int width, int height) {
        var active = net.minecraft.client.Minecraft.getInstance().gameRenderer.currentEffect();
        if (active != null) active.resize(width, height);
        Minecraft.mcc$get$renderGlobal(mc).createBindEntityOutlineFbs(width, height);
    }

    /** Looks for the block or entity under the crosshair and puts it into {@code Minecraft.objectMouseOver} and {@code pointedEntity}. */
    public void getMouseOver(float partialTicks) {
        net.minecraft.client.Minecraft.getInstance().gameRenderer.pick(partialTicks);
    }

    public void stopUseShader() {
        net.minecraft.client.Minecraft.getInstance().gameRenderer.shutdownEffect();
    }

    /** A post-processing shader by its 1.12 location ({@code shaders/post/*.json}); vanilla's moved shaders load from the same path. */
    public void loadShader(ResourceLocation resourceLocationIn) {
        if (resourceLocationIn == null) return;
        if (!org.kylebeep.legacyconnector.v1_12_2.client.PostShaders1122.usable(resourceLocationIn.mcc$modern())) return;
        try {
            org.kylebeep.legacyconnector.v1_12_2.client.PostShaders1122.load(resourceLocationIn.mcc$modern());
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("loading the shader " + resourceLocationIn, e);
        }
    }

    /** Forge's registry of the post shaders spectating an entity class applies (vanilla's creeper, spider and enderman ones are the game's own). */
    private static final java.util.Map<Class<?>, ResourceLocation> ENTITY_SHADERS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The shader registered for exactly this class, or null. */
    public static ResourceLocation mcc$entityShader(Class<?> entityClass) {
        return entityClass == null ? null : ENTITY_SHADERS.get(entityClass);
    }

    public static void mcc$registerEntityShader(Class<?> entityClass, ResourceLocation shader) {
        if (entityClass != null && shader != null) ENTITY_SHADERS.put(entityClass, shader);
    }

    /** Applies the post shader of the entity being spectated (a registered one, else the game's own for creepers, spiders, endermen); none stops it. */
    public void loadEntityShader(legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn) {
        var game = net.minecraft.client.Minecraft.getInstance().gameRenderer;
        if (entityIn == null) {
            stopUseShader();
            return;
        }
        for (var e : ENTITY_SHADERS.entrySet()) {
            if (e.getKey().isInstance(entityIn)) {
                loadShader(e.getValue());
                return;
            }
        }
        if (entityIn.mcc$entity != null) game.checkEntityPostEffect(entityIn.mcc$entity);
    }

    public void switchUseShader() {
        if (isShaderActive()) stopUseShader();
    }

    /** The modern game ticks the renderer itself. */
    public void updateRenderer() {
    }

    public void updateCameraAndRender(float partialTicks, long nanoTime) {
    }

    /**
     * Draws the world from the render view entity into the bound framebuffer. The game draws its own view itself, so a mod calls this
     * for a second view (a camera monitor, a mirror): {@code SecondWorldView.renderWorld}, which leaves the main view as it was.
     */
    public void renderWorld(float partialTicks, long finishTimeNano) {
        org.kylebeep.legacyconnector.v1_12_2.client.SecondView1122.renderWorld(partialTicks);
    }

    /** The totem-of-undying style item pop-up. */
    public void displayItemActivation(ItemStack stack) {
        if (stack != null && !stack.isEmpty()) net.minecraft.client.Minecraft.getInstance().gameRenderer.displayItemActivation(Stacks1122.toModern(stack));
    }

    public void disableLightmap() {
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    public void enableLightmap() {
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.matrixMode(5888); // GL_MODELVIEW
        GlStateManager.bindTexture(0); // the game's lightmap again: a texture a mod left on the unit is dropped
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    /** The GUI's matrices again: HUD code calls it after drawing with a scale or a projection of its own (screens and overlays start with them). */
    public void setupOverlayRendering() {
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$setupOverlay();
    }

    /** The fog colour {@link #setupFogColor} turned black, put back by {@code setupFogColor(false)}. */
    private float[] mcc$fogBeforeBlack;

    /**
     * Fog colour for a mod's sky or overlay drawing: black (stars and far objects drawn without fog tint), or back to the level's fog colour
     * of this frame (1.12.2 kept it in fogColorRed/Green/Blue; here it is the colour the modern fog renderer set before it was made black).
     */
    public void setupFogColor(boolean black) {
        if (black) {
            float[] current = com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor();
            if (mcc$fogBeforeBlack == null && current != null && current.length >= 4) mcc$fogBeforeBlack = current.clone();
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogColor(0.0F, 0.0F, 0.0F, 1.0F);
        } else if (mcc$fogBeforeBlack != null) {
            float[] c = mcc$fogBeforeBlack;
            mcc$fogBeforeBlack = null;
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogColor(c[0], c[1], c[2], c[3]);
        }
    }

    /** A name plate facing the viewer: a dark background and the text, seen through blocks unless the entity sneaks. */
    public static void drawNameplate(FontRenderer fontRendererIn, String str, float x, float y, float z, int verticalShift, float viewerYaw, float viewerPitch,
            boolean isThirdPersonFrontal, boolean isSneaking) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.glNormal3f(0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(-viewerYaw, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate((float) (isThirdPersonFrontal ? -1 : 1) * viewerPitch, 1.0F, 0.0F, 0.0F);
        GlStateManager.scale(-0.025F, -0.025F, 0.025F);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        if (!isSneaking) GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        int half = fontRendererIn.getStringWidth(str) / 2;
        GlStateManager.disableTexture2D();
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(7, DefaultVertexFormats.POSITION_COLOR);
        buffer.pos((double) (-half - 1), (double) (-1 + verticalShift), 0.0D).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
        buffer.pos((double) (-half - 1), (double) (8 + verticalShift), 0.0D).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
        buffer.pos((double) (half + 1), (double) (8 + verticalShift), 0.0D).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
        buffer.pos((double) (half + 1), (double) (-1 + verticalShift), 0.0D).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
        tessellator.draw();
        GlStateManager.enableTexture2D();
        if (!isSneaking) {
            fontRendererIn.drawString(str, -fontRendererIn.getStringWidth(str) / 2, verticalShift, 553648127);
            GlStateManager.enableDepth();
        }
        GlStateManager.depthMask(true);
        fontRendererIn.drawString(str, -fontRendererIn.getStringWidth(str) / 2, verticalShift, isSneaking ? 553648127 : -1);
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    // ------------------------------------------------------------------ camera and hands (runtime list, client)

    /**
     * 1.12's cinematic camera state (smoothed mouse turn). The modern mouse handler smooths its own turn; these keep what mods write
     * so they read it back, as camera mods that drive the cinematic camera expect.
     */
    public float smoothCamYaw;
    public float smoothCamPitch;
    public float smoothCamFilterX;
    public float smoothCamFilterY;
    public float smoothCamPartialTicks;

    /**
     * 1.12 loaded the world projection and camera matrices here before drawing world overlays. The modern game renderer owns both and
     * has them set up while legacy world-render callbacks run, so only the camera facts legacy code reads afterwards are refreshed.
     */
    public void setupCameraTransform(float partialTicks, int pass) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player != null && mc.gameRenderer != null) ActiveRenderInfo.getCameraPosition();
    }

    /**
     * Turns the matrix by the camera, for code that set up a projection and an empty model-view of its own (a sky drawn with another far plane). The
     * turn is the modern camera's, with what mods' CameraSetup handlers and the view behind or before the player made of it. 1.12.2 also moved the
     * matrix from the eye to the feet of the viewer, where its world was drawn from; here legacy code draws from the camera, so it stays there.
     * Under the game's own projection the camera is in the game's model-view already, and nothing is done.
     */
    private void orientCamera(float partialTicks) {
        // the render context empties the game's model-view while a legacy projection is in force
        if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()
                || !com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix().equals(new org.joml.Matrix4f(), 1.0E-6F)) return;
        var camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
        GlStateManager.rotate(camera.getRoll(), 0.0F, 0.0F, 1.0F);
        GlStateManager.rotate(camera.xRot(), 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(camera.yRot() + 180.0F, 0.0F, 1.0F, 0.0F);
    }

    private static boolean mcc$inHand;

    /**
     * Draws the first-person hands and held items at the current matrix: mods that cancel {@code RenderHandEvent} to change how the
     * hands are drawn (another FOV, a shader) call it to draw them themselves. Only in first person with the HUD shown, as 1.12 did.
     */
    public void renderHand(float partialTicks, int pass) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mcc$inHand || mc.player == null || mc.gameRenderer == null || mc.options.hideGui || !mc.options.getCameraType().isFirstPerson()) return;
        var pose = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.pose();
        if (pose == null) pose = new com.mojang.blaze3d.vertex.PoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        mcc$inHand = true;
        try {
            mc.gameRenderer.itemInHandRenderer.renderHandsWithItems(partialTicks, pose, buffers, mc.player,
                    mc.getEntityRenderDispatcher().getPackedLightCoords(mc.player, partialTicks));
            buffers.endBatch();
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing the hands", e);
        } finally {
            mcc$inHand = false;
        }
    }

    // ---- gap batch (kept together at the end)

    /** Phantom: the entity under the crosshair (redirected to {@link #mcc$get$pointedEntity}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity pointedEntity;
    /** Phantom: the colour of the fog of the last frame (redirected to {@link #mcc$get$fogColorRed} and the two others). */
    @Deprecated
    public float fogColorRed;
    @Deprecated
    public float fogColorGreen;
    @Deprecated
    public float fogColorBlue;

    public static legacyconnector.v1_12_2.net.minecraft.entity.Entity mcc$get$pointedEntity(EntityRenderer r) {
        return Minecraft.mcc$get$pointedEntity(r.mc);
    }

    private static float fogChannel(int i) {
        float[] c = com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor();
        return c == null || c.length <= i ? 0.0F : c[i];
    }

    public static float mcc$get$fogColorRed(EntityRenderer r) {
        return fogChannel(0);
    }

    public static float mcc$get$fogColorGreen(EntityRenderer r) {
        return fogChannel(1);
    }

    public static float mcc$get$fogColorBlue(EntityRenderer r) {
        return fogChannel(2);
    }
}
