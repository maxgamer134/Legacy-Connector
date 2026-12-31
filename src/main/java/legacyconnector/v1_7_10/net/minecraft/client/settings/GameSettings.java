package legacyconnector.v1_7_10.net.minecraft.client.settings;

/**
 * 1.7.10's options. Values are the vanilla defaults; mods read a few (mipmaps, graphics, language). The shim does not
 * write to the modern options.
 */
public class GameSettings {
    public GameSettings() {}

    /** Options of a mod's own: they are the game's, live from the modern options, so the file is not read. */
    public GameSettings(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc, java.io.File directory) {}

    /** Phantom: the mipmap levels of the option; the textures follow with their next reload, as then. */
    @Deprecated
    public int mipmapLevels;

    public static int mcc$get$mipmapLevels(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Count.MIPMAPS, 4);
    }

    public static void mcc$set$mipmapLevels(GameSettings s, int v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Count.MIPMAPS, v);
    }

    public int anisotropicFiltering = 1;
    /** Phantom: whether the graphics are fancy, see {@link #mcc$get$fancyGraphics}. */
    @Deprecated
    public boolean fancyGraphics;

    private static final org.kylebeep.legacyconnector.v1_7_10.client.WrittenOption<Boolean> mcc$fancy = new org.kylebeep.legacyconnector.v1_7_10.client.WrittenOption<>();

    private static boolean mcc$modernFancy() {
        if (net.neoforged.fml.loading.FMLEnvironment.dist == null || !net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return true;
        try {
            return modern().graphicsMode().get() != net.minecraft.client.GraphicsStatus.FAST;
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    /** The player's graphics option (Fabulous is fancy), or what a mod wrote since the player last changed it. */
    public static boolean mcc$get$fancyGraphics(GameSettings s) {
        return mcc$fancy.read(mcc$modernFancy());
    }

    /**
     * Legacy code reads the value back; the player's option stays. In 1.7.10 the write was the option itself: a renderer that sets it to true and never
     * puts it back (Blood Magic's calcinator) left the whole game on fancy, which here would undo a Fast the player chose for the modern game.
     */
    public static void mcc$set$fancyGraphics(GameSettings s, boolean v) {
        mcc$fancy.write(v, mcc$modernFancy());
    }
    /** Phantom: smooth lighting: 0 off, 1 minimum, 2 maximum. The modern option is on, which reads as 2, or off. */
    @Deprecated
    public int ambientOcclusion;

    public static int mcc$get$ambientOcclusion(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.ambientOcclusion();
    }

    public static void mcc$set$ambientOcclusion(GameSettings s, int v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.ambientOcclusion(v);
    }

    /**
     * Phantom: the render distance in chunks, live from the modern options (it was a snapshot taken around a few hooks, so a mod reading it
     * elsewhere saw a stale value, 8 before any hook ran). Writes go to the modern options, see {@link #mcc$set$renderDistanceChunks}.
     */
    @Deprecated
    public int renderDistanceChunks;

    /** Phantom: the current world's difficulty, see {@link #mcc$get$difficulty}. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty difficulty;

    /** The difficulty is the world's now, not an option: the one of the world the player is in, normal outside a world. */
    public static legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty mcc$get$difficulty(GameSettings s) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist == null || !net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty.NORMAL;
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc == null || mc.level == null ? legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty.NORMAL
                : legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty.mcc$of(mc.level.getDifficulty());
    }

    /** Changes the world's difficulty in single player; on a server the server decides. */
    public static void mcc$set$difficulty(GameSettings s, legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty d) {
        if (d == null || net.neoforged.fml.loading.FMLEnvironment.dist == null || !net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        var server = mc == null ? null : mc.getSingleplayerServer();
        if (server != null) server.execute(() -> server.setDifficulty(net.minecraft.world.Difficulty.byId(d.getDifficultyId()), false));
    }

    /** 1.7.10's largest render distance: the game crashed above it without OptiFine, so mods lowered the option to it. */
    static final int LEGACY_MAX_RENDER_DISTANCE = 16;

    public static int mcc$get$renderDistanceChunks(GameSettings s) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return 8;
        try {
            return mcc$legacyDistance(modern().renderDistance().get(), modern().getEffectiveRenderDistance());
        } catch (RuntimeException | LinkageError e) {
            return 8;
        }
    }

    public static void mcc$set$renderDistanceChunks(GameSettings s, int chunks) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        try {
            setRenderDistance(modern().renderDistance(), chunks);
        } catch (RuntimeException | LinkageError ignored) {
        }
    }

    /**
     * A legacy write of the render distance. Lowering it to 1.7.10's maximum from above is that game's crash guard (a mod
     * checks the option and lowers it to 16; 1.6.4's "far" is 16 too), and the modern game draws farther without crashing, so the
     * player's larger setting stays. Any other value is set, within the modern slider's range.
     */
    static void setRenderDistance(net.minecraft.client.OptionInstance<Integer> option, int chunks) {
        if (keepsLargerDistance(option.get(), chunks)) {
            mcc$guarded.write(chunks, option.get());
            return;
        }
        option.set(Math.max(2, Math.min(32, chunks)));
        mcc$guarded.write(option.get(), option.get());
    }

    private static final org.kylebeep.legacyconnector.v1_7_10.client.WrittenOption<Integer> mcc$guarded = new org.kylebeep.legacyconnector.v1_7_10.client.WrittenOption<>();

    /**
     * The distance legacy code reads: after its crash guard the 16 it wrote, until the player changes the option. A guard that found the larger
     * distance again ran on every tick, with the options saved and a log line each time (LOTR).
     */
    static int mcc$legacyDistance(int option, int effective) {
        int seen = mcc$guarded.read(option);
        return seen == option ? effective : Math.min(seen, effective);
    }

    /** Whether a legacy write of {@code chunks} is 1.7.10's crash guard on a {@code current} distance the modern game can draw. */
    static boolean keepsLargerDistance(int current, int chunks) {
        return chunks == LEGACY_MAX_RENDER_DISTANCE && current > LEGACY_MAX_RENDER_DISTANCE;
    }
    /** Phantom: how many particles: 0 all, 1 fewer, 2 least, as the modern option counts. Mods read it to make fewer of their own. */
    @Deprecated
    public int particleSetting;

    public static int mcc$get$particleSetting(GameSettings s) {
        return org.kylebeep.legacyconnector.core.LegacyConfig.perfParticleSetting() ? org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Count.PARTICLES, 0) : 0;
    }

    public static void mcc$set$particleSetting(GameSettings s, int v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Count.PARTICLES, v);
    }

    /** Phantom: the brightness, 0 to 1 for the player and anything for a mod: 100 sees in the dark, see OldOptions. */
    @Deprecated
    public float gammaSetting;

    public static float mcc$get$gammaSetting(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.gamma();
    }

    public static void mcc$set$gammaSetting(GameSettings s, float v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.gamma(v);
    }

    /** Phantom: 1.7.10 third-person camera mode (0 first-person, 1 third-person back, 2 third-person front). */
    @Deprecated
    public int thirdPersonView;

    public static int mcc$get$thirdPersonView(GameSettings s) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return 0;
        try {
            return Client.thirdPersonView();
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    public static void mcc$set$thirdPersonView(GameSettings s, int v) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        try {
            Client.setThirdPersonView(v);
        } catch (RuntimeException | LinkageError ignored) {
        }
    }

    /** Client-only camera access in its own class so a dedicated server never loads {@code CameraType} while verifying {@link GameSettings}. */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static final class Client {
        static int thirdPersonView() {
            return switch (modern().getCameraType()) {
                case FIRST_PERSON -> 0;
                case THIRD_PERSON_BACK -> 1;
                case THIRD_PERSON_FRONT -> 2;
            };
        }

        static void setThirdPersonView(int v) {
            var type = switch (Math.floorMod(v, 3)) {
                case 1 -> net.minecraft.client.CameraType.THIRD_PERSON_BACK;
                case 2 -> net.minecraft.client.CameraType.THIRD_PERSON_FRONT;
                default -> net.minecraft.client.CameraType.FIRST_PERSON;
            };
            modern().setCameraType(type);
        }
    }

    /** Phantom: mouse sensitivity (0.0-1.0, default 0.5). */
    @Deprecated
    public float mouseSensitivity;

    public static float mcc$get$mouseSensitivity(GameSettings s) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return 0.5F;
        try {
            return modern().sensitivity().get().floatValue();
        } catch (RuntimeException | LinkageError e) {
            return 0.5F;
        }
    }

    public static void mcc$set$mouseSensitivity(GameSettings s, float v) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        try {
            modern().sensitivity().set((double) v);
        } catch (RuntimeException | LinkageError ignored) {
        }
    }

    /** Phantom: whether Y-axis mouse look is inverted. */
    @Deprecated
    public boolean invertMouse;

    public static boolean mcc$get$invertMouse(GameSettings s) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return false;
        try {
            return modern().invertYMouse().get();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void mcc$set$invertMouse(GameSettings s, boolean v) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        try {
            modern().invertYMouse().set(v);
        } catch (RuntimeException | LinkageError ignored) {
        }
    }
    /** Phantom: the F1 switch. */
    @Deprecated
    public boolean hideGUI;

    public static boolean mcc$get$hideGUI(GameSettings s) {
        return net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && modern() != null && modern().hideGui;
    }

    public static void mcc$set$hideGUI(GameSettings s, boolean v) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && modern() != null) modern().hideGui = v;
    }

    /** Phantom: the cinematic camera switch (F8; scopes and vehicles turn it on). */
    @Deprecated
    public boolean smoothCamera;

    public static boolean mcc$get$smoothCamera(GameSettings s) {
        return net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && modern() != null && modern().smoothCamera;
    }

    public static void mcc$set$smoothCamera(GameSettings s, boolean v) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && modern() != null) modern().smoothCamera = v;
    }

    /** Phantom: whether the F3 overlay is on. */
    @Deprecated
    public boolean showDebugInfo;

    public static boolean mcc$get$showDebugInfo(GameSettings s) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return false;
        return org.kylebeep.legacyconnector.core.client.DebugScreen.shown();
    }

    public static void mcc$set$showDebugInfo(GameSettings s, boolean v) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        org.kylebeep.legacyconnector.core.client.DebugScreen.show(v);
    }

    /** Phantom field: the field of view in degrees (1.6.4 and older: see Forward164). */
    @Deprecated
    public float fovSetting;

    public static float mcc$get$fovSetting(GameSettings e) {
        return !net.neoforged.fml.loading.FMLEnvironment.dist.isClient() || modern() == null ? 70.0F : modern().fov().get();
    }

    public static void mcc$set$fovSetting(GameSettings e, float v) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && modern() != null) modern().fov().set(net.minecraft.util.Mth.clamp(Math.round(v), 30, 110));
    }

    /** Phantom: view bobbing. */
    @Deprecated
    public boolean viewBobbing;

    public static boolean mcc$get$viewBobbing(GameSettings s) {
        return !net.neoforged.fml.loading.FMLEnvironment.dist.isClient() || modern() == null || modern().bobView().get();
    }

    public static void mcc$set$viewBobbing(GameSettings s, boolean v) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && modern() != null) modern().bobView().set(v);
    }

    /** Phantom: 1.7.10's cloud switch (with renderDistanceChunks >= 4 it decided shouldRenderClouds). */
    @Deprecated
    public boolean clouds;

    public static boolean mcc$get$clouds(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.CLOUDS, true);
    }

    public static void mcc$set$clouds(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.CLOUDS, v);
    }

    /** Phantom: the code of the language, the country in capitals ({@code en_US}). */
    @Deprecated
    public String language;

    public static String mcc$get$language(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.language(true);
    }

    public static void mcc$set$language(GameSettings s, String v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.language(v);
    }

    /** Phantom: the long tooltips (F3 + H). */
    @Deprecated
    public boolean advancedItemTooltips;

    public static boolean mcc$get$advancedItemTooltips(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.ADVANCED_TOOLTIPS, false);
    }

    public static void mcc$set$advancedItemTooltips(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.ADVANCED_TOOLTIPS, v);
    }

    /** Phantom: the GUI scale, 0 for automatic, see {@link #mcc$set$guiScale}. */
    @Deprecated
    public int guiScale;

    public static int mcc$get$guiScale(GameSettings s) {
        return org.kylebeep.legacyconnector.v1_12_2.client.LegacyGuiScale.read(GameSettings::mcc$modernGuiScale);
    }

    /** The modern option: also above 1.7.10's largest, 3 (the scale loops mods copied from ScaledResolution take any number). */
    public static int mcc$modernGuiScale() {
        if (net.neoforged.fml.loading.FMLEnvironment.dist == null || !net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return 0;
        try {
            return modern().guiScale().get();
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    /**
     * A screen that makes itself fit writes the scale and builds a new ScaledResolution at once (Draconic Evolution's manual), so legacy code sees the
     * value right away. The modern option resizes the window and starts the open screen again on every change, so it gets the last value on the next
     * task of the render thread, as with 1.12.2's field.
     */
    public static void mcc$set$guiScale(GameSettings s, int v) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist == null || !net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        try {
            org.kylebeep.legacyconnector.v1_12_2.client.LegacyGuiScale.writeDeferred(v, GameSettings::mcc$modernGuiScale, scale -> modern().guiScale().set(scale));
        } catch (RuntimeException | LinkageError ignored) {
        }
    }
    public boolean anaglyph = false;

    /** Phantom: colours in the chat. */
    @Deprecated
    public boolean chatColours;

    public static boolean mcc$get$chatColours(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.CHAT_COLOURS, true);
    }

    public static void mcc$set$chatColours(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.CHAT_COLOURS, v);
    }

    /** Phantom: links in the chat. */
    @Deprecated
    public boolean chatLinks;

    public static boolean mcc$get$chatLinks(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.CHAT_LINKS, true);
    }

    public static void mcc$set$chatLinks(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.CHAT_LINKS, v);
    }

    /** Phantom: the question before a link opens. */
    @Deprecated
    public boolean chatLinksPrompt;

    public static boolean mcc$get$chatLinksPrompt(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.CHAT_LINKS_PROMPT, true);
    }

    public static void mcc$set$chatLinksPrompt(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.CHAT_LINKS_PROMPT, v);
    }

    /** Phantom: how opaque the chat is. */
    @Deprecated
    public float chatOpacity;

    public static float mcc$get$chatOpacity(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Amount.CHAT_OPACITY, 1.0F);
    }

    public static void mcc$set$chatOpacity(GameSettings s, float v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Amount.CHAT_OPACITY, v);
    }

    /** Phantom: the size of the chat. */
    @Deprecated
    public float chatScale;

    public static float mcc$get$chatScale(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Amount.CHAT_SCALE, 1.0F);
    }

    public static void mcc$set$chatScale(GameSettings s, float v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Amount.CHAT_SCALE, v);
    }

    /** Phantom: the width of the chat, 0 to 1. */
    @Deprecated
    public float chatWidth;

    public static float mcc$get$chatWidth(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Amount.CHAT_WIDTH, 1.0F);
    }

    public static void mcc$set$chatWidth(GameSettings s, float v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Amount.CHAT_WIDTH, v);
    }

    /** Phantom: the height of the closed chat, 0 to 1. */
    @Deprecated
    public float chatHeightUnfocused;

    public static float mcc$get$chatHeightUnfocused(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Amount.CHAT_HEIGHT_UNFOCUSED, 0.44366196F);
    }

    public static void mcc$set$chatHeightUnfocused(GameSettings s, float v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Amount.CHAT_HEIGHT_UNFOCUSED, v);
    }

    /** Phantom: the height of the open chat, 0 to 1. */
    @Deprecated
    public float chatHeightFocused;

    public static float mcc$get$chatHeightFocused(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Amount.CHAT_HEIGHT_FOCUSED, 1.0F);
    }

    public static void mcc$set$chatHeightFocused(GameSettings s, float v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Amount.CHAT_HEIGHT_FOCUSED, v);
    }

    /** Phantom: the frame rate limit; 260 is without one. */
    @Deprecated
    public int limitFramerate;

    public static int mcc$get$limitFramerate(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Count.FRAMERATE, 120);
    }

    public static void mcc$set$limitFramerate(GameSettings s, int v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Count.FRAMERATE, v);
    }

    /** Phantom: vertical synchronisation. */
    @Deprecated
    public boolean enableVsync;

    public static boolean mcc$get$enableVsync(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.VSYNC, true);
    }

    public static void mcc$set$enableVsync(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.VSYNC, v);
    }

    /** Phantom: the touch screen mode. */
    @Deprecated
    public boolean touchscreen;

    public static boolean mcc$get$touchscreen(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.TOUCHSCREEN, false);
    }

    public static void mcc$set$touchscreen(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.TOUCHSCREEN, v);
    }

    /** Phantom: the Unicode font. */
    @Deprecated
    public boolean forceUnicodeFont;

    public static boolean mcc$get$forceUnicodeFont(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.UNICODE_FONT, false);
    }

    public static void mcc$set$forceUnicodeFont(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.UNICODE_FONT, v);
    }

    /** Phantom: server addresses hidden in the list. */
    @Deprecated
    public boolean hideServerAddress;

    public static boolean mcc$get$hideServerAddress(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.HIDE_SERVER_ADDRESS, false);
    }

    public static void mcc$set$hideServerAddress(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.HIDE_SERVER_ADDRESS, v);
    }

    /** Phantom: whether the game pauses when its window loses the focus. */
    @Deprecated
    public boolean pauseOnLostFocus;

    public static boolean mcc$get$pauseOnLostFocus(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.PAUSE_ON_LOST_FOCUS, true);
    }

    public static void mcc$set$pauseOnLostFocus(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.PAUSE_ON_LOST_FOCUS, v);
    }

    /** Phantom: the player's own cape. */
    @Deprecated
    public boolean showCape;

    public static boolean mcc$get$showCape(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.CAPE, true);
    }

    public static void mcc$set$showCape(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.CAPE, v);
    }

    /** Phantom: the window width of options.txt. */
    @Deprecated
    public int overrideWidth;

    public static int mcc$get$overrideWidth(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Count.OVERRIDE_WIDTH, 0);
    }

    public static void mcc$set$overrideWidth(GameSettings s, int v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Count.OVERRIDE_WIDTH, v);
    }

    /** Phantom: the window height of options.txt. */
    @Deprecated
    public int overrideHeight;

    public static int mcc$get$overrideHeight(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Count.OVERRIDE_HEIGHT, 0);
    }

    public static void mcc$set$overrideHeight(GameSettings s, int v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.set(org.kylebeep.legacyconnector.core.client.OldOptions.Count.OVERRIDE_HEIGHT, v);
    }

    /** Phantom: the name of a newly held item over the hotbar. */
    @Deprecated
    public boolean heldItemTooltips;

    public static boolean mcc$get$heldItemTooltips(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.heldItemNames();
    }

    public static void mcc$set$heldItemTooltips(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.heldItemNames(v);
    }

    /** Phantom: the pie chart of the debug screen. */
    @Deprecated
    public boolean showDebugProfilerChart;

    public static boolean mcc$get$showDebugProfilerChart(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.profilerChart();
    }

    public static void mcc$set$showDebugProfilerChart(GameSettings s, boolean v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.profilerChart(v);
    }

    /** Phantom: the address of the last direct connection. */
    @Deprecated
    public String lastServer;

    public static String mcc$get$lastServer(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.lastServer();
    }

    public static void mcc$set$lastServer(GameSettings s, String v) {
        org.kylebeep.legacyconnector.core.client.OldOptions.lastServer(v);
    }

    /** Phantom: whether the game fills the screen. */
    @Deprecated
    public boolean fullScreen;

    public static boolean mcc$get$fullScreen(GameSettings s) {
        return org.kylebeep.legacyconnector.core.client.OldOptions.get(org.kylebeep.legacyconnector.core.client.OldOptions.Flag.FULLSCREEN, false);
    }

    public static void mcc$set$fullScreen(GameSettings s, boolean v) {
        // 1.7.10 wrote down with it what Minecraft.toggleFullscreen had done; writing it changed no window
    }

    // options the modern game no longer has: a mod keeps what it writes
    public float saturation = 0.0F;
    public boolean advancedOpengl = false;
    public boolean fboEnable = true;
    public boolean snooperEnabled = true;
    public boolean showInventoryAchievementHint = true;
    public boolean noclip = false;
    public boolean debugCamEnable = false;
    public float noclipRate = 1.0F;
    public float debugCamRate = 1.0F;
    public float streamBytesPerPixel = 0.5F;
    public float streamMicVolume = 1.0F;
    public float streamGameVolume = 1.0F;
    public float streamKbps = 0.5412844F;
    public float streamFps = 0.31690142F;
    public int streamCompression = 1;
    public boolean streamSendMetadata = true;
    public String streamPreferredServer = "";
    public int streamChatEnabled = 0;
    public int streamChatUserFilter = 0;
    public int streamMicToggleBehavior = 0;

    private static final String[] GUISCALES = {"options.guiScale.auto", "options.guiScale.small", "options.guiScale.normal", "options.guiScale.large"};
    private static final String[] PARTICLES = {"options.particles.all", "options.particles.decreased", "options.particles.minimal"};
    private static final String[] AMBIENT_OCCLUSIONS = {"options.ao.off", "options.ao.min", "options.ao.max"};
    private static final String[] STREAM_COMPRESSIONS = {"options.stream.compression.low", "options.stream.compression.medium", "options.stream.compression.high"};
    private static final String[] STREAM_CHAT_MODES = {"options.stream.chat.enabled.streaming", "options.stream.chat.enabled.always", "options.stream.chat.enabled.never"};
    private static final String[] STREAM_CHAT_FILTER_MODES = {"options.stream.chat.userFilter.all", "options.stream.chat.userFilter.subs", "options.stream.chat.userFilter.mods"};
    private static final String[] STREAM_MIC_MODES = {"options.stream.mic_toggle.mute", "options.stream.mic_toggle.talk"};


    public KeyBinding keyBindForward = vanilla("key.forward", m -> m.keyUp);
    public KeyBinding keyBindLeft = vanilla("key.left", m -> m.keyLeft);
    public KeyBinding keyBindBack = vanilla("key.back", m -> m.keyDown);
    public KeyBinding keyBindRight = vanilla("key.right", m -> m.keyRight);
    public KeyBinding keyBindJump = vanilla("key.jump", m -> m.keyJump);
    public KeyBinding keyBindSneak = vanilla("key.sneak", m -> m.keyShift);
    public KeyBinding keyBindSprint = vanilla("key.sprint", m -> m.keySprint);
    public KeyBinding keyBindInventory = vanilla("key.inventory", m -> m.keyInventory);
    public KeyBinding keyBindDrop = vanilla("key.drop", m -> m.keyDrop);
    public KeyBinding keyBindChat = vanilla("key.chat", m -> m.keyChat);
    public KeyBinding keyBindAttack = vanilla("key.attack", m -> m.keyAttack);
    public KeyBinding keyBindUseItem = vanilla("key.use", m -> m.keyUse);
    public KeyBinding keyBindPickBlock = vanilla("key.pickItem", m -> m.keyPickItem);
    public KeyBinding keyBindPlayerList = vanilla("key.playerlist", m -> m.keyPlayerList);
    public KeyBinding keyBindCommand = vanilla("key.command", m -> m.keyCommand);
    public KeyBinding keyBindScreenshot = vanilla("key.screenshot", m -> m.keyScreenshot);
    public KeyBinding keyBindTogglePerspective = vanilla("key.togglePerspective", m -> m.keyTogglePerspective);
    public KeyBinding keyBindSmoothCamera = vanilla("key.smoothCamera", m -> m.keySmoothCamera);
    public KeyBinding keyBindFullscreen = vanilla("key.fullscreen", m -> m.keyFullscreen);
    public KeyBinding[] keyBindsHotbar = hotbar();

    private final org.kylebeep.legacyconnector.core.client.KeyArray<KeyBinding> mcc$keyBindings =
            new org.kylebeep.legacyconnector.core.client.KeyArray<>(mcc$gameKeys(this), KeyBinding::mcc$registeredCount, KeyBinding::mcc$registered);

    // Phantoms: the four keys of the Twitch stream. There is no stream, so the key list leaves them out; each is made when a mod asks for it.
    @Deprecated
    public KeyBinding keyBindStreamStartStop;
    private KeyBinding mcc$keyBindStreamStartStop;

    public static KeyBinding mcc$get$keyBindStreamStartStop(GameSettings s) {
        if (s.mcc$keyBindStreamStartStop == null) s.mcc$keyBindStreamStartStop = new KeyBinding("key.streamStartStop", 64, "key.categories.stream");
        return s.mcc$keyBindStreamStartStop;
    }

    public static void mcc$set$keyBindStreamStartStop(GameSettings s, KeyBinding value) {
        s.mcc$keyBindStreamStartStop = value;
    }

    @Deprecated
    public KeyBinding keyBindStreamPauseUnpause;
    private KeyBinding mcc$keyBindStreamPauseUnpause;

    public static KeyBinding mcc$get$keyBindStreamPauseUnpause(GameSettings s) {
        if (s.mcc$keyBindStreamPauseUnpause == null) s.mcc$keyBindStreamPauseUnpause = new KeyBinding("key.streamPauseUnpause", 65, "key.categories.stream");
        return s.mcc$keyBindStreamPauseUnpause;
    }

    public static void mcc$set$keyBindStreamPauseUnpause(GameSettings s, KeyBinding value) {
        s.mcc$keyBindStreamPauseUnpause = value;
    }

    @Deprecated
    public KeyBinding keyBindStreamCommercials;
    private KeyBinding mcc$keyBindStreamCommercials;

    public static KeyBinding mcc$get$keyBindStreamCommercials(GameSettings s) {
        if (s.mcc$keyBindStreamCommercials == null) s.mcc$keyBindStreamCommercials = new KeyBinding("key.streamCommercial", 0, "key.categories.stream");
        return s.mcc$keyBindStreamCommercials;
    }

    public static void mcc$set$keyBindStreamCommercials(GameSettings s, KeyBinding value) {
        s.mcc$keyBindStreamCommercials = value;
    }

    @Deprecated
    public KeyBinding keyBindStreamToggleMic;
    private KeyBinding mcc$keyBindStreamToggleMic;

    public static KeyBinding mcc$get$keyBindStreamToggleMic(GameSettings s) {
        if (s.mcc$keyBindStreamToggleMic == null) s.mcc$keyBindStreamToggleMic = new KeyBinding("key.streamToggleMic", 0, "key.categories.stream");
        return s.mcc$keyBindStreamToggleMic;
    }

    public static void mcc$set$keyBindStreamToggleMic(GameSettings s, KeyBinding value) {
        s.mcc$keyBindStreamToggleMic = value;
    }

    /** Phantom: every key of the controls screen: the game's in 1.7.10's order, then the ones mods registered. */
    @Deprecated
    public KeyBinding[] keyBindings;

    public static KeyBinding[] mcc$get$keyBindings(GameSettings s) {
        return s.mcc$keyBindings.get();
    }

    /** Mods add their keys to the array themselves, the way before ClientRegistry: the new ones are registered. */
    public static void mcc$set$keyBindings(GameSettings s, KeyBinding[] keys) {
        if (keys != null) s.mcc$keyBindings.set(keys, KeyBinding::mcc$register);
    }

    private static KeyBinding[] mcc$gameKeys(GameSettings s) {
        return org.apache.commons.lang3.ArrayUtils.addAll(new KeyBinding[] {
                s.keyBindAttack, s.keyBindUseItem, s.keyBindForward, s.keyBindLeft, s.keyBindBack, s.keyBindRight, s.keyBindJump, s.keyBindSneak, s.keyBindDrop,
                s.keyBindInventory, s.keyBindChat, s.keyBindPlayerList, s.keyBindPickBlock, s.keyBindCommand, s.keyBindScreenshot, s.keyBindTogglePerspective, s.keyBindSmoothCamera, s.keyBindSprint, s.keyBindFullscreen}, s.keyBindsHotbar);
    }

    public static boolean isKeyDown(KeyBinding key) {
        int code = key.getKeyCode();
        if (code == 0 || code < 0 && org.kylebeep.legacyconnector.core.input.MouseButtons.fromLegacyBinding(code) < 0) return false;
        long window = net.minecraft.client.Minecraft.getInstance().getWindow().getWindow();
        return code < 0
            ? org.kylebeep.legacyconnector.core.input.MouseButtons.down(window, code + 100)
            : legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.isKeyDown(code);
    }

    public static String getKeyDisplayString(int code) {
        return code < 0
            ? org.kylebeep.legacyconnector.core.input.MouseButtons.displayName(code + 100)
            : legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.getKeyName(code);
    }

    private static KeyBinding vanilla(String name, java.util.function.Function<net.minecraft.client.Options, net.minecraft.client.KeyMapping> get) {
        try {
            return new KeyBinding(get.apply(net.minecraft.client.Minecraft.getInstance().options));
        } catch (RuntimeException | LinkageError e) {
            return new KeyBinding(name, 0, "key.categories.misc");
        }
    }

    private static KeyBinding[] hotbar() {
        KeyBinding[] keys = new KeyBinding[9];
        for (int i = 0; i < 9; i++) {
            int slot = i;
            keys[i] = vanilla("key.hotbar." + (i + 1), o -> o.keyHotbarSlots[slot]);
        }
        return keys;
    }

    /** Sends the settings a server knows (language, view distance, chat, skin layers); nothing outside a world. */
    public void sendSettingsToServer() {
        modern().broadcastOptions();
    }

    private static net.minecraft.client.Options modern() {
        return net.minecraft.client.Minecraft.getInstance().options;
    }

    /** Phantom: the enabled resource packs (the modern option list, live: "file/<name>" for packs in the folder). */
    @Deprecated
    public java.util.List resourcePacks;

    public static java.util.List mcc$get$resourcePacks(GameSettings s) {
        return modern().resourcePacks;
    }

    public static void mcc$set$resourcePacks(GameSettings s, java.util.List packs) {
        modern().resourcePacks.clear();
        if (packs != null) for (Object o : packs) modern().resourcePacks.add(String.valueOf(o));
    }

    /** Phantom: which chat messages show (the game's chat visibility option; FULL on a server). */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.EnumChatVisibility chatVisibility;

    public static legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.EnumChatVisibility mcc$get$chatVisibility(GameSettings s) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.EnumChatVisibility.FULL;
        return legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.EnumChatVisibility.mcc$of(modern().chatVisibility().get());
    }

    public static void mcc$set$chatVisibility(GameSettings s, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.EnumChatVisibility v) {
        if (v != null && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) modern().chatVisibility().set(v.mcc$modern());
    }

    /**
     * Volumes of the categories mods added (EnumHelper): they play as master, so they keep their own level here (1 until set, as 1.7.10's
     * options gave a category without a saved level) instead of moving the master slider.
     */
    private static final java.util.Map<legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory, Float> mcc$addedLevels =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** The volume of a slider, 0-1. */
    public float getSoundLevel(legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory category) {
        if (category == null) return 1.0F;
        if (!category.mcc$ownSlider()) return mcc$addedLevels.getOrDefault(category, 1.0F);
        return modern().getSoundSourceVolume(category.mcc$source());
    }

    /**
     * Sets a slider. Writing back the level it already has changes nothing: mods that add a category (DragonAPI's addSoundCategory) copy
     * every level into a map of their own and put them back while they load, and the float round trip of the modern double moved the slider,
     * whose update asks the sound manager the client may not have built yet (a loading thread runs beside the client's startup; ChromatiCraft
     * then failed in preInit, "Could not add sound category", only on some starts). A real change made off the client thread, or before the
     * sound manager exists, is applied on the client thread.
     */
    public void setSoundLevel(legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory category, float volume) {
        if (category == null) return;
        if (!category.mcc$ownSlider()) {
            mcc$addedLevels.put(category, volume);
            return;
        }
        net.minecraft.client.OptionInstance<Double> slider = modern().getSoundSourceOptionInstance(category.mcc$source());
        if (slider.get().floatValue() == volume) return;
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc != null && (!mc.isSameThread() || mc.getSoundManager() == null)) mc.tell(() -> slider.set((double) volume));
        else slider.set((double) volume);
    }

    /**
     * Phantom: every category's volume (field_151446_aD). A live view of the sliders: mods that add a category copy it into a map of their own
     * with the new category and put that back, which sets each volume it holds.
     */
    @Deprecated
    public java.util.Map<legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory, Float> mapSoundLevels;

    public static java.util.Map<legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory, Float> mcc$get$mapSoundLevels(GameSettings s) {
        return new java.util.AbstractMap<>() {
            @Override
            public Float get(Object key) {
                return key instanceof legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory c ? s.getSoundLevel(c) : null;
            }

            @Override
            public boolean containsKey(Object key) {
                return key instanceof legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory;
            }

            @Override
            public Float put(legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory key, Float value) {
                if (key == null || value == null) return null;
                Float old = s.getSoundLevel(key);
                s.setSoundLevel(key, value);
                return old;
            }

            @Override
            public java.util.Set<Entry<legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory, Float>> entrySet() {
                java.util.Set<Entry<legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory, Float>> out = new java.util.LinkedHashSet<>();
                for (var c : legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory.values()) out.add(new SimpleEntry<>(c, s.getSoundLevel(c)));
                return out;
            }
        };
    }

    public static void mcc$set$mapSoundLevels(GameSettings s, java.util.Map<legacyconnector.v1_7_10.net.minecraft.client.audio.SoundCategory, Float> levels) {
        if (levels == null) return;
        for (var e : levels.entrySet()) {
            if (e.getKey() != null && e.getValue() != null) s.setSoundLevel(e.getKey(), e.getValue());
        }
    }

    public void saveOptions() {
        // mods call this from loading threads; saving broadcasts the settings to the server, which wants the client thread
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc != null && !mc.isSameThread()) mc.execute(() -> modern().save());
        else modern().save();
    }

    /**
     * Reads options.txt again. Mods call it while they load (Hardcore Ender Expansion after adding its key binding), when the client is still
     * being built: the modern options then fail on the parts not made yet (the GPU warnlist) and are left half read. The client read the file
     * itself at startup, so a call before the client runs, or off its thread, reads it on the client thread.
     */
    public void loadOptions() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc != null && (!mc.isSameThread() || mc.getGpuWarnlistManager() == null || mc.getSoundManager() == null)) mc.tell(() -> org.kylebeep.legacyconnector.core.client.OptionsFile.load(modern()));
        else org.kylebeep.legacyconnector.core.client.OptionsFile.load(modern());
    }

    public boolean shouldRenderClouds() {
        return modern().getCloudsType() != net.minecraft.client.CloudStatus.OFF;
    }

    public void setOptionKeyBinding(KeyBinding key, int code) {
        if (key == null) return;
        key.setKeyCode(code);
        saveOptions();
    }

    /** An on/off option's state. */
    public boolean getOptionOrdinalValue(Options option) {
        var o = modern();
        return switch (option) {
            case INVERT_MOUSE -> o.invertYMouse().get();
            case VIEW_BOBBING -> o.bobView().get();
            case FBO_ENABLE -> fboEnable;
            case ANAGLYPH -> anaglyph;
            case ADVANCED_OPENGL -> advancedOpengl;
            case SNOOPER_ENABLED -> snooperEnabled;
            case STREAM_SEND_METADATA -> streamSendMetadata;
            case RENDER_CLOUDS -> o.getCloudsType() != net.minecraft.client.CloudStatus.OFF;
            case CHAT_COLOR -> o.chatColors().get();
            case CHAT_LINKS -> o.chatLinks().get();
            case CHAT_LINKS_PROMPT -> o.chatLinksPrompt().get();
            case USE_FULLSCREEN -> o.fullscreen().get();
            case ENABLE_VSYNC -> o.enableVsync().get();
            case SHOW_CAPE -> o.isModelPartEnabled(net.minecraft.world.entity.player.PlayerModelPart.CAPE);
            case TOUCHSCREEN -> o.touchscreen().get();
            case FORCE_UNICODE_FONT -> o.forceUnicodeFont().get();
            default -> false;
        };
    }

    /** A slider option's value in its own unit (FOV in degrees, render distance in chunks, ...). */
    public float getOptionFloatValue(Options option) {
        var o = modern();
        return switch (option) {
            case FOV -> o.fov().get();
            case GAMMA -> mcc$get$gammaSetting(this);
            case SATURATION -> saturation;
            case SENSITIVITY -> o.sensitivity().get().floatValue();
            case RENDER_DISTANCE -> o.renderDistance().get();
            case FRAMERATE_LIMIT -> o.framerateLimit().get();
            case CHAT_OPACITY -> o.chatOpacity().get().floatValue();
            case CHAT_SCALE -> o.chatScale().get().floatValue();
            case CHAT_WIDTH -> o.chatWidth().get().floatValue();
            case CHAT_HEIGHT_FOCUSED -> o.chatHeightFocused().get().floatValue();
            case CHAT_HEIGHT_UNFOCUSED -> o.chatHeightUnfocused().get().floatValue();
            case MIPMAP_LEVELS -> o.mipmapLevels().get();
            case ANISOTROPIC_FILTERING -> anisotropicFiltering;
            case STREAM_BYTES_PER_PIXEL -> streamBytesPerPixel;
            case STREAM_VOLUME_MIC -> streamMicVolume;
            case STREAM_VOLUME_SYSTEM -> streamGameVolume;
            case STREAM_KBPS -> streamKbps;
            case STREAM_FPS -> streamFps;
            case SOUND -> o.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).get().floatValue();
            case MUSIC -> o.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MUSIC).get().floatValue();
            default -> 0.0F;
        };
    }

    public void setOptionFloatValue(Options option, float value) {
        var o = modern();
        switch (option) {
            case FOV -> o.fov().set(Math.round(value));
            case GAMMA -> mcc$set$gammaSetting(this, value);
            case SENSITIVITY -> o.sensitivity().set((double) value);
            case RENDER_DISTANCE -> setRenderDistance(o.renderDistance(), Math.round(value));
            case FRAMERATE_LIMIT -> mcc$set$limitFramerate(this, (int) value);
            case CHAT_OPACITY -> o.chatOpacity().set((double) value);
            case CHAT_SCALE -> o.chatScale().set((double) value);
            case CHAT_WIDTH -> o.chatWidth().set((double) value);
            case CHAT_HEIGHT_FOCUSED -> o.chatHeightFocused().set((double) value);
            case CHAT_HEIGHT_UNFOCUSED -> o.chatHeightUnfocused().set((double) value);
            case ANISOTROPIC_FILTERING -> anisotropicFiltering = (int) value;
            case MIPMAP_LEVELS -> org.kylebeep.legacyconnector.core.client.OldOptions.mipmapsAndReload((int) value);
            case STREAM_BYTES_PER_PIXEL -> streamBytesPerPixel = value;
            case STREAM_VOLUME_MIC -> streamMicVolume = value;
            case STREAM_VOLUME_SYSTEM -> streamGameVolume = value;
            case STREAM_KBPS -> streamKbps = value;
            case STREAM_FPS -> streamFps = value;
            case SOUND -> o.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set((double) value);
            case MUSIC -> o.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MUSIC).set((double) value);
            default -> {
            }
        }
    }

    /** Steps a button option (on/off ones toggle) and saves the options. */
    public void setOptionValue(Options option, int step) {
        var o = modern();
        switch (option) {
            case INVERT_MOUSE -> o.invertYMouse().set(!o.invertYMouse().get());
            case VIEW_BOBBING -> o.bobView().set(!o.bobView().get());
            case CHAT_COLOR -> o.chatColors().set(!o.chatColors().get());
            case CHAT_LINKS -> o.chatLinks().set(!o.chatLinks().get());
            case CHAT_LINKS_PROMPT -> o.chatLinksPrompt().set(!o.chatLinksPrompt().get());
            case ENABLE_VSYNC -> o.enableVsync().set(!o.enableVsync().get());
            case SHOW_CAPE -> o.toggleModelPart(net.minecraft.world.entity.player.PlayerModelPart.CAPE,
                    !o.isModelPartEnabled(net.minecraft.world.entity.player.PlayerModelPart.CAPE));
            case TOUCHSCREEN -> o.touchscreen().set(!o.touchscreen().get());
            case FORCE_UNICODE_FONT -> o.forceUnicodeFont().set(!o.forceUnicodeFont().get());
            case USE_FULLSCREEN -> o.fullscreen().set(!o.fullscreen().get());
            case GUI_SCALE -> mcc$set$guiScale(this, (mcc$get$guiScale(this) + step) & 3);
            case PARTICLES -> mcc$set$particleSetting(this, Math.floorMod(mcc$get$particleSetting(this) + step, 3));
            case RENDER_CLOUDS -> mcc$set$clouds(this, !mcc$get$clouds(this));
            case DIFFICULTY -> mcc$set$difficulty(this, legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty.getDifficultyEnum(
                    (mcc$get$difficulty(this).getDifficultyId() + step) & 3));
            case GRAPHICS -> org.kylebeep.legacyconnector.core.client.OldOptions.toggleGraphics();
            // the option knows no minimum: that one is on, which the next step leaves for off
            case AMBIENT_OCCLUSION -> mcc$set$ambientOcclusion(this, Math.floorMod(mcc$get$ambientOcclusion(this) + step, 3) == 0 ? 0 : 2);
            case CHAT_VISIBILITY -> mcc$set$chatVisibility(this, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.EnumChatVisibility
                    .getEnumChatVisibility(Math.floorMod(mcc$get$chatVisibility(this).getChatVisibility() + step, 3)));
            case ADVANCED_OPENGL -> advancedOpengl = !advancedOpengl;
            case FBO_ENABLE -> fboEnable = !fboEnable;
            case ANAGLYPH -> anaglyph = !anaglyph;
            case SNOOPER_ENABLED -> snooperEnabled = !snooperEnabled;
            case STREAM_SEND_METADATA -> streamSendMetadata = !streamSendMetadata;
            case STREAM_COMPRESSION -> streamCompression = Math.floorMod(streamCompression + step, 3);
            case STREAM_CHAT_ENABLED -> streamChatEnabled = Math.floorMod(streamChatEnabled + step, 3);
            case STREAM_CHAT_USER_FILTER -> streamChatUserFilter = Math.floorMod(streamChatUserFilter + step, 3);
            case STREAM_MIC_TOGGLE_BEHAVIOR -> streamMicToggleBehavior = Math.floorMod(streamMicToggleBehavior + step, 2);
            default -> {
            }
        }
        saveOptions();
    }

    private static String getTranslation(String[] keys, int value) {
        return mcc$words(org.kylebeep.legacyconnector.core.client.OldOptionTexts.pick(keys, value));
    }

    private static String mcc$words(String key) {
        return legacyconnector.v1_7_10.net.minecraft.client.resources.I18n.format(key);
    }

    /** The button text of an option ("FOV: Normal", "Sensitivity: 100%", "Particles: All"). */
    public String getKeyBinding(Options option) {
        String name = mcc$words(option.getEnumString()) + ": ";
        if (option.getEnumFloat()) {
            float value = getOptionFloatValue(option);
            return name + org.kylebeep.legacyconnector.core.client.OldOptionTexts.slider(option.name(), value, option.normalizeValue(value), option.getValueMax(),
                    GameSettings::mcc$words, fps -> fps + " fps", chunks -> chunks + " chunks");
        }
        if (option.getEnumBoolean()) return name + mcc$words(getOptionOrdinalValue(option) ? "options.on" : "options.off");
        return name + switch (option) {
            case DIFFICULTY -> mcc$words(mcc$get$difficulty(this).getDifficultyResourceKey());
            case GUI_SCALE -> org.kylebeep.legacyconnector.core.client.OldOptionTexts.scale(GUISCALES, mcc$get$guiScale(this), GameSettings::mcc$words);
            case CHAT_VISIBILITY -> mcc$words(mcc$get$chatVisibility(this).getResourceKey());
            case PARTICLES -> getTranslation(PARTICLES, mcc$get$particleSetting(this));
            case AMBIENT_OCCLUSION -> getTranslation(AMBIENT_OCCLUSIONS, mcc$get$ambientOcclusion(this));
            case STREAM_COMPRESSION -> getTranslation(STREAM_COMPRESSIONS, streamCompression);
            case STREAM_CHAT_ENABLED -> getTranslation(STREAM_CHAT_MODES, streamChatEnabled);
            case STREAM_CHAT_USER_FILTER -> getTranslation(STREAM_CHAT_FILTER_MODES, streamChatUserFilter);
            case STREAM_MIC_TOGGLE_BEHAVIOR -> getTranslation(STREAM_MIC_MODES, streamMicToggleBehavior);
            case GRAPHICS -> mcc$words(mcc$modernFancy() ? "options.graphics.fancy" : "options.graphics.fast");
            default -> "";
        };
    }

    /** 1.7.10's option list: sliders carry their range and step. */
    public enum Options {
        INVERT_MOUSE("options.invertMouse", false, true),
        SENSITIVITY("options.sensitivity", true, false),
        FOV("options.fov", true, false, 30.0F, 110.0F, 1.0F),
        GAMMA("options.gamma", true, false),
        SATURATION("options.saturation", true, false),
        RENDER_DISTANCE("options.renderDistance", true, false, 2.0F, 16.0F, 1.0F),
        VIEW_BOBBING("options.viewBobbing", false, true),
        ANAGLYPH("options.anaglyph", false, true),
        ADVANCED_OPENGL("options.advancedOpengl", false, true),
        FRAMERATE_LIMIT("options.framerateLimit", true, false, 10.0F, 260.0F, 10.0F),
        FBO_ENABLE("options.fboEnable", false, true),
        DIFFICULTY("options.difficulty", false, false),
        GRAPHICS("options.graphics", false, false),
        AMBIENT_OCCLUSION("options.ao", false, false),
        GUI_SCALE("options.guiScale", false, false),
        RENDER_CLOUDS("options.renderClouds", false, true),
        PARTICLES("options.particles", false, false),
        CHAT_VISIBILITY("options.chat.visibility", false, false),
        CHAT_COLOR("options.chat.color", false, true),
        CHAT_LINKS("options.chat.links", false, true),
        CHAT_OPACITY("options.chat.opacity", true, false),
        CHAT_LINKS_PROMPT("options.chat.links.prompt", false, true),
        SNOOPER_ENABLED("options.snooper", false, true),
        USE_FULLSCREEN("options.fullscreen", false, true),
        ENABLE_VSYNC("options.vsync", false, true),
        SHOW_CAPE("options.showCape", false, true),
        TOUCHSCREEN("options.touchscreen", false, true),
        CHAT_SCALE("options.chat.scale", true, false),
        CHAT_WIDTH("options.chat.width", true, false),
        CHAT_HEIGHT_FOCUSED("options.chat.height.focused", true, false),
        CHAT_HEIGHT_UNFOCUSED("options.chat.height.unfocused", true, false),
        MIPMAP_LEVELS("options.mipmapLevels", true, false, 0.0F, 4.0F, 1.0F),
        ANISOTROPIC_FILTERING("options.anisotropicFiltering", true, false, 1.0F, 16.0F, 0.0F),
        FORCE_UNICODE_FONT("options.forceUnicodeFont", false, true),
        STREAM_BYTES_PER_PIXEL("options.stream.bytesPerPixel", true, false),
        STREAM_VOLUME_MIC("options.stream.micVolumne", true, false),
        STREAM_VOLUME_SYSTEM("options.stream.systemVolume", true, false),
        STREAM_KBPS("options.stream.kbps", true, false),
        STREAM_FPS("options.stream.fps", true, false),
        STREAM_COMPRESSION("options.stream.compression", false, false),
        STREAM_SEND_METADATA("options.stream.sendMetadata", false, true),
        STREAM_CHAT_ENABLED("options.stream.chat.enabled", false, false),
        STREAM_CHAT_USER_FILTER("options.stream.chat.userFilter", false, false),
        STREAM_MIC_TOGGLE_BEHAVIOR("options.stream.micToggleBehavior", false, false),
        /** Minecraft 1.2.5 to 1.6.4: the master volume slider (1.7 moved it to the sound categories). Last, so the ordinals of the others stay. */
        SOUND("options.sound", true, false),
        /** Minecraft 1.2.5 to 1.6.4: the music volume slider. */
        MUSIC("options.music", true, false),
        /** Minecraft 1.4.7 to 1.6.4: the "use server textures" toggle. */
        USE_SERVER_TEXTURES("options.serverTextures", false, true);

        private final boolean enumFloat;
        private final boolean enumBoolean;
        private final String enumString;
        private final float valueStep;
        private float valueMin;
        private float valueMax;

        Options(String name, boolean isFloat, boolean isBoolean) {
            this(name, isFloat, isBoolean, 0.0F, 1.0F, 0.0F);
        }

        Options(String name, boolean isFloat, boolean isBoolean, float min, float max, float step) {
            this.enumString = name;
            this.enumFloat = isFloat;
            this.enumBoolean = isBoolean;
            this.valueMin = min;
            this.valueMax = max;
            this.valueStep = step;
        }

        public static Options getEnumOptions(int ordinal) {
            for (Options o : values()) if (o.returnEnumOrdinal() == ordinal) return o;
            return null;
        }

        public boolean getEnumFloat() {
            return enumFloat;
        }

        public boolean getEnumBoolean() {
            return enumBoolean;
        }

        public int returnEnumOrdinal() {
            return ordinal();
        }

        public String getEnumString() {
            return enumString;
        }

        public float getValueMax() {
            return valueMax;
        }

        public void setValueMax(float max) {
            this.valueMax = max;
        }

        public float normalizeValue(float value) {
            return Math.max(0.0F, Math.min(1.0F, (snapToStepClamp(value) - valueMin) / (valueMax - valueMin)));
        }

        public float denormalizeValue(float value) {
            return snapToStepClamp(valueMin + (valueMax - valueMin) * Math.max(0.0F, Math.min(1.0F, value)));
        }

        public float snapToStepClamp(float value) {
            return Math.max(valueMin, Math.min(valueMax, snapToStep(value)));
        }

        public float snapToStep(float value) {
            if (valueStep > 0.0F) value = valueStep * Math.round(value / valueStep);
            return value;
        }
    }
}
