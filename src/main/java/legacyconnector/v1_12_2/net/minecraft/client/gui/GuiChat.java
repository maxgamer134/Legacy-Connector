package legacyconnector.v1_12_2.net.minecraft.client.gui;

import java.io.IOException;

/**
 * The chat input. Displayed as itself it is the modern chat screen with the default text (every modern chat feature, the game's own
 * screen). A mod's subclass (a chat drawn over the mod's own screen, such as a map's) is shown as the legacy screen it is, so 1.12.2's own
 * chat runs under it: the input line, sent-message history (up and down), tab completion, page up and down and the wheel scrolling the
 * chat, clicks and hovers on chat components, and Enter sending the message.
 */
public class GuiChat extends GuiScreen implements legacyconnector.v1_12_2.net.minecraft.util.ITabCompleter {
    private String historyBuffer = "";
    private int sentHistoryCursor = -1;
    private ChatTabCompleter tabCompleter;
    protected GuiTextField inputField;
    private String defaultInputFieldText = "";

    public GuiChat() {
    }

    public GuiChat(String defaultText) {
        this.defaultInputFieldText = defaultText == null ? "" : defaultText;
    }

    public String mcc$defaultText() {
        return defaultInputFieldText;
    }

    private GuiNewChat chat() {
        return mc != null && mc.ingameGUI != null ? mc.ingameGUI.getChatGUI() : GuiNewChat.mcc$INSTANCE;
    }

    @Override
    public void initGui() {
        this.sentHistoryCursor = chat().getSentMessages().size();
        this.inputField = new GuiTextField(0, this.fontRenderer, 4, this.height - 12, this.width - 4, 12);
        this.inputField.setMaxStringLength(256);
        this.inputField.setEnableBackgroundDrawing(false);
        this.inputField.setFocused(true);
        this.inputField.setText(this.defaultInputFieldText);
        this.inputField.setCanLoseFocus(false);
        this.tabCompleter = new ChatTabCompleter(this.inputField);
    }

    @Override
    public void onGuiClosed() {
        chat().resetScroll();
    }

    @Override
    public void updateScreen() {
        if (inputField != null) inputField.updateCursorCounter();
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (inputField == null || tabCompleter == null) {
            super.keyTyped(typedChar, keyCode);
            return;
        }
        tabCompleter.resetRequested();
        if (keyCode == 15) tabCompleter.complete();
        else tabCompleter.resetDidComplete();
        if (keyCode == 1) {
            mc.displayGuiScreen(null);
        } else if (keyCode != 28 && keyCode != 156) {
            if (keyCode == 200) getSentHistory(-1);
            else if (keyCode == 208) getSentHistory(1);
            else if (keyCode == 201) chat().scroll(chat().getLineCount() - 1);
            else if (keyCode == 209) chat().scroll(-chat().getLineCount() + 1);
            else inputField.textboxKeyTyped(typedChar, keyCode);
        } else {
            String s = inputField.getText().trim();
            if (!s.isEmpty()) sendChatMessage(s);
            mc.displayGuiScreen(null);
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int i = legacyconnector.v1_12_2.org.lwjgl.input.Mouse.getEventDWheel();
        if (i != 0) {
            if (i > 1) i = 1;
            if (i < -1) i = -1;
            if (!isShiftKeyDown()) i *= 7;
            chat().scroll(i);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (mouseButton == 0) {
            var component = chat().getChatComponent(legacyconnector.v1_12_2.org.lwjgl.input.Mouse.getX(), legacyconnector.v1_12_2.org.lwjgl.input.Mouse.getY());
            if (component != null && handleComponentClick(component)) return;
        }
        if (inputField != null) inputField.mouseClicked(mouseX, mouseY, mouseButton);
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    /** Replaces the input text, or types it at the cursor. */
    protected void setText(String newChatText, boolean shouldOverwrite) {
        if (inputField == null) return;
        if (shouldOverwrite) inputField.setText(newChatText);
        else inputField.writeText(newChatText);
    }

    /** Moves through the sent messages; past the newest one the text typed before is back. */
    public void getSentHistory(int msgPos) {
        if (inputField == null) return;
        var sent = chat().getSentMessages();
        int j = sent.size();
        int i = Math.max(0, Math.min(j, sentHistoryCursor + msgPos));
        if (i == sentHistoryCursor) return;
        if (i == j) {
            sentHistoryCursor = j;
            inputField.setText(historyBuffer);
        } else {
            if (sentHistoryCursor == j) historyBuffer = inputField.getText();
            inputField.setText(sent.get(i));
            sentHistoryCursor = i;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (inputField != null) {
            drawRect(2, this.height - 14, this.width - 2, this.height - 2, Integer.MIN_VALUE);
            inputField.drawTextBox();
        }
        var component = chat().getChatComponent(legacyconnector.v1_12_2.org.lwjgl.input.Mouse.getX(), legacyconnector.v1_12_2.org.lwjgl.input.Mouse.getY());
        if (component != null && component.getStyle().getHoverEvent() != null) handleComponentHover(component, mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    /** The completions the server sent for the text before the cursor. */
    public void setCompletions(String... newCompletions) {
        if (tabCompleter != null) tabCompleter.setCompletions(newCompletions);
    }

    /** The chat's Tab completion; the block the player looks at is the target of block-position arguments. */
    public static class ChatTabCompleter extends legacyconnector.v1_12_2.net.minecraft.util.TabCompleter {
        private final legacyconnector.v1_12_2.net.minecraft.client.Minecraft client = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();

        public ChatTabCompleter(GuiTextField p_i46749_1_) {
            super(p_i46749_1_, false);
        }

        @Override
        public void complete() {
            super.complete();
            if (completions.size() > 1) {
                StringBuilder sb = new StringBuilder();
                for (String s : completions) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(s);
                }
                net.minecraft.client.Minecraft.getInstance().gui.getChat().addMessage(net.minecraft.network.chat.Component.literal(sb.toString()));
            }
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos getTargetBlockPos() {
            var hit = net.minecraft.client.Minecraft.getInstance().hitResult;
            if (hit instanceof net.minecraft.world.phys.BlockHitResult b && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
                return legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(b.getBlockPos());
            }
            return null;
        }
    }
}
