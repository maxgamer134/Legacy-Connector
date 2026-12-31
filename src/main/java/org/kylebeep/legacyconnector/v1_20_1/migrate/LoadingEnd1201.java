package org.kylebeep.legacyconnector.v1_20_1.migrate;

/**
 * Forge's {@code ClientModLoader.completeModLoading()} told the game whether it had put up a screen with the errors or warnings of the loading; NeoForge's
 * takes what the game does next and answers that, or a task of its own which puts the screen up.
 */
public final class LoadingEnd1201 {
    private static final String LOADER = "net.neoforged.neoforge.client.loading.ClientModLoader";

    private LoadingEnd1201() {}

    /** Whether the answer is the loader's own task; false before there is one (a hook at the head). */
    public static Object hasScreen(Object next) {
        return next != null && next.getClass().getName().startsWith(LOADER);
    }

    /** A mod's answer: true is a screen it takes care of, so the game opens none; false is the title screen without the loader's. */
    public static Object next(Object screen, Object next) {
        boolean shown = (Boolean) hasScreen(next);
        if (Boolean.TRUE.equals(screen)) return shown ? next : (Runnable) () -> {};
        return next != null && !shown ? next : (Runnable) Client::title;
    }

    private static final class Client {
        static void title() {
            net.minecraft.client.Minecraft.getInstance().setScreen(new net.minecraft.client.gui.screens.TitleScreen(true));
        }
    }
}
