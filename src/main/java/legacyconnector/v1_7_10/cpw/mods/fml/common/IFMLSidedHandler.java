package legacyconnector.v1_7_10.cpw.mods.fml.common;

import legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer;

/** FML's per-side handler (client or dedicated server), what {@code FMLCommonHandler.getSidedDelegate()} answers. */
public interface IFMLSidedHandler {
    MinecraftServer getServer();

    default void haltGame(String message, Throwable exception) {
        throw new RuntimeException(message, exception);
    }

    default void showGuiScreen(Object clientGuiElement) {
    }

    default void queryUser(Object query) {
    }

    /** What is left of a text for this side: a client's font has only some characters, a server keeps everything. */
    default String stripSpecialChars(String message) {
        return message;
    }

    /** Lines FML's side adds to the title screen's branding: OptiFine's version, which is not there; a server has none. */
    default java.util.List<String> getAdditionalBrandingInformation() {
        return java.util.List.of();
    }
}
