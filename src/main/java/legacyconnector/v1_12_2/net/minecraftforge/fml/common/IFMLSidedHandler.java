package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;

/** FML's per-side handler (client or dedicated server), what {@code FMLCommonHandler.getSidedDelegate()} answers. */
public interface IFMLSidedHandler {
    MinecraftServer getServer();

    /** The physical side this handler runs for. */
    default legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side getSide() {
        return FMLCommonHandler.instance().getSide();
    }

    default void haltGame(String message, Throwable exception) {
        throw new RuntimeException(message, exception);
    }

    default void showGuiScreen(Object clientGuiElement) {
    }

    /** Lets the window answer the system while the game's own loop is held up (client only). */
    default void processWindowMessages() {
    }

    /** What is left of a text for this side: a client's font has only some characters, a server keeps everything. */
    default String stripSpecialChars(String message) {
        return message;
    }

    default void queryUser(Object query) {
    }

    /** Lines FML's side adds to the title screen's branding: OptiFine's version, which is not there; a server has none. */
    default java.util.List<String> getAdditionalBrandingInformation() {
        return java.util.List.of();
    }
}
