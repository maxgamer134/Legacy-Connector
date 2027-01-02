package legacyconnector.v1_12_2.net.minecraftforge.fml.client;

/**
 * FML's loading splash. Mods paused it to show their own windows or use the GL context while loading; the modern game's loading
 * overlay needs neither, so pausing and resuming do nothing. Its colours are read from {@code config/splash.properties} (mods draw their own bars in
 * them); the splash itself is not drawn.
 */
public class SplashProgress {
    // FML's splash state, read by reflection by mods that draw their own loading screen: the splash thread never runs here
    // (enabled false, no thread, done), and its lock and GL mutex are free, so such mods take their non-splash path or draw unhindered.
    private static final java.util.concurrent.locks.Lock lock = new java.util.concurrent.locks.ReentrantLock(true);
    static final java.util.concurrent.Semaphore mutex = new java.util.concurrent.Semaphore(1);
    private static volatile boolean pause = false;
    private static volatile boolean done = true;
    private static Thread thread;
    private static volatile Throwable threadError;
    private static boolean enabled = false;
    private static boolean rotate = false;
    private static int logoOffset;
    private static int backgroundColor = 0xFFFFFF;
    private static int fontColor = 0x000000;
    private static int barBorderColor = 0xC0C0C0;
    private static int barColor = 0xCB3D35;
    private static int barBackgroundColor = 0xFFFFFF;
    private static boolean showMemory = true;
    private static int memoryGoodColor = 0x78CB34;
    private static int memoryWarnColor = 0xE6E84A;
    private static int memoryLowColor = 0xE42F2F;

    public static void pause() {
    }

    public static void resume() {
    }

    private static java.util.Properties config;

    private static String getString(String name, String def) {
        String value = config.getProperty(name, def);
        config.setProperty(name, value);
        return value;
    }

    private static boolean getBool(String name, boolean def) {
        return Boolean.parseBoolean(getString(name, Boolean.toString(def)));
    }

    private static int getInt(String name, int def) {
        return Integer.decode(getString(name, Integer.toString(def)));
    }

    private static int getHex(String name, int def) {
        int colour = Integer.decode(getString(name, "0x" + Integer.toString(def, 16).toUpperCase(java.util.Locale.ROOT)));
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.material( // coremod hook site (no-op unless listed)
                org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.SPLASH_COLOUR, name, colour);
    }

    /** Reads the settings as FML did when the game started, and writes the file with those it did not have. */
    public static void start() {
        mcc$read(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("config").resolve("splash.properties"));
    }

    static void mcc$read(java.nio.file.Path file) {
        config = new java.util.Properties();
        // a byte that is no UTF-8 is a strange letter, as it was for FML's reader, and no reason to lose the file
        try (var in = new java.io.InputStreamReader(java.nio.file.Files.newInputStream(file), java.nio.charset.StandardCharsets.UTF_8)) {
            config.load(in);
        } catch (java.io.IOException | IllegalArgumentException e) {
            // none yet: it is written below
        }
        Object before = config.clone();
        getBool("enabled", true); // "enabled" the field stays false: nothing is drawn
        rotate = getBool("rotate", false);
        showMemory = getBool("showMemory", true);
        logoOffset = getInt("logoOffset", 0);
        backgroundColor = getHex("background", 0xFFFFFF);
        fontColor = getHex("font", 0x000000);
        barBorderColor = getHex("barBorder", 0xC0C0C0);
        barColor = getHex("bar", 0xCB3D35);
        barBackgroundColor = getHex("barBackground", 0xFFFFFF);
        memoryGoodColor = getHex("memoryGood", 0x78CB34);
        memoryWarnColor = getHex("memoryWarn", 0xE6E84A);
        memoryLowColor = getHex("memoryLow", 0xE42F2F);
        getString("fontTexture", "textures/font/ascii.png");
        getString("forgeTexture", "fml:textures/gui/forge.png");
        getString("resourcePackPath", "resources");
        if (config.equals(before)) return;
        try {
            java.nio.file.Files.createDirectories(file.getParent());
            try (var out = java.nio.file.Files.newBufferedWriter(file)) {
                config.store(out, "Splash screen properties");
            }
        } catch (java.io.IOException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Splash").warn("Could not save the splash.properties file", e);
        }
    }

    /** 1.8: the Mojang screen vanilla showed while loading, when the splash is off. The modern loading overlay is on the screen all that time. */
    public static void drawVanillaScreen(legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager renderEngine)
            throws legacyconnector.v1_12_2.org.lwjgl.LWJGLException {
    }

    public static void finish() {
    }

    public static int getMaxTextureSize() {
        return com.mojang.blaze3d.systems.RenderSystem.maxSupportedTextureSize();
    }
}
