package org.kylebeep.legacyconnector.v1_12_2.client;

import net.minecraft.client.Minecraft;

/**
 * The parts of the 1.12.2 {@code Minecraft} shim that talk to the modern client. Kept out of the shim class: client-only mods call
 * {@code Minecraft.getMinecraft()} on dedicated servers too, and verifying code that hands client classes around would load them.
 */
public final class Minecraft1122 {
    private Minecraft1122() {}

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult objectMouseOver() {
        return hit(mc().hitResult);
    }

    private static final org.kylebeep.legacyconnector.core.client.LastHit<legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult> HIT = new org.kylebeep.legacyconnector.core.client.LastHit<>();

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(HIT::clear);
    }

    /** The one 1.12.2 object for a result of the game's. */
    static legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult hit(net.minecraft.world.phys.HitResult hit) {
        return HIT.of(hit, Minecraft1122::made, legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult::mcc$of);
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult made(net.minecraft.world.phys.HitResult hit) {
        var viewer = mc() == null ? null : mc().getCameraEntity();
        var own = viewer == null ? null : own(mc().level, hit, viewer.getEyePosition(mc().getTimer().getGameTimeDeltaPartialTick(true)));
        return own != null ? own : legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.mcc$of(hit);
    }

    /** The object the mod's block made itself, when there is more in it than the game's result has. */
    static legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult own(net.minecraft.world.level.Level level, net.minecraft.world.phys.HitResult hit,
            net.minecraft.world.phys.Vec3 eye) {
        return level != null && hit instanceof net.minecraft.world.phys.BlockHitResult at
                && level.getBlockState(at.getBlockPos()).getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockHostBase block && block.mcc$core() != null
                ? block.mcc$core().ownHit(level, at, eye) : null;
    }

    public static void setObjectMouseOver(legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult result) {
        mc().hitResult = result == null ? null : result.mcc$modern();
    }

    public static Thread gameThread() {
        var mc = mc();
        Thread thread = mc == null ? null : (Thread) Fields1122.get(Minecraft.class, mc, "gameThread");
        return thread == null ? Thread.currentThread() : thread;
    }

    public static boolean connected() {
        return mc().getConnection() != null;
    }

    public static boolean integratedServerRunning() {
        return mc().hasSingleplayerServer();
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.Session session() {
        var user = mc().getUser();
        String id = user.getProfileId() == null ? "" : com.mojang.util.UndashedUuid.toString(user.getProfileId());
        return new legacyconnector.v1_12_2.net.minecraft.util.Session(user.getName(), id, user.getAccessToken(),
                user.getType() == null ? "legacy" : user.getType().getName());
    }

    private static net.minecraft.client.multiplayer.ServerData serverSource;
    private static legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerData serverData;

    /** The server played on (null in single player), one legacy entry per game entry, refreshed on each call. */
    public static synchronized legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerData currentServerData() {
        var modern = mc().getCurrentServer();
        if (modern == null) return null;
        if (modern != serverSource || serverData == null) {
            serverSource = modern;
            serverData = legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerData.mcc$of(modern);
        } else {
            serverData.mcc$update(modern);
        }
        return serverData;
    }

    public static void refreshResources() {
        org.kylebeep.legacyconnector.core.client.LegacyResourceRefresh.request(() -> {
            if (legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getResourceManager()
                    instanceof legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager manager) manager.mcc$asked();
        });
    }

    public static void resize() {
        mc().resizeDisplay();
    }

    /**
     * Stops the single player server and waits until its thread has ended, so its world folder is complete and free. The wait has an end (a minute): a server
     * that hangs must not hang the window with it. Called on the server's own thread it only asks, since that thread cannot wait for itself.
     */
    public static void stopIntegratedServer() {
        var server = mc().getSingleplayerServer();
        if (server == null) return;
        server.halt(false);
        if (server.isSameThread()) return;
        long end = System.nanoTime() + java.util.concurrent.TimeUnit.MINUTES.toNanos(1);
        while (!server.isShutdown() && System.nanoTime() < end) {
            try {
                Thread.sleep(10L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** Crashes the game with the report, as 1.12 did on its next frame. */
    public static void crash(legacyconnector.v1_12_2.net.minecraft.crash.CrashReport report) {
        Throwable cause = report.getCrashCause() == null ? new RuntimeException(report.getDescription()) : report.getCrashCause();
        mc().delayCrash(net.minecraft.CrashReport.forThrowable(cause, report.getDescription()));
    }

    /** Which music fits now: credits, what the world's provider names, the Nether, the End (with the dragon), creative flight, the game or the menu. */
    public static legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType ambientMusicType() {
        var mc = mc();
        if (mc.screen instanceof net.minecraft.client.gui.screens.WinScreen) return legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType.CREDITS;
        if (mc.player == null || mc.level == null) return legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType.MENU;
        var provider = provider(mc.level);
        var own = provider == null ? null : provider.getMusicType();
        if (own != null) return own;
        if (provider instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldProviderHell) return legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType.NETHER;
        if (provider instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldProviderEnd) {
            return mc.gui.getBossOverlay().shouldPlayMusic() ? legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType.END_BOSS
                    : legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType.END;
        }
        var abilities = mc.player.getAbilities();
        return abilities.instabuild && abilities.mayfly ? legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType.CREATIVE
                : legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType.GAME;
    }

    private static legacyconnector.v1_12_2.net.minecraft.world.WorldProvider provider(net.minecraft.world.level.Level level) {
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        return world == null ? null : legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$provider(world);
    }

    /** Whether the player is in no world or in one whose provider is the game's (a modern dimension has such a one too). */
    public static boolean inGamesDimension() {
        var level = mc().level;
        var provider = level == null ? null : provider(level);
        return provider == null || provider.getClass().getName().startsWith("legacyconnector.");
    }

    /**
     * The music of a mod's dimension for the game's music manager: the type its provider names, or the Nether's or End's when it extends those providers. Null
     * in the game's own dimensions and where 1.12.2 played the plain game music (the game picks by biome there).
     */
    public static net.minecraft.sounds.Music providerMusic() {
        var mc = mc();
        if (mc.screen instanceof net.minecraft.client.gui.screens.WinScreen || mc.player == null || mc.level == null) return null;
        return providerMusic(provider(mc.level), ambientMusicType());
    }

    static net.minecraft.sounds.Music providerMusic(legacyconnector.v1_12_2.net.minecraft.world.WorldProvider provider,
            legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType type) {
        if (provider == null || type == null || type.getMusicLocation() == null) return null;
        boolean vanillaProvider = provider.getClass().getName().startsWith("legacyconnector.");
        if (vanillaProvider || type == legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType.GAME
                || type == legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker.MusicType.CREATIVE) return null;
        var event = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(type.getMusicLocation().mcc$event());
        return new net.minecraft.sounds.Music(event, type.getMinDelay(), type.getMaxDelay(), true);
    }

    /**
     * Opens a saved world by folder name. A folder without a world is created from the settings (a mod's own create-world screen); without
     * settings the world creation screen opens.
     */
    public static void launchIntegratedServer(String folder, String name, legacyconnector.v1_12_2.net.minecraft.world.WorldSettings settings) {
        var mc = mc();
        if (org.kylebeep.legacyconnector.core.SavedWorlds.holdsWorld(mc.getLevelSource().getBaseDir(), folder)) {
            mc.createWorldOpenFlows().openWorld(folder, () -> mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen()));
        } else if (settings != null) {
            createWorld(folder, name, settings);
        } else {
            net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, mc.screen);
        }
    }

    private static void createWorld(String folder, String name, legacyconnector.v1_12_2.net.minecraft.world.WorldSettings settings) {
        var type = settings.getTerrainType();
        var preset = type == legacyconnector.v1_12_2.net.minecraft.world.WorldType.FLAT ? net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT
                : type == legacyconnector.v1_12_2.net.minecraft.world.WorldType.AMPLIFIED ? net.minecraft.world.level.levelgen.presets.WorldPresets.AMPLIFIED
                : type == legacyconnector.v1_12_2.net.minecraft.world.WorldType.LARGE_BIOMES ? net.minecraft.world.level.levelgen.presets.WorldPresets.LARGE_BIOMES
                : type == null || type.mcc$owner == null ? net.minecraft.world.level.levelgen.presets.WorldPresets.NORMAL
                : net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.WORLD_PRESET, type.mcc$presetId());
        org.kylebeep.legacyconnector.v1_12_2.bridge.GeneratorOptions1122.forNextWorld(folder,
                type == null ? "default" : type.getName(), settings.getGeneratorOptions());
        org.kylebeep.legacyconnector.core.client.LegacyWorldCreation.create(folder, name, settings.getGameType().getName(), settings.getHardcoreEnabled(),
                settings.areCommandsAllowed(), settings.getSeed(), settings.isMapFeaturesEnabled(), settings.isBonusChestEnabled(), preset,
                type == legacyconnector.v1_12_2.net.minecraft.world.WorldType.FLAT
                        ? org.kylebeep.legacyconnector.v1_12_2.bridge.FlatWorld1122.settings(settings.getGeneratorOptions()) : null);
    }

    public static float tickLength() {
        return mc().getTimer().getGameTimeDeltaTicks();
    }

    public static float pausedPartialTicks() {
        return mc().getTimer().getGameTimeDeltaPartialTick(false);
    }

    public static boolean isDemo() {
        return mc().isDemo();
    }

    /** One client tick, on the client thread (Minecraft.runTick). */
    public static void runTick() {
        var mc = mc();
        if (mc.isSameThread()) mc.tick();
        else mc.execute(mc::tick);
    }

    private static long lastFrameNanos;

    /** Records the frame's time into the legacy frame timer (called after every frame). */
    public static void recordFrame() {
        long now = System.nanoTime();
        if (lastFrameNanos != 0L) legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().frameTimer.addFrame(now - lastFrameNanos);
        lastFrameNanos = now;
    }

    /** Leaving the world ({@code loadWorld(null)}): back to the title screen. A client world cannot be swapped in. */
    public static void leaveWorld() {
        var mc = mc();
        var left = mc.level;
        org.kylebeep.legacyconnector.client.RendererReload.outsideDraw(() -> {
            if (mc.level != left) return; // left meanwhile
            if (left != null) left.disconnect();
            mc.disconnect(new net.minecraft.client.gui.screens.TitleScreen());
        });
    }

    public static boolean fullscreen() {
        return mc().getWindow().isFullscreen();
    }

    public static void toggleFullscreen() {
        var mc = mc();
        mc.getWindow().toggleFullScreen();
        mc.options.fullscreen().set(mc.getWindow().isFullscreen());
    }

    public static int maxTextureSize() {
        return com.mojang.blaze3d.systems.RenderSystem.maxSupportedTextureSize();
    }

    public static String versionType() {
        return mc().getVersionType();
    }

    /** {@link #connect(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen, net.minecraft.client.multiplayer.resolver.ServerAddress, String, legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerData)} to an address as it was typed. */
    public static void connect(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen parent, String typed,
            legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerData server) {
        connect(parent, net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(typed == null ? "" : typed), typed, server);
    }

    /** Connects to a server with the game's connecting screen (GuiConnecting); a failed connection returns to the parent screen. */
    public static void connect(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen parent, net.minecraft.client.multiplayer.resolver.ServerAddress address,
            String host, legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerData server) {
        var mc = mc();
        net.minecraft.client.gui.screens.Screen back = parent == null ? new net.minecraft.client.gui.screens.TitleScreen() : ClientGui1122.host(parent);
        var data = server != null ? server.mcc$modern() : new net.minecraft.client.multiplayer.ServerData(host, host,
                net.minecraft.client.multiplayer.ServerData.Type.OTHER);
        mc.execute(() -> net.minecraft.client.gui.screens.ConnectScreen.startConnecting(back, mc, address, data, false, null));
    }

    public static java.io.File resourcePackDir() {
        return mc().getResourcePackDirectory().toFile();
    }
}
