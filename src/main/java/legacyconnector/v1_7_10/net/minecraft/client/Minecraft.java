package legacyconnector.v1_7_10.net.minecraft.client;

import legacyconnector.v1_7_10.net.minecraft.client.entity.EntityClientPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.client.ClientGui;

/** {@code Minecraft.getMinecraft()} as a view over the modern client. Changing fields are phantoms with accessors. */
public class Minecraft {
    private static final Minecraft INSTANCE = new Minecraft();
    /**
     * The game's static instance under its own name: mods read it by field position (1.2.5's ModLoader.getMinecraftInstance took field
     * 1, and GuiAPI and AudioMod copied it), which {@code LegacyFieldOrder} answers by name.
     */
    @SuppressWarnings("unused")
    private static Minecraft theMinecraft = INSTANCE;

    @Deprecated
    public WorldClient theWorld;
    @Deprecated
    public EntityClientPlayerMP thePlayer;
    @Deprecated
    public GuiScreen currentScreen;
    @Deprecated
    public int displayWidth;
    /** Read through {@link #mcc$get$debug}; declared so that a mod that writes it links, as for the other virtual fields. */
    public String debug;
    @Deprecated
    public int displayHeight;
    /** Phantom: what the crosshair is on (block or entity), null when nothing. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition objectMouseOver;
    /** Phantom: the entity under the crosshair. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.entity.Entity pointedEntity;
    /** Phantom: true while playing with the mouse captured (key handlers check it: Thaumcraft's wand focus key). */
    @Deprecated
    public boolean inGameHasFocus;
    /** The version the launcher started (Ars Magica 2 reads it reflectively to pick its compendium update; null skipped them). */
    private final String launchedVersion = "1.7.10";
    /** 1.7.10's frames-per-second counter. */
    public static int debugFPS;
    public TextureManager renderEngine = TextureManager.INSTANCE;
    /** 1.4.7: mods read their sprite images through the selected texture pack. */
    public legacyconnector.v1_6_4.net.minecraft.client.texturepacks.TexturePackList texturePackList = new legacyconnector.v1_6_4.net.minecraft.client.texturepacks.TexturePackList();
    /** The frame timer (obfuscated name field_71428_T): its partial tick is set by the layer each frame. */
    public legacyconnector.v1_7_10.net.minecraft.util.Timer timer = legacyconnector.v1_7_10.net.minecraft.util.Timer.INSTANCE;
    /** The game directory (mods build paths from it). */
    public final java.io.File mcDataDir = mcc$gameDir();
    /** Forge 1.5.2 and 1.6.4 name of the game directory: a static field read by reflection (CodeChickenLib) and {@link #getMinecraftDir()}. */
    public static final java.io.File minecraftDir = mcc$gameDir();

    /** The working folder where no game was started (unit tests): this class must load there too, whatever ran first. */
    private static java.io.File mcc$gameDir() {
        java.nio.file.Path dir = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get();
        return (dir == null ? java.nio.file.Path.of("") : dir).toFile();
    }

    public static java.io.File getMinecraftDir() {
        return minecraftDir;
    }
    /** The game's own assets, past the player's resource packs (mods read vanilla resources from it). */
    public final legacyconnector.v1_7_10.net.minecraft.client.resources.DefaultResourcePack mcDefaultResourcePack =
            legacyconnector.v1_7_10.net.minecraft.client.resources.DefaultResourcePack.mcc$INSTANCE;
    /** The game's .mcmeta reader (mods read it reflectively to build resources of their own). */
    private final legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSerializer metadataSerializer_ =
            new legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSerializer();

    /** Environment facts of the machine and the game (no usage data is sent). */
    /** No usage statistics are collected or sent. */
    public boolean isSnooperEnabled() {
        return false;
    }

    public legacyconnector.v1_7_10.net.minecraft.profiler.PlayerUsageSnooper getPlayerUsageSnooper() {
        return legacyconnector.v1_7_10.net.minecraft.profiler.PlayerUsageSnooper.mcc$CLIENT;
    }

    /** Read reflectively by mods that add a resource pack; what they add is served to the game (see LegacyResourcePacks). */
    private java.util.List defaultResourcePacks = org.kylebeep.legacyconnector.v1_7_10.client.LegacyResourcePacks.DEFAULT_PACKS;
    /** The achievement popup (mods announce achievements they award themselves). */
    public final legacyconnector.v1_7_10.net.minecraft.client.gui.achievement.GuiAchievement guiAchievement =
            new legacyconnector.v1_7_10.net.minecraft.client.gui.achievement.GuiAchievement();
    public legacyconnector.v1_7_10.net.minecraft.client.gui.GuiIngame ingameGUI = new legacyconnector.v1_7_10.net.minecraftforge.client.GuiIngameForge();
    /** Mods replace it with their own subclass (by reflection, as it was a plain field). */
    public legacyconnector.v1_7_10.net.minecraft.client.multiplayer.PlayerControllerMP playerController = new legacyconnector.v1_7_10.net.minecraft.client.multiplayer.PlayerControllerMP();
    public legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal renderGlobal = new legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal();
    public FontRenderer fontRenderer = FontRenderer.INSTANCE;
    /** The enchanting table's alphabet; the game's own font until {@link FontRenderer#mcc$registerGameFont} (after preInit, as in startGame). */
    public FontRenderer standardGalacticFontRenderer = FontRenderer.INSTANCE;
    public final legacyconnector.v1_7_10.net.minecraft.profiler.Profiler mcProfiler = legacyconnector.v1_7_10.net.minecraft.profiler.Profiler.INSTANCE;
    public final legacyconnector.v1_7_10.net.minecraft.client.particle.EffectRenderer effectRenderer =
            new legacyconnector.v1_7_10.net.minecraft.client.particle.EffectRenderer(null, TextureManager.INSTANCE);

    private static legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager resources;

    /** The mods' resources (legacy mods read their own lang files, structures and models through this). */
    public legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager getResourceManager() {
        if (resources == null) resources = new org.kylebeep.legacyconnector.v1_7_10.client.LegacySprites.ModResources();
        return resources;
    }

    public legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer entityRenderer =
            new legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer();

    /** A public field in 1.5.2 and 1.6.4 (Liquid XP reads {@code mc.session.username} while loading), so it exists from the start. */
    public legacyconnector.v1_7_10.net.minecraft.util.Session session = legacyconnector.v1_7_10.net.minecraft.util.Session.mcc$current();

    public legacyconnector.v1_7_10.net.minecraft.util.Session getSession() {
        if (session == null) session = legacyconnector.v1_7_10.net.minecraft.util.Session.mcc$current();
        return session;
    }

    private legacyconnector.v1_7_10.net.minecraft.client.resources.LanguageManager languageManager;

    public legacyconnector.v1_7_10.net.minecraft.client.resources.LanguageManager getLanguageManager() {
        if (languageManager == null) languageManager = new legacyconnector.v1_7_10.net.minecraft.client.resources.LanguageManager();
        return languageManager;
    }

    /** Static in 1.7.10 (block renderers ask it while choosing smooth lighting): the modern smooth lighting option. */
    public static boolean isAmbientOcclusionEnabled() {
        return org.kylebeep.legacyconnector.core.client.OldOptions.ambientOcclusion() != 0; // the setting as mods see it: one that draws flat turns it off meanwhile
    }

    public legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap getTextureMapBlocks() {
        return org.kylebeep.legacyconnector.v1_7_10.Assets1710.blockAtlas();
    }

    /** Phantom: the main framebuffer (see {@link #getFramebuffer}). */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer framebufferMc;

    public static legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer mcc$get$framebufferMc(Minecraft m) {
        return m.getFramebuffer();
    }

    public static void mcc$set$framebufferMc(Minecraft m, legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer value) {
        legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer.mcc$replaceMain(value);
    }

    public legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer getFramebuffer() {
        return legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer.mcc$main();
    }

    public legacyconnector.v1_7_10.net.minecraft.client.resources.ResourcePackRepository getResourcePackRepository() {
        return legacyconnector.v1_7_10.net.minecraft.client.resources.ResourcePackRepository.INSTANCE;
    }

    /** 1.7.10 {@code clickMouse} (obf {@code al}, srg {@code func_147116_af}): a left click attacks or starts breaking the block under the crosshair. */
    public void clickMouse() {
        mcc$invokeInput("startAttack");
    }

    /** 1.7.10 {@code rightClickMouse} (obf {@code ak}, srg {@code func_147121_ag}): uses the held item / interacts. */
    public void rightClickMouse() {
        mcc$invokeInput("startUseItem");
    }

    /** 1.6.4 and older had one method for both buttons (0 left, 1 right); mods call it by reflection to click as long as a button is held. */
    public void clickMouse(int button) {
        if (button == 0) clickMouse();
        else if (button == 1) rightClickMouse();
    }

    /** 1.7.10 {@code func_147112_ai}: middle click picks the block. */
    public void middleClickMouse() {
        mcc$invokeInput("pickBlock");
    }

    /** 1.7.10 {@code sendClickBlockToController} (obf {@code a}, srg {@code func_147115_a}): holding left click keeps breaking the block. */
    public void sendClickBlockToController(boolean leftClick) {
        try {
            var m = net.minecraft.client.Minecraft.class.getDeclaredMethod("continueAttack", boolean.class);
            m.setAccessible(true);
            m.invoke(mc(), leftClick);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // nothing this tick
        }
    }

    private static void mcc$invokeInput(String modernName) {
        try {
            var m = net.minecraft.client.Minecraft.class.getDeclaredMethod(modernName);
            m.setAccessible(true);
            m.invoke(mc());
        } catch (ReflectiveOperationException | RuntimeException e) {
            // no click this time
        }
    }

    public static Minecraft getMinecraft() {
        return INSTANCE;
    }

    /** Whether this is the demo version of the game (it never is). */
    /** Resizes the window: the modern client does it itself, so a legacy call only needs to link. */
    public void resize(int width, int height) {
    }

    public boolean isDemo() {
        return false;
    }

    /** Switches between fullscreen and windowed. */
    public void toggleFullscreen() {
        mc().getWindow().toggleFullScreen();
    }

    /** A legacy mod reports a fatal error: the report goes to the log and the game stops (vanilla showed the crash screen and quit). */
    public void crashed(legacyconnector.v1_7_10.net.minecraft.crash.CrashReport report) {
        org.apache.logging.log4j.LogManager.getLogger("LegacyConnector/Client").fatal("A legacy mod crashed the game:\n{}",
                report == null ? "(no report)" : report.getCompleteReport());
        mc().stop();
    }

    /** Whether the game runs fullscreen. */
    public boolean isFullScreen() {
        return mc().getWindow().isFullscreen();
    }

    /**
     * Whether the caller is on the client's main (render) thread. Legacy mod loading (preInit..postInit) runs on a mod loading worker, where
     * 1.7.10 ran it on the Minecraft thread, and mods check that (Xaero's World Map's settings refuse "Wrong thread!" in postInit): true then too.
     */
    public boolean isCallingFromMinecraftThread() {
        return mc().isSameThread() || org.kylebeep.legacyconnector.core.LegacyLifecycle.isRegistrationOpen();
    }

    /** Whether the unicode font is forced on. */
    public boolean isUnicode() {
        return mc().options.forceUnicodeFont().get();
    }

    /** The same for a task without a result. */
    public com.google.common.util.concurrent.ListenableFuture addScheduledTask(Runnable task) {
        return addScheduledTask(java.util.concurrent.Executors.callable(task));
    }

    /** Runs the task on the client thread (now when already there); the future gives its result. */
    public com.google.common.util.concurrent.ListenableFuture addScheduledTask(java.util.concurrent.Callable task) {
        com.google.common.util.concurrent.SettableFuture future = com.google.common.util.concurrent.SettableFuture.create();
        Runnable run = () -> {
            try {
                future.set(task.call());
            } catch (Throwable t) {
                future.setException(t);
            }
        };
        if (mc().isSameThread()) run.run();
        else mc().execute(run);
        return future;
    }

    /**
     * 1.7.10's {@code scheduledTasks}: tasks waiting for the client thread. Mods add to it directly (by reflection, synchronizing on it); what they
     * add runs on the client thread through the modern executor, so the queue itself always looks empty (as 1.12.2's shim does).
     */
    public java.util.Queue<java.util.concurrent.FutureTask<?>> scheduledTasks = new java.util.AbstractQueue<>() {
        @Override
        public boolean offer(java.util.concurrent.FutureTask<?> task) {
            if (task == null) return false;
            if (mc().isSameThread()) task.run();
            else mc().execute(task);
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

    /** The queue a mod put in the place of the game's, else null (the game emptied it every tick). */
    public java.util.Queue<java.util.concurrent.FutureTask<?>> mcc$replacedTasks() {
        return scheduledTasks == mcc$ownTasks ? null : scheduledTasks;
    }

    private static net.minecraft.client.Minecraft mc() {
        return net.minecraft.client.Minecraft.getInstance();
    }

    public static WorldClient mcc$get$theWorld(Minecraft m) {
        var level = (net.minecraft.world.level.Level) (Object) mc().level; // not typed ClientLevel: the verifier would load it on a dedicated server
        return level == null ? null : (WorldClient) World.mcc$wrap(level);
    }

    public static EntityClientPlayerMP mcc$get$thePlayer(Minecraft m) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.CoremodClientSites.hideLocalPlayer) return null;
        var p = org.kylebeep.legacyconnector.v1_7_10.client.ClientPlayers.local();
        return p == null ? null : (EntityClientPlayerMP) EntityBridge.wrap(p);
    }

    public static GuiScreen mcc$get$currentScreen(Minecraft m) {
        // code of an NEI page: NEI's recipe window was the open screen (IC2's handlers take it from here)
        var page = org.kylebeep.legacyconnector.compat.nei.RecipeScreen.open();
        return page != null ? page : ClientGui.currentLegacyScreen();
    }

    /** Mods assign the field to show or close a screen without the open/close callbacks; showing it properly is the closest. */
    public static void mcc$set$currentScreen(Minecraft m, GuiScreen screen) {
        if (screen != mcc$get$currentScreen(m)) ClientGui.assigned(screen);
    }

    /** The entity the camera follows (the local player unless a mod/spectating changed it). */
    public static legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase mcc$get$renderViewEntity(Minecraft m) {
        var camera = mc().getCameraEntity();
        return camera == null ? null : (legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) EntityBridge.wrap(camera);
    }

    /**
     * Mods move the camera by setting it (Thermal Dynamics' duct transport). A camera entity the mod built itself without a world has no
     * modern entity: it gets a client-only stand-in that follows its position and rotation ({@code LegacyViewEntities}).
     */
    public static void mcc$set$renderViewEntity(Minecraft m, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
        net.minecraft.world.entity.Entity modern = entity == null ? null : entity.mcc$entity;
        if (modern == null && entity != null) modern = org.kylebeep.legacyconnector.v1_7_10.client.LegacyViewEntities.view(entity);
        // a stand-in is at the eyes itself
        org.kylebeep.legacyconnector.client.OldMobView.from1710(modern, entity != null && entity.mcc$entity == null ? 0.0F : org.kylebeep.legacyconnector.client.OldMobView.EYES_1710);
        mc().setCameraEntity(modern != null ? modern : org.kylebeep.legacyconnector.v1_7_10.client.ClientPlayers.local());
    }

    private static final legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings SETTINGS =
            new legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings();

    public static legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings mcc$get$gameSettings(Minecraft m) {
        return SETTINGS;
    }

    private static legacyconnector.v1_7_10.net.minecraft.util.MouseHelper MOUSE_HELPER = new legacyconnector.v1_7_10.net.minecraft.util.MouseHelper();

    public static legacyconnector.v1_7_10.net.minecraft.util.MouseHelper mcc$get$mouseHelper(Minecraft m) {
        return MOUSE_HELPER;
    }

    /** A mod's own helper: the game asks it for the player's turning. */
    public static void mcc$set$mouseHelper(Minecraft m, legacyconnector.v1_7_10.net.minecraft.util.MouseHelper helper) {
        MOUSE_HELPER = helper;
    }

    public static legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition mcc$get$objectMouseOver(Minecraft m) {
        return org.kylebeep.legacyconnector.v1_7_10.client.LegacyHits.of(mc().hitResult);
    }

    /** The old object for what the crosshair is on; {@code LegacyHits} keeps one for each result. */
    public static legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition mcc$hit(net.minecraft.world.phys.HitResult hit) {
        var at = hit.getLocation();
        var vec = legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(at.x, at.y, at.z);
        if (hit instanceof net.minecraft.world.phys.EntityHitResult e) {
            return new legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition(EntityBridge.wrap(e.getEntity()), vec);
        }
        var b = (net.minecraft.world.phys.BlockHitResult) hit;
        return new legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition(b.getBlockPos().getX(), b.getBlockPos().getY(), b.getBlockPos().getZ(),
                b.getDirection().get3DDataValue(), vec);
    }

    /** The original's search wrote its result here, and so does a mod's own one ({@code EntityRenderer.getMouseOver}). */
    public static void mcc$set$objectMouseOver(Minecraft m, legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition value) {
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyRendererOverrides.target(value);
    }

    public static void mcc$set$pointedEntity(Minecraft m, legacyconnector.v1_7_10.net.minecraft.entity.Entity value) {
        mc().crosshairPickEntity = value == null ? null : value.mcc$entity;
    }

    public static legacyconnector.v1_7_10.net.minecraft.entity.Entity mcc$get$pointedEntity(Minecraft m) {
        var e = mc().crosshairPickEntity;
        return e == null ? null : EntityBridge.wrap(e);
    }

    public static boolean mcc$get$inGameHasFocus(Minecraft m) {
        // a hidden test client never grabs the mouse (TestWindow): with no screen open it stands for the focused game a player has
        return mc().screen == null && (mc().mouseHandler.isMouseGrabbed()
                // a mod that freed the pointer itself (Mouse.setGrabbed) left the game focused
                || org.kylebeep.legacyconnector.core.client.ModCursorClient.CURSOR.freed() || org.kylebeep.legacyconnector.v1_7_10.client.TestWindow.hidden());
    }

    public static void mcc$set$inGameHasFocus(Minecraft m, boolean focus) {
        // the game owns the mouse grab; setIngameFocus/setIngameNotInFocus do the switching
    }

    /** Phantom: ticks until a held right click uses the item again (the modern client's delay; mods write it to hold or speed up the use). */
    @Deprecated
    public int rightClickDelayTimer;

    public static int mcc$get$rightClickDelayTimer(Minecraft m) {
        return org.kylebeep.legacyconnector.v1_7_10.client.RightClickDelay.get();
    }

    public static void mcc$set$rightClickDelayTimer(Minecraft m, int ticks) {
        org.kylebeep.legacyconnector.v1_7_10.client.RightClickDelay.set(ticks);
    }

    /**
     * {@code Minecraft.debug}: the frame rate text of the debug screen, "60 fps, 12 chunk updates"; mods read the number in front of it (a map that
     * draws less often at a low rate). The chunk updates are not counted.
     */
    public static String mcc$get$debug(Minecraft m) {
        return net.minecraft.client.Minecraft.getInstance().getFps() + " fps, 0 chunk updates";
    }

    /**
     * {@code Minecraft.refreshTexturePacksScheduled}: mods that add a resource pack at run time (Portal Gun's downloaded sound pack)
     * set it so the game reloads its resources at the end of the frame; reading it answers false (the reload is queued at once).
     */
    public static boolean mcc$get$refreshTexturePacksScheduled(Minecraft m) {
        return false;
    }

    public static void mcc$set$refreshTexturePacksScheduled(Minecraft m, boolean scheduled) {
        if (scheduled) m.scheduleResourcesRefresh();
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

    public legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler getSoundHandler() {
        return legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.INSTANCE;
    }

    /** Downloads players' skins and capes the 1.7.10 way (see {@link legacyconnector.v1_7_10.net.minecraft.client.resources.SkinManager}). */
    public legacyconnector.v1_7_10.net.minecraft.client.resources.SkinManager getSkinManager() {
        return legacyconnector.v1_7_10.net.minecraft.client.resources.SkinManager.mcc$instance();
    }

    /** The loading screen; mods replace it with their own (nothing draws it: the modern game has its own loading screens). */
    public legacyconnector.v1_7_10.net.minecraft.client.LoadingScreenRenderer loadingScreen = new legacyconnector.v1_7_10.net.minecraft.client.LoadingScreenRenderer(this);

    public com.mojang.authlib.minecraft.MinecraftSessionService getSessionService() {
        return mc().getMinecraftSessionService();
    }

    public legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient getNetHandler() {
        return mc().getConnection() == null ? null : legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient.INSTANCE;
    }

    /** Captures the mouse for the game (as closing a screen does). */
    public void setIngameFocus() {
        if (mc().screen == null) mc().mouseHandler.grabMouse();
    }

    public void setIngameNotInFocus() {
        mc().mouseHandler.releaseMouse();
    }

    public legacyconnector.v1_7_10.net.minecraft.server.integrated.IntegratedServer getIntegratedServer() {
        Object running = mc().getSingleplayerServer(); // the cast below: this class verifies without the game's client classes
        return (legacyconnector.v1_7_10.net.minecraft.server.integrated.IntegratedServer)
                legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.mcc$wrap((net.minecraft.server.MinecraftServer) running);
    }

    public boolean isIntegratedServerRunning() {
        return mc().hasSingleplayerServer() || org.kylebeep.legacyconnector.core.client.LeavingServer.integrated();
    }

    public void refreshResources() {
        org.kylebeep.legacyconnector.core.client.LegacyResourceRefresh.request();
    }

    /** Reloads the resource packs at the end of the tick (mods ask for it from anywhere; the reload itself runs on the render thread). */
    public void scheduleResourcesRefresh() {
        org.kylebeep.legacyconnector.core.client.LegacyResourceRefresh.request();
    }

    /** Whether the game runs on a 64-bit Java. */
    public boolean isJava64bit() {
        String arch = System.getProperty("sun.arch.data.model");
        if (arch == null) arch = System.getProperty("os.arch", "");
        return arch.contains("64");
    }

    /** True when the frame rate limit is below its maximum (the options slider's top end means "unlimited"). */
    public boolean isFramerateLimitBelowMax() {
        return mc().options.framerateLimit().get() < 260;
    }

    /** Opens the pause menu. */
    public void displayInGameMenu() {
        mc().execute(() -> mc().pauseGame(false));
    }

    /** The applet's shutdown: ends the game the way the exit button does. */
    public void shutdownMinecraftApplet() {
        mc().stop();
    }

    public void shutdown() {
        mc().stop();
    }

    public TextureManager getTextureManager() {
        return renderEngine;
    }

    public void displayGuiScreen(GuiScreen screen) {
        ClientGui.display(screen);
    }

    /** Phantom field: 1.6.4 and older; later {@link #isGamePaused()}. */
    @Deprecated
    public boolean isGamePaused;

    public static boolean mcc$get$isGamePaused(Minecraft e) {
        return mc().isPaused();
    }

    public static void mcc$set$isGamePaused(Minecraft e, boolean v) {
        // the game pauses by its screen
    }

    /** Phantom field: false once the game is closing. */
    @Deprecated
    public boolean running;

    public static boolean mcc$get$running(Minecraft e) {
        return mc().isRunning();
    }

    public static void mcc$set$running(Minecraft e, boolean v) {
        if (!v) mc().stop();
    }

    public static final boolean isRunningOnMac = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac");

    public boolean isSingleplayer() {
        return mc().isSingleplayer() || org.kylebeep.legacyconnector.core.client.LeavingServer.integrated();
    }

    public boolean isGamePaused() {
        return mc().isPaused();
    }

    public static boolean isGuiEnabled() {
        return !mc().options.hideGui;
    }

    public static boolean isFancyGraphicsEnabled() {
        return mc().options.graphicsMode().get() != net.minecraft.client.GraphicsStatus.FAST;
    }

    public static long getSystemTime() {
        return System.currentTimeMillis();
    }

    /** The background music ticker; mods replace it by reflection with their own (ticked by LegacyMusic). */
    public legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker mcMusicTicker = new legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker(this);

    /** Which music fits now: credits, the menu, the Nether, the End (with the dragon), creative flight or the game. */
    public legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker.MusicType getAmbientMusicType() {
        var mc = mc();
        if (mc.screen instanceof net.minecraft.client.gui.screens.WinScreen) return legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker.MusicType.CREDITS;
        if (mc.player == null || mc.level == null) return legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker.MusicType.MENU;
        var dim = mc.level.dimension();
        if (dim == net.minecraft.world.level.Level.NETHER) return legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker.MusicType.NETHER;
        if (dim == net.minecraft.world.level.Level.END) {
            return mc.gui.getBossOverlay().shouldPlayMusic() ? legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker.MusicType.END_BOSS
                    : legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker.MusicType.END;
        }
        var abilities = mc.player.getAbilities();
        return abilities.instabuild && abilities.mayfly ? legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker.MusicType.CREATIVE
                : legacyconnector.v1_7_10.net.minecraft.client.audio.MusicTicker.MusicType.GAME;
    }

    /**
     * Starts the integrated server on a saved world (FML's old-save prompt, main menu mods' "load world" buttons). A folder
     * without a world is created from the settings (a mod's own create-world screen); without settings the modern creation screen opens.
     */
    public void launchIntegratedServer(String folder, String worldName, legacyconnector.v1_7_10.net.minecraft.world.WorldSettings settings) {
        var mc = mc();
        if (org.kylebeep.legacyconnector.core.SavedWorlds.holdsWorld(mc.getLevelSource().getBaseDir(), folder)) {
            mc.createWorldOpenFlows().openWorld(folder, () -> mc.setScreen((net.minecraft.client.gui.screens.Screen) (Object) new net.minecraft.client.gui.screens.TitleScreen()));
        } else if (settings != null) {
            var type = settings.getTerrainType();
            var preset = type == legacyconnector.v1_7_10.net.minecraft.world.WorldType.FLAT ? net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT
                    : type == legacyconnector.v1_7_10.net.minecraft.world.WorldType.AMPLIFIED ? net.minecraft.world.level.levelgen.presets.WorldPresets.AMPLIFIED
                    : type == legacyconnector.v1_7_10.net.minecraft.world.WorldType.LARGE_BIOMES ? net.minecraft.world.level.levelgen.presets.WorldPresets.LARGE_BIOMES
                    : type == null || type.mcc$owner == null ? net.minecraft.world.level.levelgen.presets.WorldPresets.NORMAL
                    : net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.WORLD_PRESET, type.mcc$presetId());
            org.kylebeep.legacyconnector.v1_12_2.bridge.GeneratorOptions1122.forNextWorld(folder,
                    type == null ? "default" : type.getWorldTypeName(), settings.func_82749_j());
            org.kylebeep.legacyconnector.core.client.LegacyWorldCreation.create(folder, worldName, settings.getGameType().getName(), settings.getHardcoreEnabled(),
                    settings.areCommandsAllowed(), settings.getSeed(), settings.isMapFeaturesEnabled(), settings.isBonusChestEnabled(), preset,
                    type == legacyconnector.v1_7_10.net.minecraft.world.WorldType.FLAT
                            ? org.kylebeep.legacyconnector.v1_7_10.bridge.FlatPresets1710.world(settings.func_82749_j()) : null);
        } else {
            net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, mc.screen);
        }
    }

    private legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveFormat saveLoader;

    /** The saves folder (1.7.10's AnvilSaveConverter); worlds are addressed by folder name. */
    public legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveFormat getSaveLoader() {
        if (saveLoader == null) saveLoader = new legacyconnector.v1_7_10.net.minecraft.world.storage.SaveFormatOld(new java.io.File(mcDataDir, "saves"));
        return saveLoader;
    }

    private legacyconnector.v1_7_10.net.minecraft.client.multiplayer.ServerData serverData;
    private net.minecraft.client.multiplayer.ServerData serverDataSource;
    /** The server a mod named before it connects itself; once the game is on a server, that one counts. */
    private legacyconnector.v1_7_10.net.minecraft.client.multiplayer.ServerData serverChosen;

    public void setServerData(legacyconnector.v1_7_10.net.minecraft.client.multiplayer.ServerData data) {
        serverChosen = data;
    }

    private String serverName;
    private int serverPort;

    /** The server to join when the game starts (its start is over when mods run: kept, as it was then). */
    public void setServer(String name, int port) {
        serverName = name;
        serverPort = port;
    }

    /** Ends the world this game hosts, if there is one. */
    public static void stopIntegratedServer() {
        var server = getMinecraft().getIntegratedServer();
        if (server != null) server.initiateShutdown();
    }

    /** A piece of a 256x256 texture, one pixel for one. */
    public void scaledTessellator(int x, int y, int u, int v, int width, int height) {
        float f = 0.00390625F;
        var tessellator = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
        tessellator.startDrawingQuads();
        tessellator.addVertexWithUV(x, y + height, 0.0D, u * f, (v + height) * f);
        tessellator.addVertexWithUV(x + width, y + height, 0.0D, (u + width) * f, (v + height) * f);
        tessellator.addVertexWithUV(x + width, y, 0.0D, (u + width) * f, v * f);
        tessellator.addVertexWithUV(x, y, 0.0D, u * f, v * f);
        tessellator.draw();
    }

    /** The multiplayer server the client is connected to (null in single player), as a legacy server entry. */
    public legacyconnector.v1_7_10.net.minecraft.client.multiplayer.ServerData getCurrentServerData() {
        var modern = mc().getCurrentServer();
        if (modern == null) return mc().level == null ? serverChosen : null;
        if (modern != serverDataSource || serverData == null) {
            serverDataSource = modern;
            serverData = new legacyconnector.v1_7_10.net.minecraft.client.multiplayer.ServerData(modern.name, modern.ip);
        }
        serverData.serverMOTD = modern.motd == null ? null : modern.motd.getString();
        serverData.pingToServer = modern.ping;
        serverData.populationInfo = modern.status == null ? null : modern.status.getString();
        return serverData;
    }

    public java.net.Proxy getProxy() {
        return mc().getProxy();
    }

    /** The largest texture side the graphics driver takes (1.7.10 probed it with proxy textures). */
    public static int getGLMaximumTextureSize() {
        return com.mojang.blaze3d.systems.RenderSystem.maxSupportedTextureSize();
    }

    /** Twitch broadcasting is gone: the stream is always the inactive null stream. */
    public legacyconnector.v1_7_10.net.minecraft.client.stream.IStream getTwitchStream() {
        return legacyconnector.v1_7_10.net.minecraft.client.stream.NullStream.INSTANCE;
    }

    /** 1.7.10 checked the global keys (F1, F2 screenshot, F3, F11) after a screen took a key; the modern game handles them itself. */
    public void dispatchKeypresses() {
    }

    /** Re-applies the window size to the game (after a mod changed the display mode). */
    public void resetSize() {
        mc().resizeDisplay();
    }

    /** {@code loadWorld(null)} leaves the world (back to the title screen); a client world cannot be swapped in. */
    public void loadWorld(WorldClient world) {
        if (world != null) return;
        var mc = mc();
        org.apache.logging.log4j.LogManager.getLogger("LegacyConnector/Client").warn("A legacy mod left the world (loadWorld(null)), called from", new Throwable());
        var left = mc.level;
        org.kylebeep.legacyconnector.client.RendererReload.outsideDraw(() -> {
            if (mc.level != left) return; // left meanwhile
            if (left != null) left.disconnect();
            mc.disconnect((net.minecraft.client.gui.screens.Screen) (Object) new net.minecraft.client.gui.screens.TitleScreen()); // as in getIntegratedServer
        });
    }

    public void loadWorld(WorldClient world, String loadingMessage) {
        loadWorld(world);
    }

    // Members125 round 2: the lines of the F3 screen, which 1.2.5 mods read from the game (client only; empty without a world)

    /** 1.2.5 {@code debugInfoRenders()}: the chunk statistics line ("C: 12/200. F: 0, ..."). */
    public String debugInfoRenders() {
        var renderer = mc().levelRenderer;
        return renderer == null ? "" : renderer.getSectionStatistics();
    }

    /** The entity statistics line of the renderer, in 1.7.10's form ("E: 5/20. B: 0, I: 15"): information panels cut their numbers out of it. */
    public String getEntityDebug() {
        var renderer = mc().levelRenderer;
        return renderer == null ? "" : mcc$entityLine(renderer.getEntityStatistics());
    }

    private static final java.util.regex.Pattern MODERN_ENTITY_LINE = java.util.regex.Pattern.compile("E: (\\d+)/(\\d+), B: (\\d+)");

    /** "E: rendered/total. B: hidden, I: the rest" from the modern "E: rendered/total, B: hidden, SD: distance". */
    static String mcc$entityLine(String modern) {
        var m = MODERN_ENTITY_LINE.matcher(modern);
        if (!m.lookingAt()) return modern;
        int rendered = Integer.parseInt(m.group(1)), total = Integer.parseInt(m.group(2)), hidden = Integer.parseInt(m.group(3));
        return "E: " + rendered + "/" + total + ". B: " + hidden + ", I: " + (total - hidden - rendered);
    }

    /** 1.2.5 {@code debugInfoEntities()}: "P: particles. T: entities of the world". */
    public String debugInfoEntities() {
        var level = mc().level;
        return "P: " + mc().particleEngine.countParticles() + ". T: " + (level == null ? 0 : level.getEntityCount());
    }

    /** 1.2.5 {@code getWorldProviderName()}: the chunk provider's statistics string ("MultiplayerChunkCache: 25"). */
    public String getWorldProviderName() {
        var level = mc().level;
        return level == null ? "" : level.gatherChunkSourceStats();
    }

    /** True while the F3 screen is shown (static, like {@code isGuiEnabled} and the other screen switches of 1.2.5's Minecraft). */
    public static boolean isDebugInfoEnabled() {
        return org.kylebeep.legacyconnector.core.client.DebugScreen.shown();
    }

    // Members125 batch 3

    /** 1.2.5's static version string ({@code Minecraft.C()}; the loader names it by its intermediary id). */
    public static String mcc125$m_5378799() {
        return "1.2.5";
    }

    /** Phantom: the ticks a click into the air blocks the next one. */
    /** Phantom field of 1.2.5 and older: the client's ticks since the game started. */
    @Deprecated
    public int ticksRan;

    public static int mcc$get$ticksRan(Minecraft m) {
        return mc() == null ? 0 : mc().gui.getGuiTicks();
    }

    @Deprecated
    public int leftClickCounter;

    public static int mcc$get$leftClickCounter(Minecraft e) {
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getInt(net.minecraft.client.Minecraft.class, mc(), "missTime");
    }

    public static void mcc$set$leftClickCounter(Minecraft e, int v) {
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(net.minecraft.client.Minecraft.class, mc(), "missTime", v);
    }

    /** Phantom: {@link #getIntegratedServer}. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.server.integrated.IntegratedServer theIntegratedServer;

    public static legacyconnector.v1_7_10.net.minecraft.server.integrated.IntegratedServer mcc$get$theIntegratedServer(Minecraft e) {
        return e.getIntegratedServer();
    }

    private static final org.apache.logging.log4j.Logger logger = org.apache.logging.log4j.LogManager.getLogger();

    /** Memory 1.7.10 held back to free when it ran out; the game keeps its own, mods only drop this one. */
    public static byte[] memoryReserve = new byte[0];
}
