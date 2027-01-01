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
 * The world itself is drawn by the modern game; a mod's subclass has {@link #updateCameraAndRender}, {@link #renderWorld} and {@link #getMouseOver} called around it.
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
        return r == instance ? net.minecraft.client.Minecraft.getInstance().options.renderDistance().get() * 16 : r.mcc$farPlaneDistance;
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

    /** Phantom: redirected to {@link #mcc$get$lightmapColors}: the 256 light colours of now: the data of {@link #lightmapTexture}, always the same array. */
    @Deprecated
    public int[] lightmapColors;
    /** Phantom: redirected to {@link #mcc$get$lightmapTexture}. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture lightmapTexture;
    private int[] mcc$lightmapColors;
    private legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture mcc$lightmapTexture;

    public static int[] mcc$get$lightmapColors(EntityRenderer r) {
        if (r.mcc$lightmapColors == null) r.mcc$lightmapColors = org.kylebeep.legacyconnector.core.client.LightmapColours.keep(mcc$get$lightmapTexture(r).getTextureData());
        return r.mcc$lightmapColors;
    }

    public static void mcc$set$lightmapColors(EntityRenderer r, int[] v) {
        if (r.mcc$lightmapColors != null) org.kylebeep.legacyconnector.core.client.LightmapColours.drop(r.mcc$lightmapColors);
        r.mcc$lightmapColors = v == null ? null : org.kylebeep.legacyconnector.core.client.LightmapColours.keep(v);
    }

    public static legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture mcc$get$lightmapTexture(EntityRenderer r) {
        if (r.mcc$lightmapTexture == null) {
            r.mcc$lightmapTexture = new legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture(16, 16);
            org.kylebeep.legacyconnector.core.client.LightmapColours.keep(r.mcc$lightmapTexture.getTextureData());
        }
        return r.mcc$lightmapTexture;
    }

    public static void mcc$set$lightmapTexture(EntityRenderer r, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture v) {
        r.mcc$lightmapTexture = v;
    }

    /** Phantom: whether the lightmap is worked out anew before the next frame ({@link #mcc$get$lightmapUpdateNeeded}, the modern lightmap's flag). */
    @Deprecated
    public boolean lightmapUpdateNeeded;

    public static boolean mcc$get$lightmapUpdateNeeded(EntityRenderer r) {
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getBoolean(net.minecraft.client.renderer.LightTexture.class,
                net.minecraft.client.Minecraft.getInstance().gameRenderer.lightTexture(), "updateLightTexture");
    }

    public static void mcc$set$lightmapUpdateNeeded(EntityRenderer r, boolean value) {
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(net.minecraft.client.renderer.LightTexture.class,
                net.minecraft.client.Minecraft.getInstance().gameRenderer.lightTexture(), "updateLightTexture", value);
    }

    public EntityRenderer(Minecraft mc, IResourceManager resourceManager) {
        this.mc = mc;
        this.itemRenderer = ItemRenderer.mcc$instance();
        for (int z = 0; z < 32; z++) {
            for (int x = 0; x < 32; x++) {
                float dx = x - 16;
                float dz = z - 16;
                float distance = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sqrt(dx * dx + dz * dz);
                rainXCoords[z << 5 | x] = -dz / distance;
                rainYCoords[z << 5 | x] = dx / distance;
            }
        }
    }

    /** Which way the sheet of rain lies in each column around the viewer, as the constructor filled them: mods' own weather renderers draw with them. */
    private final float[] rainXCoords = new float[1024];
    private final float[] rainYCoords = new float[1024];
    /** The game's weather seed, set anew for each tick and column. */
    private final java.util.Random random = new java.util.Random();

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
        if (org.kylebeep.legacyconnector.v1_12_2.client.RendererOverrides1122.superPick()) return;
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

    /**
     * What {@code updateRenderer} kept for mods that work out the fog themselves, each tick: how bright it is at the viewer's eyes, eased, the more alike
     * everywhere the farther the view, and how dark a boss makes the sky. The second and the tick count are the game renderer's.
     */
    public void mcc$tick(float lightAtTheEyes, int renderDistanceChunks, net.minecraft.client.renderer.GameRenderer game) {
        fogColor2 = fogColor1;
        float far = renderDistanceChunks / 32.0F;
        fogColor1 += (lightAtTheEyes * (1.0F - far) + far - fogColor1) * 0.1F;
        var renderer = net.minecraft.client.renderer.GameRenderer.class;
        rendererUpdateCount = org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getInt(renderer, game, "confusionAnimationTick");
        if (org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.get(renderer, game, "darkenWorldAmount") instanceof Float now) bossColorModifier = now;
        if (org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.get(renderer, game, "darkenWorldAmountO") instanceof Float before) bossColorModifierPrev = before;
    }

    private final legacyconnector.v1_12_2.net.minecraft.util.MouseFilter mouseFilterXAxis = new legacyconnector.v1_12_2.net.minecraft.util.MouseFilter();
    private final legacyconnector.v1_12_2.net.minecraft.util.MouseFilter mouseFilterYAxis = new legacyconnector.v1_12_2.net.minecraft.util.MouseFilter();

    /** The cinematic camera's part of {@code updateRenderer}: what mods added to {@code smoothCamYaw} and {@code smoothCamPitch}, eased into the filtered turn they read. */
    public void mcc$smooth(boolean smoothCamera, float sensitivity) {
        if (!smoothCamera) {
            smoothCamFilterX = 0.0F;
            smoothCamFilterY = 0.0F;
            mouseFilterXAxis.reset();
            mouseFilterYAxis.reset();
            return;
        }
        float f = sensitivity * 0.6F + 0.2F, factor = 0.05F * (f * f * f * 8.0F);
        smoothCamFilterX = mouseFilterXAxis.smooth(smoothCamYaw, factor);
        smoothCamFilterY = mouseFilterYAxis.smooth(smoothCamPitch, factor);
        smoothCamPartialTicks = 0.0F;
        smoothCamYaw = 0.0F;
        smoothCamPitch = 0.0F;
    }

    /** Called for every frame when a mod put its subclass into {@code Minecraft.entityRenderer}; this, its {@code super} call, is the modern frame. */
    public void updateCameraAndRender(float partialTicks, long nanoTime) {
        org.kylebeep.legacyconnector.v1_12_2.client.RendererOverrides1122.superFrame();
    }

    /**
     * Draws the world from the render view entity into the bound framebuffer. The game draws its own view itself, so a mod calls this
     * for a second view (a camera monitor, a mirror): {@code SecondWorldView.renderWorld}, which leaves the main view as it was.
     * As the {@code super} call of a mod's subclass in {@code Minecraft.entityRenderer} it is the game's own view.
     */
    public void renderWorld(float partialTicks, long finishTimeNano) {
        if (org.kylebeep.legacyconnector.v1_12_2.client.RendererOverrides1122.superWorld()) return;
        renderWorldPass(2, partialTicks, finishTimeNano); // 2: the one pass of a game without anaglyph
    }

    /**
     * The world of a second view, with the steps mods' mixins name: the fog colour (a mod that hooks it keeps it as the background of its picture), then
     * the frustum placed at the view, then the world. A mixin is applied as a whole or not at all, so without this method a mod that hooks it lost its
     * hooks on the other methods too. The game's own frame does not come through here.
     */
    private void renderWorldPass(int pass, float partialTicks, long finishTimeNano) {
        updateFogColor(partialTicks);
        legacyconnector.v1_12_2.net.minecraft.client.renderer.culling.ICamera icamera = new legacyconnector.v1_12_2.net.minecraft.client.renderer.culling.Frustum();
        var origin = org.kylebeep.legacyconnector.v1_12_2.client.WorldFrame1122.origin(partialTicks);
        icamera.setPosition(origin.x, origin.y, origin.z);
        org.kylebeep.legacyconnector.v1_12_2.client.SecondView1122.renderWorld(partialTicks, icamera, getFOVModifier(partialTicks, true));
    }

    private float fovModifierHand;
    private float fovModifierHandPrev;

    /** The tick of the view's zoom, 1 for anything but a player. A mod that shows the world through an entity of its own changes that 1, so it is the only one in here. */
    private void updateFovModifierHand() {
        float f = 1.0F;
        if (mc.getRenderViewEntity() instanceof legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer player) f = player.getFovModifier();
        fovModifierHandPrev = fovModifierHand;
        fovModifierHand += (f - fovModifierHand) * 0.5F;
        if (fovModifierHand > 1.5F) fovModifierHand = 1.5F;
        if (fovModifierHand < 0.1F) fovModifierHand = 0.1F;
    }

    /** The zoom after this tick, from the game's own before it, while the view is a 1.12.2 mod's entity ({@code GameRendererLegacyFov1122Mixin}). */
    public float mcc$tickFov(float before) {
        fovModifierHand = before;
        updateFovModifierHand();
        return fovModifierHand;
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

    /** Fog colour for a mod's sky or overlay drawing: black (stars and far objects drawn without fog tint), or the level's fog colour of this frame. */
    public void setupFogColor(boolean black) {
        float[] view = org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.viewColor();
        if (view != null) { // the colour of a view of the mod's own: legacy GL state, the frame's fog keeps its colour
            GlStateManager.glFog(2918, black ? java.nio.FloatBuffer.wrap(new float[] {0.0F, 0.0F, 0.0F, 1.0F}) : java.nio.FloatBuffer.wrap(view.clone()));
            if (black) return;
        }
        if (black) {
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogColor(0.0F, 0.0F, 0.0F, 1.0F);
        } else {
            net.minecraft.client.renderer.FogRenderer.levelFogColor();
        }
        // 1.12.2 always wrote GL_FOG_COLOR here: a fog colour the mod set itself ends as well
        if (view == null && com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor() != null) {
            GlStateManager.glFog(2918, java.nio.FloatBuffer.wrap(com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor().clone()));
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
        org.kylebeep.legacyconnector.v1_7_10.client.CameraTurn.apply();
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
        boolean inFrame = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.active(); // outside one there is no old state to set, and it would stay for the next
        if (inFrame) {
            enableLightmap();
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.beginHeldItems();
        }
        try {
            mc.gameRenderer.itemInHandRenderer.renderHandsWithItems(partialTicks, pose, buffers, mc.player,
                    mc.getEntityRenderDispatcher().getPackedLightCoords(mc.player, partialTicks));
            buffers.endBatch();
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing the hands", e);
        } finally {
            if (inFrame) {
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.endHeldItems();
                disableLightmap();
            }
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

    /** The colour of the view a mod draws of its own; the frame's otherwise. */
    public static float mcc$get$fogColorRed(EntityRenderer r) {
        float[] view = org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.viewColor();
        return view != null ? view[0] : net.minecraft.client.renderer.FogRenderer.fogRed;
    }

    public static float mcc$get$fogColorGreen(EntityRenderer r) {
        float[] view = org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.viewColor();
        return view != null ? view[1] : net.minecraft.client.renderer.FogRenderer.fogGreen;
    }

    public static float mcc$get$fogColorBlue(EntityRenderer r) {
        float[] view = org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.viewColor();
        return view != null ? view[2] : net.minecraft.client.renderer.FogRenderer.fogBlue;
    }

    // a colour a mod writes is the one setupFogColor(false) sets up
    public static void mcc$set$fogColorRed(EntityRenderer r, float value) {
        float[] view = org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.viewColor();
        if (view != null) view[0] = value;
        else net.minecraft.client.renderer.FogRenderer.fogRed = value;
    }

    public static void mcc$set$fogColorGreen(EntityRenderer r, float value) {
        float[] view = org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.viewColor();
        if (view != null) view[1] = value;
        else net.minecraft.client.renderer.FogRenderer.fogGreen = value;
    }

    public static void mcc$set$fogColorBlue(EntityRenderer r, float value) {
        float[] view = org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.viewColor();
        if (view != null) view[2] = value;
        else net.minecraft.client.renderer.FogRenderer.fogBlue = value;
    }

    // ------------------------------------------------------------------ the parts of a world pass, for mods that draw a view of their own

    /** The fog range at the render view entity ({@code startCoords} -1: the sky's), into the legacy GL state. */
    private void setupFog(int startCoords, float partialTicks) {
        setupFogColor(false);
        GlStateManager.glNormal3f(0.0F, -1.0F, 0.0F);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        org.kylebeep.legacyconnector.v1_12_2.client.ViewFog1122.range(startCoords == -1, partialTicks);
        GlStateManager.enableColorMaterial();
        GlStateManager.enableFog();
        GlStateManager.colorMaterial(1028, 4608); // GL_FRONT, GL_AMBIENT
    }

    /** Works out the fog colour at the render view entity: {@code fogColorRed}, green and blue, and the colour of the next clear. */
    private void updateFogColor(float partialTicks) {
        float[] c = org.kylebeep.legacyconnector.v1_12_2.client.ViewFog1122.color(partialTicks);
        if (c != null) GlStateManager.clearColor(c[0], c[1], c[2], 0.0F);
    }

    /** The tilt of the view of an entity that was hurt, on the current matrix. */
    private void hurtCameraEffect(float partialTicks) {
        var game = net.minecraft.client.Minecraft.getInstance();
        if (game == null || game.gameRenderer == null || game.getCameraEntity() == null) return;
        var tilt = new com.mojang.blaze3d.vertex.PoseStack();
        game.gameRenderer.bobHurt(tilt, partialTicks);
        GlStateManager.multMatrix(java.nio.FloatBuffer.wrap(tilt.last().pose().get(new float[16])));
    }

    /** The clouds with their farther projection; the world's projection is loaded after. */
    private void renderCloudsCheck(RenderGlobal renderGlobalIn, float partialTicks, int pass, double x, double y, double z) {
        if (Minecraft.mcc$get$gameSettings(mc).shouldRenderClouds() == 0) return;
        mc.profiler.endStartSection("clouds");
        mcc$perspective(partialTicks, 4.0F);
        GlStateManager.pushMatrix();
        setupFog(0, partialTicks);
        renderGlobalIn.renderClouds(partialTicks, pass, x, y, z);
        GlStateManager.disableFog();
        GlStateManager.popMatrix();
        mcc$perspective(partialTicks, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.SQRT_2);
    }

    /** The form of 1.8.9 to 1.10.2: the clouds from where the render view entity is. */
    private void renderCloudsCheck(RenderGlobal renderGlobalIn, float partialTicks, int pass) {
        double[] at = RenderGlobal.mcc$viewPosition(partialTicks);
        if (at != null) renderCloudsCheck(renderGlobalIn, partialTicks, pass, at[0], at[1], at[2]);
    }

    private void mcc$perspective(float partialTicks, float far) {
        GlStateManager.matrixMode(5889); // GL_PROJECTION
        GlStateManager.loadIdentity();
        legacyconnector.v1_12_2.org.lwjgl.util.glu.Project.gluPerspective(getFOVModifier(partialTicks, true),
                (float) Minecraft.mcc$get$displayWidth(mc) / (float) Minecraft.mcc$get$displayHeight(mc), 0.05F, mcc$get$farPlaneDistance(this) * far);
        GlStateManager.matrixMode(5888); // GL_MODELVIEW
    }

    /** Rain and snow around the render view entity, or the dimension's own weather renderer. */
    protected void renderRainSnow(float partialTicks) {
        org.kylebeep.legacyconnector.client.SecondWorldView.drawWeather(net.minecraft.client.Minecraft.getInstance().getCameraEntity(), partialTicks);
    }
}
