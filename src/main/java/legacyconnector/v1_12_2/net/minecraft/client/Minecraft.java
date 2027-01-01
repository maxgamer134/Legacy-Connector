package legacyconnector.v1_12_2.net.minecraft.client;

import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP;
import legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IReloadableResourceManager;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * The client singleton as 1.12 mods see it: a view over the modern client. Fields that change (player, world, open screen, window size)
 * are phantoms answered by their {@code mcc$get$} accessors.
 */
public class Minecraft implements legacyconnector.v1_12_2.net.minecraft.util.IThreadListener {
    // 1.12's own state that mixins shadow and mods read: the game's logger, the main loop's running flag, the crash flag
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger("Minecraft");
    volatile boolean running = true;
    private boolean hasCrashed;
    /** The report the game goes down with ({@link #crashed}), null until then. */
    private legacyconnector.v1_12_2.net.minecraft.crash.CrashReport crashReporter;
    /**
     * Whether this is a client. Client-only mods call {@link #getMinecraft()} on dedicated servers too (CTM's preInit); there the
     * client singletons below stay null, since loading them would load modern client classes.
     */
    private static final boolean CLIENT = net.neoforged.fml.loading.FMLEnvironment.dist.isClient();
    private static final Minecraft INSTANCE = new Minecraft();

    public static final boolean IS_RUNNING_ON_MAC = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac");

    /** The thread the game runs on (sampling profilers ask for it). */
    private final Thread thread = CLIENT ? org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.gameThread() : Thread.currentThread();

    public Minecraft() {
    }

    /**
     * 1.12's constructor, which made the object the running game. Here the game runs already, so a mod's own subclass is one more view of it and
     * {@link #getMinecraft()} keeps answering with the first; the configuration asked for (folders, window, session) is the running game's.
     */
    public Minecraft(legacyconnector.v1_12_2.net.minecraft.client.main.GameConfiguration gameConfig) {
        this();
    }

    @Deprecated
    public EntityPlayerSP player;
    @Deprecated
    public WorldClient world;
    @Deprecated
    public GuiScreen currentScreen;
    @Deprecated
    public int displayWidth;
    @Deprecated
    public int displayHeight;
    @Deprecated
    public GameSettings gameSettings;
    /** Phantom: true while playing with the mouse captured. */
    @Deprecated
    public boolean inGameHasFocus;
    /** Phantom: the entity under the crosshair. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity pointedEntity;

    /** Null while the mods are constructed and in preInit, as in 1.12: see {@link #mcc$makeFonts}. */
    public FontRenderer fontRenderer;
    /** 1.12's enchanting-table alphabet: a renderer on the game's own Standard Galactic sheet (mods write hidden names with it). */
    public FontRenderer standardGalacticFontRenderer;

    /**
     * Makes the font renderers where 1.12's {@code init} did: after {@code beginMinecraftLoading} (the mods' construction and preInit, and the registry
     * events). A mod's code in the renderer's constructor asks for the game: made with the fields of this class it found none, and then no mod could load
     * this class any more.
     */
    public synchronized void mcc$makeFonts() {
        if (!CLIENT) return;
        if (fontRenderer == null) fontRenderer = FontRenderer.mcc$INSTANCE;
        if (standardGalacticFontRenderer == null) standardGalacticFontRenderer = new FontRenderer(mcc$get$gameSettings(this),
                new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("textures/font/ascii_sga.png"), renderEngine, false);
    }
    /** The mods' particles (ticked and drawn by the layer). */
    public final legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleManager effectRenderer = CLIENT ? new legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleManager() : null;
    public legacyconnector.v1_12_2.net.minecraft.client.multiplayer.PlayerControllerMP playerController =
            CLIENT ? legacyconnector.v1_12_2.net.minecraft.client.multiplayer.PlayerControllerMP.mcc$INSTANCE : null;
    public final legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngame ingameGUI = CLIENT ? legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngame.mcc$INSTANCE : null;

    public legacyconnector.v1_12_2.net.minecraft.client.resources.LanguageManager getLanguageManager() {
        return legacyconnector.v1_12_2.net.minecraft.client.resources.LanguageManager.mcc$INSTANCE;
    }

    /** Phantom: the toast overlay, as {@link #getToastGui()} gives it. */
    @Deprecated
    private legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast toastGui;

    public static legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast mcc$get$toastGui(Minecraft mc) {
        return mc.getToastGui();
    }

    /** A mod's own toast stack replaces the game's (1.12.2's stack runs in place of the modern one, {@code GuiToast.mcc$install}). */
    public static void mcc$set$toastGui(Minecraft mc, legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast value) {
        legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast.mcc$install(value);
    }

    /** Phantom: 1.8.9's achievement window ({@code guiAchievement}): the toast stack, which shows it. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast guiAchievement;

    public static legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast mcc$get$guiAchievement(Minecraft mc) {
        return mc.getToastGui();
    }

    /** The tutorial (1.12.2's, over the modern one; see {@link legacyconnector.v1_12_2.net.minecraft.client.tutorial.Tutorial}). */
    public legacyconnector.v1_12_2.net.minecraft.client.tutorial.Tutorial getTutorial() {
        return legacyconnector.v1_12_2.net.minecraft.client.tutorial.Tutorial.mcc$instance();
    }

    public legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast getToastGui() {
        return legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast.mcc$current();
    }

    /** The game directory (mods build paths from it). */
    public final java.io.File gameDir = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().toFile();
    /** The launcher's assets directory as far as the layer knows it: the default place, the one {@code Launch.assetsDir} names too. */
    private final java.io.File fileAssets = new java.io.File(gameDir, "assets");
    /** 1.8.9's Twitch stream: its library went with 1.9, so this is what 1.8.9 used when the library did not load. */
    private legacyconnector.v1_12_2.net.minecraft.client.stream.IStream stream =
            new legacyconnector.v1_12_2.net.minecraft.client.stream.NullStream(new UnsupportedOperationException("the game has no Twitch streaming"));

    public legacyconnector.v1_12_2.net.minecraft.client.stream.IStream getTwitchStream() {
        return stream;
    }

    /** Phantom: when F3+C went down, -1 while it is up ({@link #mcc$get$debugCrashKeyPressTime}). */
    @Deprecated
    private long debugCrashKeyPressTime;

    public static long mcc$get$debugCrashKeyPressTime(Minecraft m) {
        if (!client() || mc() == null || mc().keyboardHandler == null) return -1L;
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getLong(net.minecraft.client.KeyboardHandler.class, mc().keyboardHandler, "debugCrashKeyTime");
    }

    public static void mcc$set$debugCrashKeyPressTime(Minecraft m, long value) {
        if (!client() || mc() == null || mc().keyboardHandler == null) return;
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(net.minecraft.client.KeyboardHandler.class, mc().keyboardHandler, "debugCrashKeyTime", value);
    }

    /** What 1.8.9 told a web page about the session: the player's name and id, and the game version the mod was made for. */
    public static java.util.Map<String, String> getSessionInfo() {
        java.util.Map<String, String> info = new java.util.HashMap<>();
        info.put("X-Minecraft-Username", getMinecraft().getSession().getUsername());
        info.put("X-Minecraft-UUID", getMinecraft().getSession().getPlayerID());
        info.put("X-Minecraft-Version", "1.8.9");
        return info;
    }

    /** The usage statistics' facts about the machine; nothing is ever sent. */
    public legacyconnector.v1_12_2.net.minecraft.profiler.PlayerUsageSnooper getPlayerUsageSnooper() {
        return legacyconnector.v1_12_2.net.minecraft.profiler.PlayerUsageSnooper.mcc$CLIENT;
    }

    /** The sections of .mcmeta files mods register; the resource manager reads the files with this very one, so it is made first. */
    public final legacyconnector.v1_12_2.net.minecraft.client.resources.data.MetadataSerializer metadataSerializer =
            new legacyconnector.v1_12_2.net.minecraft.client.resources.data.MetadataSerializer();

    private final IReloadableResourceManager resourceManager = new legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager(metadataSerializer);

    public static Minecraft getMinecraft() {
        // 1.12 had the session from the start: mods read the field by reflection and never call getSession (MDXLib's item renderers)
        if (CLIENT && INSTANCE.session == null) INSTANCE.mcc$fillSession();
        return INSTANCE;
    }

    private void mcc$fillSession() {
        try {
            if (net.minecraft.client.Minecraft.getInstance() != null) getSession();
        } catch (RuntimeException | LinkageError e) {
            // asked again on the next call
        }
    }

    private static net.minecraft.client.Minecraft mc() {
        return net.minecraft.client.Minecraft.getInstance();
    }

    public IResourceManager getResourceManager() {
        return resourceManager;
    }

    public boolean isCallingFromMinecraftThread() {
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.PacketThread1122.handling()) return false;
        // legacy mod loading (preInit..postInit) runs on a mod loading worker; 1.12 ran it on the Minecraft thread, and mods (Xaero's) check that
        return !net.neoforged.fml.loading.FMLEnvironment.dist.isClient() || mc().isSameThread() || org.kylebeep.legacyconnector.core.LegacyLifecycle.isRegistrationOpen();
    }

    public com.google.common.util.concurrent.ListenableFuture<Object> addScheduledTask(Runnable task) {
        // as 1.12: at once when already on the client thread (a queued task would run behind packets that arrived later), else queued
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return ClientTasks.add(task);
        task.run();
        return com.google.common.util.concurrent.Futures.immediateFuture(null);
    }

    /** Handing the client over as an executor makes the verifier load its class, which a dedicated server refuses: only touched on a client. */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static final class ClientTasks {
        static com.google.common.util.concurrent.ListenableFuture<Object> add(Runnable task) {
            return legacyconnector.v1_12_2.net.minecraft.util.IThreadListener.mcc$of(mc()).addScheduledTask(task);
        }
    }

    /** Runs the task on the client thread; the future completes with its result. */
    public <V> com.google.common.util.concurrent.ListenableFuture<V> addScheduledTask(java.util.concurrent.Callable<V> task) {
        com.google.common.util.concurrent.SettableFuture<V> future = com.google.common.util.concurrent.SettableFuture.create();
        Runnable run = () -> {
            try {
                future.set(task.call());
            } catch (Exception e) {
                future.setException(e);
            }
        };
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && !mc().isSameThread()) mc().execute(run);
        else org.kylebeep.legacyconnector.v1_12_2.bridge.PacketThread1122.scheduled(run);
        return future;
    }

    /** True unless connected to a remote server. */
    public boolean isSingleplayer() {
        return !net.neoforged.fml.loading.FMLEnvironment.dist.isClient() || mc().hasSingleplayerServer();
    }

    public boolean isIntegratedServerRunning() {
        return net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && mc().hasSingleplayerServer();
    }

    public static long getSystemTime() {
        return System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ screens and focus

    /** Shows a legacy screen in a modern one (null closes the screen). */
    /** Opens the pause menu. */
    public void displayInGameMenu() {
        net.minecraft.client.Minecraft.getInstance().pauseGame(false);
    }

    public void displayGuiScreen(GuiScreen screen) {
        org.kylebeep.legacyconnector.v1_12_2.client.ClientGui1122.display(screen);
    }

    public void setIngameFocus() {
        if (mc().screen == null) mc().mouseHandler.grabMouse();
    }

    public void setIngameNotInFocus() {
        mc().mouseHandler.releaseMouse();
    }

    public boolean isGamePaused() {
        return mc().isPaused();
    }

    /** Phantom: redirected to {@link #mcc$get$isGamePaused}. */
    @Deprecated
    private boolean isGamePaused;

    public static boolean mcc$get$isGamePaused(Minecraft m) {
        return client() && mc().isPaused();
    }

    /** Holds for the rest of the frame: like 1.12, the game works the flag out again (screen, open to others) at the end of each. */
    public static void mcc$set$isGamePaused(Minecraft m, boolean value) {
        if (client()) mc().pause = value;
    }

    public float getRenderPartialTicks() {
        return mc().getTimer().getGameTimeDeltaPartialTick(false);
    }

    public static boolean isAmbientOcclusionEnabled() {
        return org.kylebeep.legacyconnector.core.client.OldOptions.ambientOcclusion() != 0; // the setting as mods see it: one that draws flat turns it off meanwhile
    }

    public static boolean isFancyGraphicsEnabled() {
        return mc().options.graphicsMode().get() != net.minecraft.client.GraphicsStatus.FAST;
    }

    public static boolean isGuiEnabled() {
        return !mc().options.hideGui;
    }

    public boolean isUnicode() {
        return mc().options.forceUnicodeFont().get();
    }

    public boolean isSnooperEnabled() {
        return false;
    }

    public boolean isReducedDebug() {
        return mc().showOnlyReducedInfo();
    }

    public static int getDebugFPS() {
        return mc().getFps();
    }

    public java.net.Proxy getProxy() {
        return mc().getProxy();
    }

    public com.mojang.authlib.minecraft.MinecraftSessionService getSessionService() {
        return mc().getMinecraftSessionService();
    }

    /** Closes the game as the player would. */
    public void shutdown() {
        mc().stop();
    }

    public legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler getSoundHandler() {
        var own = mcc$soundHandler;
        return own != null ? own : legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler.mcc$INSTANCE;
    }

    /** Phantom: the sound handler; one a mod puts here is given out in place of the layer's (both play through the game's engine). */
    @Deprecated
    private legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler soundHandler;
    private volatile legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler mcc$soundHandler;

    public static legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler mcc$get$soundHandler(Minecraft m) {
        return m.getSoundHandler();
    }

    public static void mcc$set$soundHandler(Minecraft m, legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler value) {
        m.mcc$soundHandler = value;
    }

    /** The entity the camera follows (the local player unless spectating or a mod changed it). */
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity getRenderViewEntity() {
        var camera = mc().getCameraEntity();
        return camera == null ? null : EntityBridge1122.wrap(camera);
    }

    public void setRenderViewEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        var modern = entity == null ? null : entity.mcc$entity;
        org.kylebeep.legacyconnector.client.OldMobView.from1122(modern);
        mc().setCameraEntity(modern != null ? modern : ClientAccess.player());
    }

    /** Phantom: the entity the camera follows; written directly it changes without the entity's screen shader being loaded. */
    @Deprecated
    private legacyconnector.v1_12_2.net.minecraft.entity.Entity renderViewEntity;

    public static legacyconnector.v1_12_2.net.minecraft.entity.Entity mcc$get$renderViewEntity(Minecraft m) {
        return m.getRenderViewEntity();
    }

    public static void mcc$set$renderViewEntity(Minecraft m, legacyconnector.v1_12_2.net.minecraft.entity.Entity value) {
        org.kylebeep.legacyconnector.client.OldMobView.from1122(value == null ? null : value.mcc$entity);
        mc().cameraEntity = value == null ? null : value.mcc$entity;
    }

    /**
     * Reads of the modern client's player and level, kept out of this class: verifying it would load their client classes, and
     * client-only mods call {@link #getMinecraft()} on dedicated servers too (CTM's preInit).
     */
    private static final class ClientAccess {
        static net.minecraft.world.entity.Entity player() {
            return mc().player;
        }

        static net.minecraft.world.level.Level level() {
            return mc().level;
        }
    }

    // ------------------------------------------------------------------ phantom fields

    public static EntityPlayerSP mcc$get$player(Minecraft m) {
        var p = ClientAccess.player();
        return p == null ? null : EntityBridge1122.wrap(p) instanceof EntityPlayerSP sp ? sp : null;
    }

    public static WorldClient mcc$get$world(Minecraft m) {
        var level = ClientAccess.level();
        return level == null ? null : WorldBridge1122.wrap(level) instanceof WorldClient w ? w : null;
    }

    public static GuiScreen mcc$get$currentScreen(Minecraft m) {
        return org.kylebeep.legacyconnector.v1_12_2.client.ClientGui1122.currentLegacyScreen();
    }

    /** Mods assign the field to show a screen without the open/close callbacks; showing it properly is the closest. */
    public static void mcc$set$currentScreen(Minecraft m, GuiScreen screen) {
        org.kylebeep.legacyconnector.v1_12_2.client.ClientGui1122.assigned(screen);
    }

    public static int mcc$get$displayWidth(Minecraft m) {
        return org.kylebeep.legacyconnector.client.LegacyDisplaySize.width();
    }

    /** A mod sizes the world it is about to draw itself ({@code entityRenderer.renderWorld}) with these; see LegacyDisplaySize. */
    public static void mcc$set$displayWidth(Minecraft m, int width) {
        org.kylebeep.legacyconnector.client.LegacyDisplaySize.setWidth(width);
    }

    public static int mcc$get$displayHeight(Minecraft m) {
        return org.kylebeep.legacyconnector.client.LegacyDisplaySize.height();
    }

    public static void mcc$set$displayHeight(Minecraft m, int height) {
        org.kylebeep.legacyconnector.client.LegacyDisplaySize.setHeight(height);
    }

    private static GameSettings settings;

    public static synchronized GameSettings mcc$get$gameSettings(Minecraft m) {
        if (settings == null) settings = new GameSettings();
        return settings;
    }

    public static boolean mcc$get$inGameHasFocus(Minecraft m) {
        // a hidden test client never grabs the mouse (TestWindow): with no screen open it stands for the focused game a player has
        return mc().screen == null && (mc().mouseHandler.isMouseGrabbed() || org.kylebeep.legacyconnector.v1_7_10.client.TestWindow.hidden());
    }

    /** The modern game's focus is its mouse grab (no screen open): a write grabs or releases it. */
    public static void mcc$set$inGameHasFocus(Minecraft m, boolean focus) {
        var mc = mc();
        if (mc == null || mc.mouseHandler == null || focus == mc.mouseHandler.isMouseGrabbed()) return;
        if (!focus) mc.mouseHandler.releaseMouse();
        else if (mc.screen == null) mc.mouseHandler.grabMouse();
    }

    public static legacyconnector.v1_12_2.net.minecraft.entity.Entity mcc$get$pointedEntity(Minecraft m) {
        var e = mc().crosshairPickEntity;
        return e == null ? null : EntityBridge1122.wrap(e);
    }

    // ------------------------------------------------------------------ rendering objects (area R: client.renderer)

    public final legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager renderEngine =
            CLIENT ? new legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager(getResourceManager()) : null;

    public legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager getTextureManager() {
        return renderEngine;
    }

    public legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap getTextureMapBlocks() {
        return legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap.mcc$blocks();
    }

    // ------------------------------------------------------------------ the rest of the client (area R2b)

    private static boolean client() {
        return net.neoforged.fml.loading.FMLEnvironment.dist.isClient();
    }

    /** The client's singletons below are null on a dedicated server (client-only mods call {@code getMinecraft()} there too). */
    /** 1.12's field, replaced by reflection by CodeChickenLib with its own item renderer; the getter answers a replacement. */
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem renderItem = CLIENT ? mcc$renderItem() : null;

    private static legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem mcc$renderItem() {
        try {
            return legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem.mcc$instance();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    public legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem getRenderItem() {
        if (renderItem != null) return renderItem;
        return CLIENT ? legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem.mcc$instance() : null;
    }

    /**
     * 1.12's field, replaced by reflection by CodeChickenLib with its own dispatcher (its custom block rendering); the getter answers
     * a replacement when one was set. Without the field CodeChickenLib failed to initialise.
     */
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockRendererDispatcher blockRenderDispatcher = CLIENT ? mcc$dispatcher() : null;

    private static legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockRendererDispatcher mcc$dispatcher() {
        try {
            return legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockRendererDispatcher.mcc$instance();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    public legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockRendererDispatcher getBlockRendererDispatcher() {
        if (blockRenderDispatcher != null) return blockRenderDispatcher;
        return CLIENT ? legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockRendererDispatcher.mcc$instance() : null;
    }

    public legacyconnector.v1_12_2.net.minecraft.client.renderer.color.BlockColors getBlockColors() {
        return CLIENT ? legacyconnector.v1_12_2.net.minecraft.client.renderer.color.BlockColors.mcc$instance() : null;
    }

    public legacyconnector.v1_12_2.net.minecraft.client.renderer.color.ItemColors getItemColors() {
        return CLIENT ? legacyconnector.v1_12_2.net.minecraft.client.renderer.color.ItemColors.mcc$instance() : null;
    }

    // 1.12's color registries as fields (mods reach them by reflection); reads go to the live instances through the accessors
    private legacyconnector.v1_12_2.net.minecraft.client.renderer.color.ItemColors itemColors;
    private legacyconnector.v1_12_2.net.minecraft.client.renderer.color.BlockColors blockColors;

    public static legacyconnector.v1_12_2.net.minecraft.client.renderer.color.ItemColors mcc$get$itemColors(Minecraft m) {
        return m.getItemColors();
    }

    public static legacyconnector.v1_12_2.net.minecraft.client.renderer.color.BlockColors mcc$get$blockColors(Minecraft m) {
        return m.getBlockColors();
    }

    private legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer entityRendererObject;
    private legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal renderGlobalObject;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            var renderer = INSTANCE.renderGlobalObject;
            if (renderer != null) renderer.mcc$discardWorldWork();
        });
    }

    public legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager getRenderManager() {
        return CLIENT ? legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager.mcc$instance() : null;
    }

    public legacyconnector.v1_12_2.net.minecraft.client.renderer.ItemRenderer getItemRenderer() {
        return CLIENT ? legacyconnector.v1_12_2.net.minecraft.client.renderer.ItemRenderer.mcc$instance() : null;
    }

    /** Phantom: the game renderer (camera, fog, light map); mods may replace it. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer entityRenderer;

    public static synchronized legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer mcc$get$entityRenderer(Minecraft m) {
        if (m.entityRendererObject == null && CLIENT) m.entityRendererObject = legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer.mcc$instance();
        return m.entityRendererObject;
    }

    public static synchronized void mcc$set$entityRenderer(Minecraft m, legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer value) {
        m.entityRendererObject = value;
        org.kylebeep.legacyconnector.v1_12_2.client.RendererOverrides1122.replaced(value);
    }

    /** Phantom: the world renderer; made on first use, mods may replace it. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal renderGlobal;

    public static synchronized legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal mcc$get$renderGlobal(Minecraft m) {
        if (!CLIENT) return m.renderGlobalObject;
        var game = legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal.mcc$instance(); // also brings its tick counter up to date
        if (m.renderGlobalObject == null) m.renderGlobalObject = game;
        return m.renderGlobalObject;
    }

    public static synchronized void mcc$set$renderGlobal(Minecraft m, legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal value) {
        m.renderGlobalObject = value;
    }

    /** Phantom: the main framebuffer (see {@link #getFramebuffer}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer framebuffer;

    public static legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer mcc$get$framebuffer(Minecraft m) {
        return m.getFramebuffer();
    }

    /** The main framebuffer the world and screens draw into. */
    public legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer getFramebuffer() {
        return CLIENT ? legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer.mcc$main() : null;
    }

    /** Phantom: what the crosshair is on. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult objectMouseOver;

    public static legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult mcc$get$objectMouseOver(Minecraft m) {
        return client() ? org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.objectMouseOver() : null;
    }

    public static void mcc$set$objectMouseOver(Minecraft m, legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult value) {
        if (!client()) return;
        org.kylebeep.legacyconnector.v1_12_2.client.RendererOverrides1122.targeted();
        org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.setObjectMouseOver(value);
    }

    private final legacyconnector.v1_12_2.net.minecraft.client.util.SearchTreeManager searchTreeManager = new legacyconnector.v1_12_2.net.minecraft.client.util.SearchTreeManager();

    public legacyconnector.v1_12_2.net.minecraft.client.util.SearchTreeManager getSearchTreeManager() {
        if (!mcc$searchTreesFilled && client()) {
            populateSearchTreeManager();
            if (getResourceManager() instanceof legacyconnector.v1_12_2.net.minecraft.client.resources.IReloadableResourceManager manager) {
                manager.registerReloadListener(searchTreeManager);
            }
        }
        return searchTreeManager;
    }

    /** The tree registered for the key, or null. */
    public <T> legacyconnector.v1_12_2.net.minecraft.client.util.ISearchTree<T> getSearchTree(legacyconnector.v1_12_2.net.minecraft.client.util.SearchTreeManager.Key<T> key) {
        return getSearchTreeManager().get(key);
    }

    private boolean mcc$searchTreesFilled;

    /**
     * Fills the trees of all items, by the lines of their tooltips and their ids, and of all recipe book entries. The game's own searches have trees of their
     * own, so this is done when a mod first asks for these.
     */
    public void populateSearchTreeManager() {
        mcc$searchTreesFilled = true;
        var items = new legacyconnector.v1_12_2.net.minecraft.client.util.SearchTree<legacyconnector.v1_12_2.net.minecraft.item.ItemStack>(Minecraft::mcc$searchLines,
                stack -> java.util.Collections.singleton(mcc$itemName(stack)));
        legacyconnector.v1_12_2.net.minecraft.util.NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> all = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.create();
        for (legacyconnector.v1_12_2.net.minecraft.item.Item item : legacyconnector.v1_12_2.net.minecraft.item.Item.REGISTRY) {
            item.getSubItems(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.SEARCH, all);
        }
        all.forEach(items::add);
        var recipes = new legacyconnector.v1_12_2.net.minecraft.client.util.SearchTree<legacyconnector.v1_12_2.net.minecraft.client.gui.recipebook.RecipeList>(
                list -> list.getRecipes().stream().flatMap(recipe -> mcc$searchLines(recipe.getRecipeOutput()).stream()).toList(),
                list -> list.getRecipes().stream().map(recipe -> mcc$itemName(recipe.getRecipeOutput())).toList());
        legacyconnector.v1_12_2.net.minecraft.client.util.RecipeBookClient.ALL_RECIPES.forEach(recipes::add);
        items.recalculate();
        recipes.recalculate();
        searchTreeManager.register(legacyconnector.v1_12_2.net.minecraft.client.util.SearchTreeManager.ITEMS, items);
        searchTreeManager.register(legacyconnector.v1_12_2.net.minecraft.client.util.SearchTreeManager.RECIPES, recipes);
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation mcc$itemName(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return legacyconnector.v1_12_2.net.minecraft.item.Item.REGISTRY.getNameForObject(stack.getItem());
    }

    /** The tooltip's lines without formatting; the name alone when a mod's tooltip fails without a player. */
    private static java.util.List<String> mcc$searchLines(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        java.util.List<String> lines;
        try {
            lines = stack.getTooltip(null, legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL);
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 search tree tooltip", null, e);
            lines = java.util.List.of(stack.getDisplayName());
        }
        return lines.stream().map(legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting::getTextWithoutFormattingCodes).map(String::trim)
                .filter(line -> !line.isEmpty()).toList();
    }

    /** The connection to the server (null when not in a world). */
    public legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient getConnection() {
        return client() && org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.connected()
                ? legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient.mcc$INSTANCE : null;
    }

    private legacyconnector.v1_12_2.net.minecraft.server.integrated.IntegratedServer integratedServer;

    /** The single player server while one runs (a view answering from it), else null. */
    public synchronized legacyconnector.v1_12_2.net.minecraft.server.integrated.IntegratedServer getIntegratedServer() {
        if (!isIntegratedServerRunning()) return null;
        if (integratedServer == null && legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance()
                instanceof legacyconnector.v1_12_2.net.minecraft.server.integrated.IntegratedServer view) {
            // the same object FMLCommonHandler and the server's own callbacks give
            integratedServer = view;
        }
        if (integratedServer == null) {
            integratedServer = org.kylebeep.legacyconnector.v1_12_2.client.ClientObjects1122.make(
                    legacyconnector.v1_12_2.net.minecraft.server.integrated.IntegratedServer.class);
        }
        return integratedServer;
    }

    private legacyconnector.v1_12_2.net.minecraft.util.Session session;

    /** The signed-in account. */
    public synchronized legacyconnector.v1_12_2.net.minecraft.util.Session getSession() {
        if (session == null) {
            session = client() ? org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.session()
                    : new legacyconnector.v1_12_2.net.minecraft.util.Session("Player", "", "", "legacy");
        }
        return session;
    }

    private final com.mojang.authlib.properties.PropertyMap profileProperties = new com.mojang.authlib.properties.PropertyMap();

    /** The signed-in account's profile properties (its skin); asked of the session service while the map is empty, so a mod that clears it reads them anew. */
    public com.mojang.authlib.properties.PropertyMap getProfileProperties() {
        if (profileProperties.isEmpty() && client()) {
            var profile = getSession().getProfile();
            var filled = profile == null || profile.getId() == null ? null : getSessionService().fetchProfile(profile.getId(), false);
            if (filled != null) profileProperties.putAll(filled.profile().getProperties());
        }
        return profileProperties;
    }

    /** Stops the single player server, if one runs, and returns when its world is saved and closed (1.12 did that work on the calling thread). */
    public static void stopIntegratedServer() {
        if (client()) org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.stopIntegratedServer();
    }

    /** The multiplayer server played on (null in single player). */
    public legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerData getCurrentServerData() {
        return client() ? org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.currentServerData() : null;
    }

    /** The client's section profiler (records nothing until enabled). */
    public final legacyconnector.v1_12_2.net.minecraft.profiler.Profiler profiler = new legacyconnector.v1_12_2.net.minecraft.profiler.Profiler();

    private boolean connectedToRealms;

    /** Whether the game plays on a Realm (the game marks the server entry it connected with), or a mod said so. */
    public boolean isConnectedToRealms() {
        var server = net.minecraft.client.Minecraft.getInstance() == null ? null : net.minecraft.client.Minecraft.getInstance().getCurrentServer();
        return connectedToRealms || server != null && server.isRealm();
    }

    public void setConnectedToRealms(boolean value) {
        this.connectedToRealms = value;
    }

    public final java.io.File mcDataDir = gameDir;
    public final java.io.File fileResourcepacks = new java.io.File(gameDir, "resourcepacks");
    public final legacyconnector.v1_12_2.net.minecraft.client.resources.LanguageManager languageManager = !CLIENT ? null :
            legacyconnector.v1_12_2.net.minecraft.client.resources.LanguageManager.mcc$INSTANCE;
    /** The game's own assets as a legacy pack. */
    public final legacyconnector.v1_12_2.net.minecraft.client.resources.DefaultResourcePack defaultResourcePack = CLIENT ? new legacyconnector.v1_12_2.net.minecraft.client.resources.DefaultResourcePack() : null;
    /** Packs mods add by reflection, then {@code refreshResources()}: they are served to legacy resource lookups. */
    private final java.util.List<legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack> defaultResourcePacks = new java.util.ArrayList<>();

    public java.util.List<legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack> mcc$defaultResourcePacks() {
        return defaultResourcePacks;
    }
    /** Not final: mods put a list of their own here. */
    public legacyconnector.v1_12_2.net.minecraft.client.resources.ResourcePackRepository resourcePackRepository =
            new legacyconnector.v1_12_2.net.minecraft.client.resources.ResourcePackRepository(fileResourcepacks,
                    new java.io.File(gameDir, "server-resource-packs"), null, metadataSerializer, null);

    public legacyconnector.v1_12_2.net.minecraft.client.resources.ResourcePackRepository getResourcePackRepository() {
        return resourcePackRepository;
    }

    public legacyconnector.v1_12_2.net.minecraft.client.resources.SkinManager getSkinManager() {
        return legacyconnector.v1_12_2.net.minecraft.client.resources.SkinManager.mcc$instance();
    }

    /**
     * A file served by a pack a mod installed at run time (defaultResourcePacks, reloadResourcePack, a domain's FallbackResourceManager), newest
     * first; null when none has it. Asset translation uses it for resources a mod generates (GregTech's blockstates). Not a 1.12 method.
     */
    private final java.util.Set<Object> toldPacks = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** Domains of the runtime packs added by legacy mods, for the modern resource-pack bridge. */
    public java.util.Set<String> mcc$runtimeExtraPackDomains(boolean forced) {
        java.util.Set<String> domains = new java.util.HashSet<>();
        for (var pack : mcc$runtimeExtraPacks(null, forced)) {
            try {
                var names = pack.getResourceDomains();
                if (names != null) domains.addAll(names);
            } catch (RuntimeException | LinkageError ignored) {
                // A failed legacy pack does not prevent other resources from loading.
            }
        }
        return domains;
    }

    /** Newest runtime pack with this resource, excluding mod jar packs already present in the modern stack. */
    public boolean mcc$runtimeExtraPackExists(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation location, boolean forced) {
        var packs = mcc$runtimeExtraPacks(location.getResourceDomain(), forced);
        for (int i = packs.size() - 1; i >= 0; i--) {
            try {
                if (legacyconnector.v1_12_2.net.minecraft.client.resources.RuntimePackGuard.exists(packs.get(i), location)) return true;
            } catch (RuntimeException | LinkageError ignored) {
                // Continue to the next registered pack.
            }
        }
        return false;
    }

    public java.io.InputStream mcc$runtimeExtraPackStream(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation location, boolean forced) {
        var packs = mcc$runtimeExtraPacks(location.getResourceDomain(), forced);
        for (int i = packs.size() - 1; i >= 0; i--) {
            var pack = packs.get(i);
            try {
                if (legacyconnector.v1_12_2.net.minecraft.client.resources.RuntimePackGuard.exists(pack, location))
                    return legacyconnector.v1_12_2.net.minecraft.client.resources.RuntimePackGuard.open(pack, location);
            } catch (java.io.IOException | RuntimeException | LinkageError ignored) {
                // Continue to the next registered pack.
            }
        }
        return null;
    }

    /** This file of every pack added at run time that has it, oldest first (a language file adds to those of the other packs). */
    public java.util.List<net.minecraft.server.packs.resources.IoSupplier<java.io.InputStream>> mcc$runtimeExtraPackFiles(
            legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation location, boolean forced) {
        var out = new java.util.ArrayList<net.minecraft.server.packs.resources.IoSupplier<java.io.InputStream>>();
        for (var pack : mcc$runtimeExtraPacks(location.getResourceDomain(), forced)) {
            try {
                if (legacyconnector.v1_12_2.net.minecraft.client.resources.RuntimePackGuard.exists(pack, location))
                    out.add(() -> legacyconnector.v1_12_2.net.minecraft.client.resources.RuntimePackGuard.open(pack, location));
            } catch (RuntimeException | LinkageError ignored) {
                // Continue to the next registered pack.
            }
        }
        return out;
    }

    /** The packs added at run time (oldest first): those below the player's, or those hooks put behind them ({@code forced}). */
    private java.util.List<legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack> mcc$runtimeExtraPacks(String domain, boolean forced) {
        var packs = new java.util.ArrayList<legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack>();
        if (forced) {
            for (var pack : MccPacks.forced) if (domain == null || mcc$servesDomain(pack, domain)) mcc$addExtraPack(packs, pack);
            return packs;
        }
        if (resourceManager instanceof legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager m) {
            if (domain == null) {
                for (var manager : m.domainResourceManagers.values()) for (var pack : manager.mcc$packs()) mcc$addExtraPack(packs, pack);
            } else {
                var manager = m.domainResourceManagers.get(domain);
                if (manager != null) for (var pack : manager.mcc$packs()) mcc$addExtraPack(packs, pack);
            }
        }
        synchronized (defaultResourcePacks) {
            for (var pack : defaultResourcePacks) if (!legacyconnector.v1_12_2.net.minecraftforge.fml.client.FMLClientHandler.mcc$isModPack(pack) && (domain == null || mcc$servesDomain(pack, domain))) mcc$addExtraPack(packs, pack);
        }
        packs.removeAll(MccPacks.forced);
        return packs;
    }

    /** A 1.12 pack is queried only within the domains it advertises, even if resourceExists is permissive. */
    private static boolean mcc$servesDomain(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack pack, String domain) {
        try {
            var domains = pack.getResourceDomains();
            return domains != null && domains.contains(domain);
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    private static void mcc$addExtraPack(java.util.List<legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack> packs,
                                         legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack pack) {
        if (pack != null && (!(pack instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLContainerHolder)
                    || legacyconnector.v1_12_2.net.minecraftforge.fml.client.FMLClientHandler.mcc$isAddedPack(pack))
                && !(pack instanceof legacyconnector.v1_12_2.net.minecraft.client.resources.DefaultResourcePack)
                && !(pack instanceof legacyconnector.v1_12_2.net.minecraft.client.resources.ResourcePackRepository.ModernPack) && !packs.contains(pack)) packs.add(pack);
    }

    public java.io.InputStream mcc$runtimePackStream(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation location) {
        java.util.List<legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack> packs = new java.util.ArrayList<>();
        if (resourceManager instanceof legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager m) {
            var fm = m.domainResourceManagers.get(location.getResourceDomain());
            if (fm != null) packs.addAll(fm.mcc$packs());
        }
        synchronized (defaultResourcePacks) {
            for (var p : defaultResourcePacks) if (!legacyconnector.v1_12_2.net.minecraftforge.fml.client.FMLClientHandler.mcc$isModPack(p) && mcc$servesDomain(p, location.getResourceDomain()) && !packs.contains(p)) packs.add(p);
        }
        for (int i = packs.size() - 1; i >= 0; i--) {
            var pack = packs.get(i);
            try {
                // a pack that is also a reload listener (GregTech's hook loads its templates there) has not been told yet when translation runs first
                if (pack instanceof legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManagerReloadListener l) {
                    boolean first;
                    synchronized (toldPacks) {
                        first = toldPacks.add(l);
                    }
                    if (first) l.onResourceManagerReload(resourceManager);
                }
                if (legacyconnector.v1_12_2.net.minecraft.client.resources.RuntimePackGuard.exists(pack, location))
                    return legacyconnector.v1_12_2.net.minecraft.client.resources.RuntimePackGuard.open(pack, location);
            } catch (java.io.IOException | RuntimeException | LinkageError e) {
                // a broken pack serves nothing
            }
        }
        return null;
    }

    /** What coremod hooks in {@code refreshResources} added at the last load; not fields of the game's class, which mods search by type. */
    private static final class MccPacks {
        /** Behind the default packs. */
        static volatile java.util.List<legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack> hooked = java.util.List.of();
        /** Behind the player's packs. */
        static volatile java.util.List<legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack> forced = java.util.List.of();
    }

    /**
     * What each {@code refreshResources} did with its list of packs: packs mods put into {@code defaultResourcePacks} are added to the legacy lookups, then
     * those of coremod hooks, which are asked again each time. Runs when the game starts to load its resources and when a mod asks for a reload.
     */
    public void mcc$listPacks() {
        if (!(resourceManager instanceof legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager m)) return;
        synchronized (defaultResourcePacks) {
            m.mcc$remove(MccPacks.hooked);
            m.mcc$remove(MccPacks.forced);
            for (var pack : defaultResourcePacks.stream().filter(java.util.Objects::nonNull).toList()) mcc$load(m, pack);
            var above = new java.util.ArrayList<>(mcc$chosenOfOwnList(resourcePackRepository));
            above.addAll(mcc$hooked(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.RESOURCE_PACKS));
            MccPacks.hooked = java.util.List.copyOf(above);
            for (var pack : MccPacks.hooked) mcc$load(m, pack);
            MccPacks.forced = mcc$hooked(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.RESOURCE_PACKS_FORCED);
            for (var pack : MccPacks.forced) mcc$load(m, pack);
        }
    }

    /** The packs chosen in a list a mod put in place of the game's; those of the game's own list the game serves itself. */
    static java.util.List<legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack> mcc$chosenOfOwnList(
            legacyconnector.v1_12_2.net.minecraft.client.resources.ResourcePackRepository list) {
        if (list == null || !list.mcc$own()) return java.util.List.of();
        return list.getRepositoryEntries().stream().map(legacyconnector.v1_12_2.net.minecraft.client.resources.ResourcePackRepository.Entry::getResourcePack)
                .filter(java.util.Objects::nonNull).toList();
    }

    private static void mcc$load(legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager m, legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack pack) {
        try {
            if (!legacyconnector.v1_12_2.net.minecraftforge.fml.client.FMLClientHandler.mcc$isModPack(pack) && !m.mcc$has(pack)) m.reloadResourcePack(pack);
        } catch (RuntimeException | LinkageError e) {
            // a broken pack serves nothing
        }
    }

    /** The packs the hooks of a place add to the game's list. */
    private java.util.List<legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack> mcc$hooked(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site site) {
        if (!site.listed()) return java.util.List.of(); // coremod hook site (no-op unless listed)
        java.util.List<legacyconnector.v1_12_2.net.minecraft.client.resources.IResourcePack> packs = new java.util.ArrayList<>(defaultResourcePacks);
        java.util.Set<Object> before = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        before.addAll(packs);
        org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.fire(site, packs);
        return packs.stream().filter(p -> p != null && !before.contains(p)).toList();
    }

    /** Reloads the resources; packs mods put into {@code defaultResourcePacks} are added to the legacy lookups first. */
    public void refreshResources() {
        mcc$listPacks();
        if (client()) org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.refreshResources();
    }

    /** Re-applies the window size to the game (the window itself belongs to the game). */
    public void resize(int width, int height) {
        if (client()) org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.resize();
    }

    /** Crashes the game with the report (on the next frame, as 1.12 did). */
    public void crashed(legacyconnector.v1_12_2.net.minecraft.crash.CrashReport report) {
        hasCrashed = true;
        crashReporter = report;
        if (client()) org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.crash(report);
    }

    public void displayCrashReport(legacyconnector.v1_12_2.net.minecraft.crash.CrashReport report) {
        crashed(report);
    }

    public legacyconnector.v1_12_2.net.minecraft.crash.CrashReport addGraphicsAndWorldToCrashReport(legacyconnector.v1_12_2.net.minecraft.crash.CrashReport report) {
        return report;
    }

    private legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker musicTicker;

    public synchronized legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker getMusicTicker() {
        if (musicTicker == null) musicTicker = new legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker(this);
        return musicTicker;
    }

    /** The music ticker if a mod replaced it with its own (by reflection), else null (not a 1.12 method). */
    public synchronized legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker mcc$replacedMusicTicker() {
        var t = musicTicker;
        return t == null || t.getClass() == legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.class ? null : t;
    }

    public legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType getAmbientMusicType() {
        return client() ? org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.ambientMusicType()
                : legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType.MENU;
    }

    /** Opens a saved world by folder name (main menu mods' "continue" buttons); a missing world opens the world creation screen. */
    public void launchIntegratedServer(String folderName, String worldName, legacyconnector.v1_12_2.net.minecraft.world.WorldSettings settings) {
        if (client()) org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.launchIntegratedServer(folderName, worldName, settings);
    }

    /** The game timer (partial tick and ticks per frame, from the game's delta tracker). */
    public final legacyconnector.v1_12_2.net.minecraft.util.Timer timer = legacyconnector.v1_12_2.net.minecraft.util.Timer.mcc$client();
    /** The last 240 frame times (fed every frame by the layer). */
    public final legacyconnector.v1_12_2.net.minecraft.util.FrameTimer frameTimer = new legacyconnector.v1_12_2.net.minecraft.util.FrameTimer();

    /** Loads the resources again on the client thread; done once the returned task has run. */
    public com.google.common.util.concurrent.ListenableFuture<Object> scheduleResourcesRefresh() {
        return addScheduledTask(this::refreshResources);
    }

    public legacyconnector.v1_12_2.net.minecraft.util.FrameTimer getFrameTimer() {
        return frameTimer;
    }

    /** Grabs and releases the cursor; a mod's own one is asked for the player's turning every frame. */
    public legacyconnector.v1_12_2.net.minecraft.util.MouseHelper mouseHelper = CLIENT ? new legacyconnector.v1_12_2.net.minecraft.util.MouseHelper() : null;

    /** Runs one client tick now (video renderers step the game frame by frame). */
    public void runTick() {
        if (client()) org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.runTick();
    }

    private legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveFormat saveLoader;

    /** The client's saves folder: its worlds, their level.dat and save handlers. */
    public synchronized legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveFormat getSaveLoader() {
        if (saveLoader == null) {
            saveLoader = new legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.AnvilSaveConverter(new java.io.File(gameDir, "saves"), getDataFixer());
        }
        return saveLoader;
    }

    /** Phantom: 1.12 skipped drawing the world while one loaded; the game decides that now. */
    @Deprecated
    public boolean skipRenderWorld;

    public static boolean mcc$get$skipRenderWorld(Minecraft m) {
        return false;
    }

    /**
     * 1.12 drew the Mojang logo as a frame of its own here while it started. The loading screen is the mod loader's now and the logo's file is gone from
     * the game, so there is nothing to draw (nor to swap, see {@link #updateDisplay}).
     */
    public void drawSplashScreen(legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager textureManagerInstance)
            throws legacyconnector.v1_12_2.org.lwjgl.LWJGLException {
    }

    /** Draws a piece of the bound 256x256 texture in one colour. */
    public void draw(int posX, int posY, int texU, int texV, int width, int height, int red, int green, int blue, int alpha) {
        var tessellator = legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.getInstance();
        var buffer = tessellator.getBuffer();
        buffer.begin(7, legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_TEX_COLOR);
        for (int corner = 0; corner < 4; corner++) { // bottom left, bottom right, top right, top left
            int x = corner == 1 || corner == 2 ? width : 0;
            int y = corner < 2 ? height : 0;
            buffer.pos(posX + x, posY + y, 0.0D).tex((texU + x) / 256.0D, (texV + y) / 256.0D).color(red, green, blue, alpha).endVertex();
        }
        tessellator.draw();
    }

    /** 1.12 swapped the window buffers here (mods drew their own loading progress); the game presents its frames itself. */
    public void updateDisplay() {
    }

    /**
     * 1.12's global keys of the keyboard event being handled: the fullscreen and screenshot keys, the coremod hooks of this method and the narrator
     * key (Ctrl+B). While the game handles the key itself its own global keys have already run and only the hooks run here.
     */
    public void dispatchKeypresses() {
        if (client()) org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8C1122.dispatchKeypresses(); // coremod hook site (no-op unless listed)
    }

    public legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer getDataFixer() {
        return legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixesManager.getDataFixer();
    }

    /** The ticks the last frame advanced. */
    public float getTickLength() {
        return client() ? org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.tickLength() : 1.0F;
    }

    /** Whether the game runs on a 64-bit Java. */
    public boolean isJava64bit() {
        String[] keys = {"sun.arch.data.model", "com.ibm.vm.bitmode", "os.arch"};
        for (String key : keys) {
            String value = System.getProperty(key);
            if (value != null && value.contains("64")) return true;
        }
        return false;
    }

    public String getVersion() {
        return "1.12.2";
    }

    public String getVersionType() {
        return client() ? org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.versionType() : "release";
    }

    public boolean isDemo() {
        return client() && org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.isDemo();
    }

    /** {@code loadWorld(null)} leaves the world (back to the title screen); a client world cannot be swapped in. */
    public void loadWorld(WorldClient world) {
        if (world == null && client()) org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.leaveWorld();
    }

    public void loadWorld(WorldClient world, String loadingMessage) {
        loadWorld(world);
    }

    public LoadingScreenRenderer loadingScreen = CLIENT ? new LoadingScreenRenderer(this) : null;

    /** Phantom: the model manager. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager modelManager;

    public static legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager mcc$get$modelManager(Minecraft m) {
        return legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager.mcc$instance();
    }

    /** Phantom: the partial tick frozen while the game is paused. */
    @Deprecated
    public float renderPartialTicksPaused;

    public static float mcc$get$renderPartialTicksPaused(Minecraft m) {
        return client() ? org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.pausedPartialTicks() : 0.0F;
    }

    /** Phantom: whether the window is full screen. */
    @Deprecated
    public boolean fullscreen;

    public static boolean mcc$get$fullscreen(Minecraft m) {
        return client() && org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.fullscreen();
    }

    public boolean isFullScreen() {
        return mcc$get$fullscreen(this);
    }

    public void toggleFullscreen() {
        if (client()) org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.toggleFullscreen();
    }

    public static int getGLMaximumTextureSize() {
        return org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.maxTextureSize();
    }

    /** Phantom: chunks drawn in many passes (always). */
    @Deprecated
    public boolean renderChunksMany;

    public static boolean mcc$get$renderChunksMany(Minecraft m) {
        return true;
    }

    // ------------------------------------------------------------------ input and scheduling internals (runtime list, client)

    /** 1.12 kept 10 MB to free when it ran out of memory; mods free it the same way before showing their own out-of-memory screen. */
    public static byte[] memoryReserve = new byte[0];

    /**
     * Tasks waiting for the client thread. Mods add to it directly (synchronizing on it); what they add runs on the client thread
     * through the modern executor, so the queue itself always looks empty.
     */
    public java.util.Queue<java.util.concurrent.FutureTask<?>> scheduledTasks = new java.util.AbstractQueue<>() {
        @Override
        public boolean offer(java.util.concurrent.FutureTask<?> task) {
            if (task == null) return false;
            addScheduledTask(task);
            return true;
        }

        @Override
        public java.util.concurrent.FutureTask<?> poll() {
            return null;
        }

        @Override
        public java.util.concurrent.FutureTask<?> peek() {
            return null;
        }

        @Override
        public java.util.Iterator<java.util.concurrent.FutureTask<?>> iterator() {
            return java.util.Collections.emptyIterator();
        }

        @Override
        public int size() {
            return 0;
        }
    };
    private final java.util.Queue<java.util.concurrent.FutureTask<?>> mcc$ownTasks = scheduledTasks;

    /** The queue a mod put in the place of the game's, else null (the game emptied it every frame). */
    public java.util.Queue<java.util.concurrent.FutureTask<?>> mcc$replacedTasks() {
        return scheduledTasks == mcc$ownTasks ? null : scheduledTasks;
    }

    private static java.lang.reflect.Method mcc$startAttack, mcc$continueAttack;
    private static java.lang.reflect.Field mcc$rightClickDelay;
    private static boolean mcc$inputReflected;

    private static synchronized void mcc$reflectInput() {
        if (mcc$inputReflected) return;
        mcc$inputReflected = true;
        Class<?> c = net.minecraft.client.Minecraft.class;
        try {
            mcc$startAttack = c.getDeclaredMethod("startAttack");
            mcc$startAttack.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            mcc$startAttack = null;
        }
        try {
            mcc$continueAttack = c.getDeclaredMethod("continueAttack", boolean.class);
            mcc$continueAttack.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            mcc$continueAttack = null;
        }
        try {
            mcc$rightClickDelay = c.getDeclaredField("rightClickDelay");
            mcc$rightClickDelay.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            mcc$rightClickDelay = null;
        }
    }

    /** A left click: attacks the entity or starts breaking the block under the crosshair (the modern client's attack). */
    public void clickMouse() {
        if (!client()) return;
        mcc$reflectInput();
        if (mcc$startAttack == null) return;
        try {
            mcc$startAttack.invoke(mc());
        } catch (ReflectiveOperationException e) {
            // no attack this time
        }
    }

    /** A right click of the player (the entity or block under the crosshair, else the held item), as the use key does it. */
    public void rightClickMouse() {
        mcc$press("startUseItem");
    }

    /** A middle click of the player: picks the block or entity under the crosshair, as the pick key does it. */
    public void middleClickMouse() {
        mcc$press("pickBlock");
    }

    private static void mcc$press(String modern) {
        if (!client() || ClientAccess.player() == null) return;
        try {
            var click = net.minecraft.client.Minecraft.class.getDeclaredMethod(modern);
            click.setAccessible(true);
            click.invoke(mc());
        } catch (java.lang.reflect.InvocationTargetException e) {
            // what a mod's handler throws reaches the caller, as from 1.12's own method
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            // no click this time
        }
    }

    /** Holding left click: keeps breaking the block under the crosshair ({@code leftClick} false stops it). */
    public void sendClickBlockToController(boolean leftClick) {
        if (!client()) return;
        mcc$reflectInput();
        if (mcc$continueAttack == null) return;
        try {
            mcc$continueAttack.invoke(mc(), leftClick);
        } catch (ReflectiveOperationException e) {
            // nothing this tick
        }
    }

    /** Phantom: ticks until the next left click may attack again (the modern client's miss time). */
    @Deprecated
    public int leftClickCounter;

    public static int mcc$get$leftClickCounter(Minecraft m) {
        if (!client()) return 0;
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getInt(net.minecraft.client.Minecraft.class, mc(), "missTime");
    }

    public static void mcc$set$leftClickCounter(Minecraft m, int value) {
        if (!client()) return;
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(net.minecraft.client.Minecraft.class, mc(), "missTime", value);
    }

    /** The debug overlays (chunk borders, path finding, ...); null on a dedicated server, as the other client singletons. */
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.debug.DebugRenderer debugRenderer =
            CLIENT ? new legacyconnector.v1_12_2.net.minecraft.client.renderer.debug.DebugRenderer() : null;

    /** Phantom: ticks until the next right click may use an item again (the modern client's delay). */
    @Deprecated
    public int rightClickDelayTimer;

    public static int mcc$get$rightClickDelayTimer(Minecraft m) {
        if (!client()) return 0;
        mcc$reflectInput();
        try {
            return mcc$rightClickDelay == null ? 0 : mcc$rightClickDelay.getInt(mc());
        } catch (ReflectiveOperationException e) {
            return 0;
        }
    }

    public static void mcc$set$rightClickDelayTimer(Minecraft m, int value) {
        if (!client()) return;
        mcc$reflectInput();
        try {
            if (mcc$rightClickDelay != null) mcc$rightClickDelay.setInt(mc(), value);
        } catch (ReflectiveOperationException e) {
            // unchanged
        }
    }

    // ---- gap batch: private fields mods read by reflection (kept together at the end)

    /** Phantom: redirected to {@link #mcc$get$currentServerData}. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerData currentServerData;
    /** Phantom: the time the frame started, in milliseconds ({@link #getSystemTime}). */
    @Deprecated
    public long systemTime;
    /** Read through {@link #mcc$get$debug}; declared so that a mod that writes it links, as for the other virtual fields. */
    public String debug;
    /** Phantom: whether an F3 combination was used while F3 was held (the debug overlay then stays closed on release). */
    @Deprecated
    public boolean actionKeyF3;

    public static legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerData mcc$get$currentServerData(Minecraft m) {
        return m.getCurrentServerData();
    }

    /** The frame rate limit in force: 30 on a screen outside a world (the title screen), else the option's. */
    public int getLimitFramerate() {
        return mcc$get$world(this) == null && mcc$get$currentScreen(this) != null ? 30 : GameSettings.mcc$get$limitFramerate(null);
    }

    /** {@code Minecraft.debug}: the frame rate text of the debug screen; mods read the number in front of it. The chunk updates are not counted. */
    public static String mcc$get$debug(Minecraft m) {
        return getDebugFPS() + " fps (0 chunk updates) T: " + net.minecraft.client.Minecraft.getInstance().options.framerateLimit().get();
    }

    public static long mcc$get$systemTime(Minecraft m) {
        return getSystemTime();
    }

    public static boolean mcc$get$actionKeyF3(Minecraft m) {
        return false;
    }

    public static void mcc$set$actionKeyF3(Minecraft m, boolean v) {
        // the game's keyboard handler tracks F3 combinations itself
    }

    /** Ctrl and pick block: the tile entity's data goes into the stack (placed again by {@code ItemBlock.setTileEntityNBT}); a skull keeps its owner only. */
    public legacyconnector.v1_12_2.net.minecraft.item.ItemStack storeTEInStack(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack,
            legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity te) {
        var data = te.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
        if (stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.SKULL && data.hasKey("Owner")) {
            stack.setTagInfo("SkullOwner", data.getCompoundTag("Owner"));
            return stack;
        }
        stack.setTagInfo("BlockEntityTag", data);
        var lore = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        lore.appendTag(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagString("(+NBT)"));
        var display = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        display.setTag("Lore", lore);
        stack.setTagInfo("display", display);
        return stack;
    }
}
