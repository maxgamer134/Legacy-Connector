package legacyconnector.v1_7_10.net.minecraft.client.renderer;

import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;

/** 1.7.10's world renderer object: mods set a couple of its debug fields; rendering itself is the modern game's. */
public class EntityRenderer implements legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManagerReloadListener {
    /** 3D anaglyph mode (gone from the modern game: always off). */
    public static boolean anaglyphEnable;
    public final ItemRenderer itemRenderer;
    public int debugViewDirection;
    /** The smooth camera's filters: mods reset them or put their own in. */
    public legacyconnector.v1_7_10.net.minecraft.util.MouseFilter mouseFilterXAxis = new legacyconnector.v1_7_10.net.minecraft.util.MouseFilter();
    public legacyconnector.v1_7_10.net.minecraft.util.MouseFilter mouseFilterYAxis = new legacyconnector.v1_7_10.net.minecraft.util.MouseFilter();
    public boolean debugView;
    /** Phantom: the render distance in blocks (redirected to {@link #mcc$get$farPlaneDistance}). */
    @Deprecated
    public float farPlaneDistance;
    /** The value a mod gave a renderer of its own. */
    private float mcc$farPlaneDistance;
    public int rendererUpdateCount;
    private final legacyconnector.v1_7_10.net.minecraft.client.gui.MapItemRenderer theMapItemRenderer;

    public EntityRenderer() {
        this(null, null);
    }

    /** 1.5.2/1.6.4 shape {@code new EntityRenderer(mc)} (renderer replacements such as Morph's and More Player Models'). */
    public EntityRenderer(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc) {
        this(mc, null);
    }

    /** Mods subclass it for alternative views (Witchery's entity viewer, Fisk's Heroes' camera); the modern game still renders. */
    public EntityRenderer(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc, legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager manager) {
        this.itemRenderer = new ItemRenderer(mc);
        this.theMapItemRenderer = new legacyconnector.v1_7_10.net.minecraft.client.gui.MapItemRenderer(
                legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE);
    }

    /** Draws legacy map data (mods' lecterns, atlases and wireless maps). */
    public legacyconnector.v1_7_10.net.minecraft.client.gui.MapItemRenderer getMapItemRenderer() {
        return theMapItemRenderer;
    }

    /** 1.7.10 set it from the render distance at the start of every world pass, so on the renderer in use it is always that. */
    public static float mcc$get$farPlaneDistance(EntityRenderer r) {
        var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        return mcc$farPlane(r, mc != null && mc.entityRenderer == r, legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$renderDistanceChunks(null));
    }

    static float mcc$farPlane(EntityRenderer r, boolean inUse, int chunks) {
        return inUse ? chunks * 16 : r.mcc$farPlaneDistance;
    }

    /** Without effect on the renderer in use. */
    public static void mcc$set$farPlaneDistance(EntityRenderer r, float value) {
        r.mcc$farPlaneDistance = value;
    }

    /** The field of view in degrees: the one the modern renderer projects the world with ({@code client/LegacyFov}). */
    public float getFOVModifier(float partialTicks, boolean useSetting) {
        return org.kylebeep.legacyconnector.client.LegacyFov.degrees(partialTicks, useSetting);
    }

    /** Finds what the crosshair is on (block or entity), from the current camera entity: the modern pick. */
    public void getMouseOver(float partialTicks) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.gameRenderer != null && mc.level != null && mc.getCameraEntity() != null) org.kylebeep.legacyconnector.v1_7_10.client.LegacyRendererOverrides.modernPick(partialTicks);
    }

    /**
     * 1.7.10 loaded the world projection and camera matrices here before drawing world overlays. The modern game renderer owns
     * both; this keeps the fields legacy code reads afterwards (far plane, billboard rotations) up to date.
     */
    public void setupCameraTransform(float partialTicks, int pass) {
        mcc$farPlaneDistance = legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$renderDistanceChunks(null) * 16;
        var mc = net.minecraft.client.Minecraft.getInstance();
        var camera = mc.gameRenderer == null ? null : mc.gameRenderer.getMainCamera();
        if (camera != null && camera.isInitialized()) ActiveRenderInfo.mcc$update(camera.getYRot(), camera.getXRot());
    }

    /**
     * Turns the matrix by the camera, for code that set up a projection and an empty model-view of its own (a sky drawn with another far plane; mods open this
     * by reflection). Roll, pitch and yaw are the modern camera's, with what mods' handlers and the view behind or before the player made of them. As in 1.7.10
     * the matrix then stands where the world is drawn from, the viewer's eye, also in third person. Under the game's own projection the camera is in the
     * game's model-view already, and nothing is done.
     */
    private void orientCamera(float partialTicks) {
        if (!org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.ownProjection()) return;
        var camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
        mcc$orient(camera.getRoll(), camera.getXRot(), camera.getYRot(),
                org.kylebeep.legacyconnector.v1_7_10.client.RenderEvents1710.legacyOrigin(camera, partialTicks).subtract(camera.getPosition()));
    }

    /** {@link #orientCamera} from a camera's angles; {@code origin}: where the world is drawn from, as seen from the camera. */
    public static void mcc$orient(float roll, float pitch, float yaw, net.minecraft.world.phys.Vec3 origin) {
        GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
        GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(yaw + 180.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslated(origin.x, origin.y, origin.z);
    }

    /** One tick of rain splashes and the rain sound around the camera (the modern level renderer's rain tick, which 1.7.10's did). */
    public void addRainParticles() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null || mc.levelRenderer == null || mc.gameRenderer == null) return;
        var camera = mc.gameRenderer.getMainCamera();
        if (camera != null && camera.isInitialized()) mc.levelRenderer.tickRain(camera);
    }

    /** How far behind the player the third person camera sits (mods set it by reflection: Legends' giant characters). */
    public float thirdPersonDistance = 4.0F;
    public float thirdPersonDistanceTemp = 4.0F;
    /** Projection zoom factor (1.0 = normal; mods set it by reflection for scopes, binoculars and vehicle cameras). */
    public double cameraZoom = 1.0D;
    /** Camera roll angle in degrees (mods set it by reflection for vehicle banking). */
    public float camRoll;
    public float prevCamRoll;

    /**
     * The frame. A mod's subclass overrides this to set things up, calls {@code super} and undoes them afterwards: the call to here is the point where the
     * modern frame is drawn (see {@code LegacyRendererOverrides}).
     */
    public void updateCameraAndRender(float partialTicks) {
        if (theShaderGroup != null) theShaderGroup.loadShaderGroup(partialTicks);
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyRendererOverrides.yieldToModernFrame();
    }

    private legacyconnector.v1_7_10.net.minecraft.client.shader.ShaderGroup theShaderGroup;

    /** The post-processing chain the legacy code switched on (null when none). */
    public legacyconnector.v1_7_10.net.minecraft.client.shader.ShaderGroup getShaderGroup() {
        return theShaderGroup;
    }

    /** Whether a post-processing chain is on. */
    public boolean isShaderActive() {
        return theShaderGroup != null;
    }

    /** Switches the post-processing chain off and frees it. */
    /**
     * Draws the world from the render view entity into the bound framebuffer. The game draws its own view itself (a coremod hook that stands in
     * for this call from {@code updateCameraAndRender} runs after the modern world draw, see CoremodSitesShader.RENDER_WORLD, and gets nothing to
     * do here), so a mod calls this for a view of its own (a camera, a portal) into its framebuffer: {@code SecondView1710}, which draws it with
     * the game's renderer and leaves the main view as it was.
     */
    public void renderWorld(float partialTicks, long finishTimeNano) {
        org.kylebeep.legacyconnector.v1_7_10.client.SecondView1710.renderWorld(partialTicks);
    }

    public void deactivateShader() {
        if (theShaderGroup != null) {
            theShaderGroup.deleteShaderGroup();
            theShaderGroup = null;
        }
        shaderIndex = shaderCount;
    }

    /** The screen shaders {@link #activateNextShader()} goes through, in the game's order. */
    private static final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation[] shaderResourceLocations = java.util.stream.Stream.of(
            "notch", "fxaa", "art", "bumpy", "blobs2", "pencil", "color_convolve", "deconverge", "flip", "invert", "ntsc", "outline",
            "phosphor", "scan_pincushion", "sobel", "bits", "desaturate", "green", "blur", "wobble", "blobs", "antialias")
            .map(name -> new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("shaders/post/" + name + ".json")).toArray(legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation[]::new);
    /** The index that means no shader: one past the last. */
    public static final int shaderCount = shaderResourceLocations.length;
    private int shaderIndex = shaderCount;

    /** The next screen shader of the game's list, after the last one none (the game's own debug key did this). */
    public void activateNextShader() {
        if (theShaderGroup != null) theShaderGroup.deleteShaderGroup();
        theShaderGroup = null;
        shaderIndex = (shaderIndex + 1) % (shaderResourceLocations.length + 1);
        if (shaderIndex == shaderCount) return;
        activateNextShader(shaderResourceLocations[shaderIndex]);
        // a chain this game cannot load leaves none on, as the game's own failure did
        if (!theShaderGroup.mcc$loaded()) {
            theShaderGroup = null;
            shaderIndex = shaderCount;
        }
    }

    /** Switches a post-processing chain ({@code shaders/post/<name>.json}) on, replacing the current one. Not a method of the game: it had none with a location. */
    public void activateNextShader(legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation location) {
        if (theShaderGroup != null) theShaderGroup.deleteShaderGroup();
        theShaderGroup = new legacyconnector.v1_7_10.net.minecraft.client.shader.ShaderGroup(
                legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE, null, null, location);
    }

    /** Its earlier name here, for jars translated before. */
    public void func_147705_c(legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation location) {
        activateNextShader(location);
    }

    /** The window has a new size: the running chain's framebuffers get it. */
    public void updateShaderGroupSize(int width, int height) {
        if (OpenGlHelper.shadersSupported && theShaderGroup != null) theShaderGroup.createBindFramebuffers(width, height);
    }

    /** Draws the signs of a running broadcast over the game. */
    public void func_152430_c(float partialTicks) {
        setupOverlayRendering();
        var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        var resolution = new legacyconnector.v1_7_10.net.minecraft.client.gui.ScaledResolution(mc, legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$displayWidth(mc), legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$displayHeight(mc));
        mc.ingameGUI.renderStreamIndicator(resolution.getScaledWidth(), resolution.getScaledHeight());
    }

    /** How bright night vision makes the world, 0 to 1 (flashes when the effect is about to end). */
    public float getNightVisionBrightness(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, float partialTicks) {
        return player != null && player.mcc$entity instanceof net.minecraft.world.entity.LivingEntity living
                ? net.minecraft.client.renderer.GameRenderer.getNightVisionScale(living, partialTicks) : 0.0F;
    }

    /** The per-tick update of the renderer (the modern renderer's tick: light, item in hand, rain). */
    public void updateRenderer() {
        var gameRenderer = net.minecraft.client.Minecraft.getInstance().gameRenderer;
        if (gameRenderer != null) gameRenderer.tick();
        rendererUpdateCount++;
    }

    /** What {@code updateRenderer} counted up each tick, for mods that draw rain or snow themselves; the fog's and the boss's values are read where a mod asks. */
    public void mcc$tick(net.minecraft.client.renderer.GameRenderer game) {
        rendererUpdateCount = org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getInt(net.minecraft.client.renderer.GameRenderer.class, game, "confusionAnimationTick");
    }

    /** The first person hand (private in 1.7.10; mods open it to draw the hand from their RenderHandEvent handler). The render pass only mattered to anaglyph. */
    public void renderHand(float partialTicks, int pass) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientEvents1710.renderHand(partialTicks);
    }

    /** The camera shake of a hit: tilts the current matrix as the player's damage animation does. */
    public void hurtCameraEffect(float partialTicks) {
        var pose = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.pose();
        if (pose != null) net.minecraft.client.Minecraft.getInstance().gameRenderer.bobHurt(pose, partialTicks);
    }

    /** The walking sway of the camera: rotates and offsets the current matrix as the view bobbing option does (nothing when it is off). */
    public void setupViewBobbing(float partialTicks) {
        var pose = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.pose();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (pose != null && mc.options.bobView().get()) mc.gameRenderer.bobView(pose, partialTicks);
    }

    /** The lightmap unit's GL_TEXTURE_2D off, the default unit selected again: what is drawn next takes no light (full bright). The same calls from 1.2.5 to 1.7.10. */
    public void disableLightmap(double partialTicks) {
        OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    /**
     * The lightmap on the second texture unit, switched on: what is drawn next takes its brightness again. As 1.7.10's, it leaves the current colour white,
     * the model-view matrix selected and the default unit active. Two of its calls are the emulation's own: the unit's texture matrix (scale 1/256, translate 8)
     * is built into how lightmap coordinates are packed and read ({@code OpenGlHelper.setLightmapTextureCoords}, {@code GlslTranslator}), and the lightmap is the
     * modern game's, which sets the linear filter itself whenever it binds it. Binding 0 stands for it: a texture a mod left on the unit is dropped.
     */
    public void enableLightmap(double partialTicks) {
        OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GL11.glMatrixMode(5888); // GL_MODELVIEW
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    /** {@link #disableLightmap} by its SRG name. */
    public void func_78483_a(double partialTicks) {
        disableLightmap(partialTicks);
    }

    /** {@link #enableLightmap} by its SRG name. */
    public void func_78463_b(double partialTicks) {
        enableLightmap(partialTicks);
    }

    /** The offsets of the rain and snow curtains around the camera, 32 x 32 columns ({@code z << 5 | x}, 16 is the camera's own); null until it rains the first time. */
    public float[] rainXCoords;
    public float[] rainYCoords;

    /**
     * Draws the rain and snow around the camera. A mod's subclass overrides this to draw rain of its own or adds to it; the call to here is the point where the modern game
     * draws its weather (see {@code LegacyRendererOverrides.rain}).
     */
    protected void renderRainSnow(float partialTicks) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level != null && level.getRainLevel(partialTicks) > 0.0F && (rainXCoords == null || rainYCoords == null)) {
            float[][] offsets = mcc$rainOffsetTable();
            rainXCoords = offsets[0];
            rainYCoords = offsets[1];
        }
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyRendererOverrides.yieldToModernRain();
    }

    /** The layer's way in to the overridable {@link #renderRainSnow}. */
    public final void mcc$renderRainSnow(float partialTicks) {
        renderRainSnow(partialTicks);
    }

    /** 1.7.10's table: each column's distance from the camera turned by a quarter and brought to length 1 (the camera's own column divides 0 by 0, as it did). */
    static float[][] mcc$rainOffsetTable() {
        float[] xs = new float[1024], ys = new float[1024];
        for (int row = 0; row < 32; row++) {
            for (int column = 0; column < 32; column++) {
                float x = column - 16, z = row - 16;
                float length = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.sqrt_float(x * x + z * z);
                xs[row << 5 | column] = -z / length;
                ys[row << 5 | column] = x / length;
            }
        }
        return new float[][] {xs, ys};
    }

    /** The GUI's matrices again: HUD code calls it after drawing with a scale or a projection of its own (screens and overlays start with them). */
    public void setupOverlayRendering() {
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$setupOverlay();
    }

    /**
     * 1.7.10's EntityRenderer is a resource reload listener (it reloaded its post shaders); mods that replace it register their
     * subclass with the resource manager, so the interface must be there. The modern game reloads its own shaders.
     */
    @Override
    public void onResourceManagerReload(legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager manager) {
    }

    /** Phantom: the game. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc;

    public static legacyconnector.v1_7_10.net.minecraft.client.Minecraft mcc$get$mc(EntityRenderer e) {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
    }

    /** Phantom: the entity under the crosshair. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.entity.Entity pointedEntity;

    public static legacyconnector.v1_7_10.net.minecraft.entity.Entity mcc$get$pointedEntity(EntityRenderer e) {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$pointedEntity(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
    }

    /** Phantom: the eased zoom of the view (sprinting, a drawn bow) of this tick and of the one before. */
    @Deprecated
    public float fovModifierHand;
    @Deprecated
    public float fovModifierHandPrev;

    public static float mcc$get$fovModifierHand(EntityRenderer e) {
        return mcc$zoom("fov");
    }

    public static void mcc$set$fovModifierHand(EntityRenderer e, float value) {
        mcc$zoom("fov", value);
    }

    public static float mcc$get$fovModifierHandPrev(EntityRenderer e) {
        return mcc$zoom("oldFov");
    }

    public static void mcc$set$fovModifierHandPrev(EntityRenderer e, float value) {
        mcc$zoom("oldFov", value);
    }

    private static float mcc$zoom(String field) {
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.get(net.minecraft.client.renderer.GameRenderer.class,
                net.minecraft.client.Minecraft.getInstance().gameRenderer, field) instanceof Float f ? f : 1.0F;
    }

    private static void mcc$zoom(String field, float value) {
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(net.minecraft.client.renderer.GameRenderer.class,
                net.minecraft.client.Minecraft.getInstance().gameRenderer, field, value);
    }

    /** Phantom: the colour of the fog of the last frame. */
    @Deprecated
    public float fogColorRed;

    public static float mcc$get$fogColorRed(EntityRenderer e) {
        return net.minecraft.client.renderer.FogRenderer.fogRed;
    }

    /** Phantom: the colour of the fog of the last frame. */
    @Deprecated
    public float fogColorGreen;

    public static float mcc$get$fogColorGreen(EntityRenderer e) {
        return net.minecraft.client.renderer.FogRenderer.fogGreen;
    }

    /** Phantom: the colour of the fog of the last frame. */
    @Deprecated
    public float fogColorBlue;

    public static float mcc$get$fogColorBlue(EntityRenderer e) {
        return net.minecraft.client.renderer.FogRenderer.fogBlue;
    }

    public static void mcc$set$fogColorRed(EntityRenderer e, float value) {
        net.minecraft.client.renderer.FogRenderer.fogRed = value;
    }

    public static void mcc$set$fogColorGreen(EntityRenderer e, float value) {
        net.minecraft.client.renderer.FogRenderer.fogGreen = value;
    }

    public static void mcc$set$fogColorBlue(EntityRenderer e, float value) {
        net.minecraft.client.renderer.FogRenderer.fogBlue = value;
    }

    /** Phantom: the light at the viewer as the fog follows it, washed out by the view distance. */
    @Deprecated
    public float fogColor1;

    public static float mcc$get$fogColor1(EntityRenderer e) {
        return org.kylebeep.legacyconnector.client.OldFogColor.followed(1.0F);
    }

    public static void mcc$set$fogColor1(EntityRenderer e, float value) {
        org.kylebeep.legacyconnector.client.OldFogColor.follow(true, value);
    }

    /** Phantom: {@link #fogColor1} a tick ago. */
    @Deprecated
    public float fogColor2;

    public static float mcc$get$fogColor2(EntityRenderer e) {
        return org.kylebeep.legacyconnector.client.OldFogColor.followed(0.0F);
    }

    public static void mcc$set$fogColor2(EntityRenderer e, float value) {
        org.kylebeep.legacyconnector.client.OldFogColor.follow(false, value);
    }

    /** Phantom: how far a boss darkens the sky, 0 to 1. */
    @Deprecated
    public float bossColorModifier;

    public static float mcc$get$bossColorModifier(EntityRenderer e) {
        return net.minecraft.client.Minecraft.getInstance().gameRenderer.getDarkenWorldAmount(1.0F);
    }

    public static void mcc$set$bossColorModifier(EntityRenderer e, float value) {
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(net.minecraft.client.renderer.GameRenderer.class,
                net.minecraft.client.Minecraft.getInstance().gameRenderer, "darkenWorldAmount", value);
    }

    /** Phantom: {@link #bossColorModifier} a tick ago. */
    @Deprecated
    public float bossColorModifierPrev;

    public static float mcc$get$bossColorModifierPrev(EntityRenderer e) {
        return net.minecraft.client.Minecraft.getInstance().gameRenderer.getDarkenWorldAmount(0.0F);
    }

    public static void mcc$set$bossColorModifierPrev(EntityRenderer e, float value) {
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(net.minecraft.client.renderer.GameRenderer.class,
                net.minecraft.client.Minecraft.getInstance().gameRenderer, "darkenWorldAmountO", value);
    }

    private legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.DynamicTexture mcc$lightmapTexture;

    /** Phantom: the lightmap the game draws with ({@link #mcc$get$lightmapTexture}). */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.DynamicTexture lightmapTexture;

    public static legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.DynamicTexture mcc$get$lightmapTexture(EntityRenderer e) {
        if (e.mcc$lightmapTexture == null) {
            e.mcc$lightmapTexture = new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.LightmapTexture();
        }
        return e.mcc$lightmapTexture;
    }

    /** Phantom: the name of {@link #lightmapTexture} ({@link #mcc$get$locationLightMap}): mods bind the lightmap by it. */
    @Deprecated
    private legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation locationLightMap;

    public static legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation mcc$get$locationLightMap(EntityRenderer e) {
        if (e.mcc$locationLightMap != null) return e.mcc$locationLightMap;
        var name = org.kylebeep.legacyconnector.core.client.LightmapColours.textureName();
        return new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(name.getNamespace(), name.getPath());
    }

    private legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation mcc$locationLightMap;

    public static void mcc$set$locationLightMap(EntityRenderer e, legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation v) {
        e.mcc$locationLightMap = v;
    }

    public static void mcc$set$lightmapTexture(EntityRenderer e, legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.DynamicTexture v) {
        e.mcc$lightmapTexture = v;
    }

    private int[] mcc$lightmapColors;

    /** Phantom: the 256 light colours of now: the data of {@link #lightmapTexture}, always the same array ({@link org.kylebeep.legacyconnector.core.client.LightmapColours}). */
    @Deprecated
    public int[] lightmapColors;

    public static int[] mcc$get$lightmapColors(EntityRenderer e) {
        if (e.mcc$lightmapColors == null) e.mcc$lightmapColors = org.kylebeep.legacyconnector.core.client.LightmapColours.keep(mcc$get$lightmapTexture(e).getTextureData());
        return e.mcc$lightmapColors;
    }

    public static void mcc$set$lightmapColors(EntityRenderer e, int[] v) {
        if (e.mcc$lightmapColors != null) org.kylebeep.legacyconnector.core.client.LightmapColours.drop(e.mcc$lightmapColors);
        e.mcc$lightmapColors = v == null ? null : org.kylebeep.legacyconnector.core.client.LightmapColours.keep(v);
    }

    private static final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation locationRainPng = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("textures/environment/rain.png");
    private static final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation locationSnowPng = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("textures/environment/snow.png");
    private java.util.Random random = new java.util.Random();
}
