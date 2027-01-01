package legacyconnector.v1_7_10.net.minecraft.client.gui;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.event.ClickEvent;

/**
 * 1.7.10's chat input line. Displaying a plain GuiChat opens the modern chat screen (see ClientGui); mods' subclasses (a
 * map's chat overlay) run this implementation: the input field at the bottom, sent-message history, Enter sends the line
 * (client commands first).
 */
public class GuiChat extends GuiScreen implements GuiYesNoCallback {
    protected String defaultInputFieldText = "";
    protected GuiTextField inputField;
    private String historyBuffer = "";
    private int sentHistoryCursor = -1;
    /** The link the open question is about. */
    private java.net.URI clickedURI;

    public GuiChat() {
    }

    public GuiChat(String defaultText) {
        this.defaultInputFieldText = defaultText;
    }

    public String mcc$defaultText() {
        return defaultInputFieldText;
    }

    @Override
    public void initGui() {
        sentHistoryCursor = mc.ingameGUI.getChatGUI().getSentMessages().size();
        inputField = new GuiTextField(fontRendererObj, 4, height - 12, width - 4, 12);
        inputField.setMaxStringLength(256);
        inputField.setEnableBackgroundDrawing(false);
        inputField.setFocused(true);
        inputField.setText(defaultInputFieldText);
        inputField.setCanLoseFocus(false);
    }

    @Override
    public void onGuiClosed() {
        mc.ingameGUI.getChatGUI().resetScroll();
    }

    @Override
    public void updateScreen() {
        if (inputField != null) inputField.updateCursorCounter();
    }

    @Override
    protected void keyTyped(char c, int keyCode) {
        if (keyCode == 1) {
            mc.displayGuiScreen(null);
        } else if (keyCode == 28 || keyCode == 156) {
            String line = inputField.getText().trim();
            if (!line.isEmpty()) func_146403_a(line);
            mc.displayGuiScreen(null);
        } else if (keyCode == 200) {
            getSentHistory(-1);
        } else if (keyCode == 208) {
            getSentHistory(1);
        } else {
            inputField.textboxKeyTyped(c, keyCode);
        }
    }

    /** Sends a line typed into the chat: a client command if one matches, else to the server. */
    /** The SRG name of {@link #submitChatMessage} (1.7.10's mappings name it {@code submitChatMessage}); shim code still calls this one. */
    public void func_146403_a(String line) {
        submitChatMessage(line);
    }

    public void submitChatMessage(String line) {
        mc.ingameGUI.getChatGUI().addToSentMessages(line);
        var player = Minecraft.mcc$get$thePlayer(mc);
        if (player == null) return;
        if (legacyconnector.v1_7_10.net.minecraftforge.client.ClientCommandHandler.instance.executeCommand(player, line) != 0) return;
        org.kylebeep.legacyconnector.v1_7_10.client.ClientNetwork1710.typed(() -> player.sendChatMessage(line));
    }

    /** Moves through the sent messages (-1 older, 1 newer), keeping what was being typed. */
    public void getSentHistory(int step) {
        List sent = mc.ingameGUI.getChatGUI().getSentMessages();
        int target = Math.max(0, Math.min(sent.size(), sentHistoryCursor + step));
        if (target == sentHistoryCursor) return;
        if (target == sent.size()) {
            sentHistoryCursor = target;
            inputField.setText(historyBuffer);
        } else {
            if (sentHistoryCursor == sent.size()) historyBuffer = inputField.getText();
            inputField.setText(String.valueOf(sent.get(target)));
            sentHistoryCursor = target;
        }
    }

    /** A click on a link in the chat follows it; any other goes to the input field and the buttons. */
    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0 && Minecraft.mcc$get$gameSettings(mc).getOptionOrdinalValue(legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.Options.CHAT_LINKS)) {
            var part = mc.ingameGUI.getChatGUI().getChatComponent(legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getX(), legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getY());
            var click = part == null ? null : part.getChatStyle().getChatClickEvent();
            if (click != null) {
                if (isShiftKeyDown()) inputField.writeText(part.getUnformattedTextForChat());
                else mcc$follow(click);
                return;
            }
        }
        if (inputField != null) inputField.mouseClicked(mouseX, mouseY, button);
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawRect(2, height - 14, width - 2, height - 2, Integer.MIN_VALUE);
        if (inputField != null) inputField.drawTextBox();
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void mcc$follow(ClickEvent click) {
        var action = click.getAction(); // no switch: mods add actions of their own to the enum
        if (action == ClickEvent.Action.OPEN_URL) {
            try {
                var link = new java.net.URI(click.getValue());
                String scheme = link.getScheme() == null ? "" : link.getScheme().toLowerCase(java.util.Locale.ROOT);
                if (!scheme.equals("http") && !scheme.equals("https")) throw new java.net.URISyntaxException(click.getValue(), "Unsupported protocol: " + scheme);
                if (Minecraft.mcc$get$gameSettings(mc).getOptionOrdinalValue(legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.Options.CHAT_LINKS_PROMPT)) {
                    clickedURI = link;
                    mc.displayGuiScreen(new GuiConfirmOpenLink((GuiYesNoCallback) this, click.getValue(), 0, false));
                } else {
                    mcc$open(link);
                }
            } catch (java.net.URISyntaxException e) {
                mcc$log().error("Can't open url for {}", click, e);
            }
        } else if (action == ClickEvent.Action.OPEN_FILE) {
            mcc$open(new java.io.File(click.getValue()).toURI());
        } else if (action == ClickEvent.Action.SUGGEST_COMMAND) {
            inputField.setText(click.getValue());
        } else if (action == ClickEvent.Action.RUN_COMMAND) {
            func_146403_a(click.getValue());
        } else {
            mcc$log().error("Don't know how to handle {}", click);
        }
    }

    /** Opens a link with the system; a test notes it instead. */
    public void mcc$open(java.net.URI link) {
        net.minecraft.Util.getPlatform().openUri(link);
    }

    private static org.slf4j.Logger mcc$log() {
        return org.slf4j.LoggerFactory.getLogger("LegacyConnector/Chat");
    }

    /** The answer to the question about a clicked link (id 0): opens it when confirmed and comes back to the chat. */
    @Override
    public void confirmClicked(boolean result, int id) {
        if (id != 0) return;
        var link = clickedURI;
        clickedURI = null;
        if (result && link != null) mcc$open(link);
        mc.displayGuiScreen(this);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    /** The kinds of links a click on the chat opens. */
    private static final java.util.Set supportedProtocols = com.google.common.collect.Sets.newHashSet("http", "https");
}
