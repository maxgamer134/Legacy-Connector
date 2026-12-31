package legacyconnector.v1_7_10.cpw.mods.fml.client;

/** Thrown by a mod to show its own error screen when loading fails; the layer reports it like any load failure. */
public abstract class CustomModLoadingErrorDisplayException extends legacyconnector.v1_7_10.cpw.mods.fml.common.EnhancedRuntimeException implements legacyconnector.v1_7_10.cpw.mods.fml.common.IFMLHandledException {
    public CustomModLoadingErrorDisplayException() {
    }

    public CustomModLoadingErrorDisplayException(String message, Throwable cause) {
        super(message, cause);
    }

    public abstract void initGui(legacyconnector.v1_7_10.net.minecraft.client.gui.GuiErrorScreen screen, legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer font);

    public abstract void drawScreen(legacyconnector.v1_7_10.net.minecraft.client.gui.GuiErrorScreen screen, legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer font,
            int mouseX, int mouseY, float partialTicks);

    /** The readable part of the report is the error screen itself. */
    @Override
    public void printStackTrace(WrappedPrintStream stream) {
    }
}
