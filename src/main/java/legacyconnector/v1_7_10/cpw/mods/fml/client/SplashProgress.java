package legacyconnector.v1_7_10.cpw.mods.fml.client;

/** FML's loading screen. Its thread never runs here, as with {@code splash.properties} set to {@code enabled=false}: there is nothing to pause. */
public class SplashProgress {
    private SplashProgress() {
    }

    public static int getMaxTextureSize() {
        return com.mojang.blaze3d.systems.RenderSystem.maxSupportedTextureSize();
    }

    public static void start() {
    }

    public static void pause() {
    }

    public static void resume() {
    }

    public static void finish() {
    }
}
