package legacyconnector.v1_7_10.net.minecraft.client.gui;

import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import net.minecraft.network.chat.Component;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** The chat window of the HUD. */
public class GuiNewChat extends Gui {
    public GuiNewChat() {
    }

    /** 1.7.10's constructor (chat replacements construct and install their own window): the modern game's chat stays the one drawn. */
    public GuiNewChat(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc) {
    }

    /**
     * Phantom: 1.7.10's {@code chatLines}, read by reflection (Smart Moving takes its server's control messages out of the chat): a live view of
     * the modern chat's messages, newest first; removing a line removes the message from the modern chat.
     */
    @Deprecated
    public java.util.List<ChatLine> chatLines;

    private static final java.util.List<ChatLine> MCC_LINES = new org.kylebeep.legacyconnector.core.client.ChatLineList<>(() -> {
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        return gui == null ? new java.util.ArrayList<net.minecraft.client.GuiMessage>() : gui.getChat().allMessages;
    }, m -> new ChatLine(m.addedTime(), IChatComponent.mcc$fromModern(m.content()), mcc$idOf(m.signature())),
            l -> new net.minecraft.client.GuiMessage(l.getUpdatedCounter(), mcc$text(l), l.getChatLineID() == 0 ? null : mcc$signature(l.getChatLineID()), net.minecraft.client.GuiMessageTag.system()),
            () -> net.minecraft.client.Minecraft.getInstance().gui.getChat().refreshTrimmedMessages());

    public static java.util.List<ChatLine> mcc$get$chatLines(GuiNewChat chat) {
        return MCC_LINES;
    }

    public static void mcc$set$chatLines(GuiNewChat chat, java.util.List<ChatLine> lines) {
        // the modern chat keeps its own list
    }

    /**
     * Phantom: 1.7.10's second list, the lines as they are wrapped to the window's width, newest first: a live view of the modern chat's. Taking one out
     * or putting one in holds until the chat is wrapped again. A text changed inside its line is not seen by the modern chat.
     */
    @Deprecated
    public java.util.List<ChatLine> field_146253_i;

    private static final java.util.List<ChatLine> MCC_DRAWN = new org.kylebeep.legacyconnector.core.client.ChatLineList<>(() -> {
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        return gui == null ? new java.util.ArrayList<net.minecraft.client.GuiMessage.Line>() : gui.getChat().trimmedMessages;
    }, l -> {
        var text = Component.empty();
        org.kylebeep.legacyconnector.core.client.ChatPieces.of(l.content()).forEach(text::append);
        return new ChatLine(l.addedTime(), IChatComponent.mcc$fromModern(text), 0);
    }, l -> new net.minecraft.client.GuiMessage.Line(l.getUpdatedCounter(), mcc$text(l).getVisualOrderText(), null, true), () -> {});

    public static java.util.List<ChatLine> mcc$get$field_146253_i(GuiNewChat chat) {
        return MCC_DRAWN;
    }

    public static void mcc$set$field_146253_i(GuiNewChat chat, java.util.List<ChatLine> lines) {
        // the modern chat keeps its own list
    }

    private static Component mcc$text(ChatLine line) {
        return line.getChatComponent() == null ? Component.empty() : mcc$line(line.getChatComponent());
    }

    /** Phantom: the history the arrow keys walk through, see {@link #getSentMessages}. */
    @Deprecated
    public java.util.List sentMessages;

    public static java.util.List mcc$get$sentMessages(GuiNewChat chat) {
        return chat.getSentMessages();
    }

    /** A chat replacement hands the old window's history to its own: the lines become the modern chat's history. */
    public static void mcc$set$sentMessages(GuiNewChat chat, java.util.List messages) {
        java.util.List now = chat.getSentMessages();
        if (messages == null || messages == now) return;
        java.util.List copy = new java.util.ArrayList(messages);
        now.clear();
        now.addAll(copy);
    }

    /**
     * The lines of the chat window, newest first as in 1.7.10's {@code chatLines}: a snapshot of the modern chat's messages (the tick they
     * were added, the text, no id).
     */
    public java.util.List<ChatLine> mcc$chatLines() {
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        java.util.List<ChatLine> out = new java.util.ArrayList<>();
        if (gui == null) return out;
        for (var message : gui.getChat().allMessages) out.add(new ChatLine(message.addedTime(), IChatComponent.mcc$fromModern(message.content()), mcc$idOf(message.signature())));
        return out;
    }

    /**
     * The piece of text under the mouse ({@code mouseX}/{@code mouseY} in window pixels, y from the bottom as {@code Mouse.getY} gives it): its words
     * on that line behind the codes of its style, as 1.7.10 kept them, with its click and hover events; null when the pointer is not over chat text.
     * Neighbouring pieces that look and act the same are one piece here. Mods use it to make links in chat
     * clickable or to show a hand cursor over them.
     */
    public IChatComponent getChatComponent(int mouseX, int mouseY) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.gui == null) return null;
        double scale = Math.max(1.0D, mc.getWindow().getGuiScale());
        return mcc$piece(org.kylebeep.legacyconnector.core.client.ChatPieces.under(mouseX / scale, mc.getWindow().getGuiScaledHeight() - mouseY / scale));
    }

    static IChatComponent mcc$piece(Component piece) {
        if (piece == null) return null;
        var style = legacyconnector.v1_7_10.net.minecraft.util.ChatStyle.mcc$of(piece.getStyle());
        return new legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText(style.getFormattingCode() + piece.getString()).setChatStyle(style);
    }

    public void printChatMessage(IChatComponent message) {
        mcc$print(message, 0);
    }

    private static void mcc$print(IChatComponent message, int id) {
        if (message == null) return;
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        if (gui == null) {
            // mods report problems while loading, before the HUD exists
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Chat").info("[chat] {}", message.getUnformattedText());
            return;
        }
        Component text = mcc$line(message);
        if (id == 0) gui.getChat().addMessage(text);
        else gui.getChat().addMessage(text, mcc$signature(id), net.minecraft.client.GuiMessageTag.system());
    }

    static Component mcc$line(IChatComponent message) {
        return legacyconnector.v1_7_10.net.minecraft.util.ChatComponentStyle.mcc$line(message);
    }

    /** 1.6.4: prints the translated, formatted message for a language key. */
    public void addTranslatedMessage(String key, Object... args) {
        printChatMessage(new legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText(
                legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocalFormatted(key, args)));
    }

    /** Prints a line that takes the place of the earlier line with the same id (0: an ordinary line). */
    public void printChatMessageWithOptionalDeletion(IChatComponent message, int id) {
        if (id == 0) {
            printChatMessage(message);
            return;
        }
        deleteChatLine(id);
        mcc$print(message, id);
    }

    /** The ids of printed lines as message signatures: the modern chat deletes a line by its signature. */
    private static final java.util.Map<Integer, net.minecraft.network.chat.MessageSignature> MCC_SIGNATURES = new java.util.concurrent.ConcurrentHashMap<>();

    static net.minecraft.network.chat.MessageSignature mcc$signature(int id) {
        return MCC_SIGNATURES.computeIfAbsent(id, i -> {
            byte[] bytes = new byte[256];
            java.nio.ByteBuffer.wrap(bytes).putLong(0x4C4547414359L).putInt(i).putInt(1710); // never a real signature, nor one of another legacy version
            return new net.minecraft.network.chat.MessageSignature(bytes);
        });
    }

    /** The id a 1.7.10 mod printed the line with, 0 for any other line. */
    static int mcc$idOf(net.minecraft.network.chat.MessageSignature signature) {
        if (signature == null || signature.bytes().length < 16) return 0;
        var bytes = java.nio.ByteBuffer.wrap(signature.bytes());
        return bytes.getLong(0) == 0x4C4547414359L && bytes.getInt(12) == 1710 ? bytes.getInt(8) : 0;
    }

    public void clearChatMessages() {
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        if (gui != null) gui.getChat().clearMessages(false);
    }

    public boolean getChatOpen() {
        return net.minecraft.client.Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.ChatScreen || mcc$legacyChatOpen();
    }

    /** Whether the open screen is a mod's own chat screen (the modern chat then shows its history and answers clicks, as for the game's). */
    public static boolean mcc$legacyChatOpen() {
        return net.minecraft.client.Minecraft.getInstance().screen instanceof org.kylebeep.legacyconnector.v1_7_10.client.LegacyScreen ls && ls.legacy() instanceof GuiChat;
    }

    public void addToSentMessages(String message) {
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        if (gui != null) gui.getChat().addRecentChat(message);
    }

    /** Takes the line printed with that id out of the chat. */
    public void deleteChatLine(int id) {
        var signature = MCC_SIGNATURES.get(id);
        if (signature == null) return;
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        if (gui == null) return;
        // removed, not replaced: the modern deleteMessage leaves a "deleted by the server" line for a second and marks young messages only later
        if (gui.getChat().allMessages.removeIf(m -> signature.equals(m.signature()))) gui.getChat().refreshTrimmedMessages();
    }

    /** The lines the player sent (oldest first): the modern chat's recent-message list, live. */
    public java.util.List getSentMessages() {
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        return gui == null ? new java.util.ArrayList() : gui.getChat().getRecentChat();
    }

    /** Draws the chat window into the active GUI (mods that replace the chat screen draw it themselves). */
    public void drawChat(int updateCounter) {
        var gui = RenderContext.gui();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (gui == null || mc.gui == null) return;
        var window = mc.getWindow();
        int mouseX = (int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / Math.max(1, window.getScreenWidth()));
        int mouseY = (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / Math.max(1, window.getScreenHeight()));
        gui.pose().pushPose();
        // 1.7.10 drew from the top of the chat box at the origin the HUD set up (bottom left, 48 pixels up); modern draws at the screen bottom
        gui.pose().translate(0.0F, -(gui.guiHeight() - 48.0F), 0.0F);
        mc.gui.getChat().render(gui, updateCounter, mouseX, mouseY, getChatOpen());
        gui.pose().popPose();
    }

    public void resetScroll() {
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        if (gui != null) gui.getChat().resetChatScroll();
    }

    public void scroll(int lines) {
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        if (gui != null) gui.getChat().scrollChat(lines);
    }

    public void refreshChat() {
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        if (gui != null) gui.getChat().rescaleChat();
    }

    public int getChatWidth() {
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        return gui == null ? 320 : gui.getChat().getWidth();
    }

    public int getChatHeight() {
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        return gui == null ? 180 : gui.getChat().getHeight();
    }

    public float getChatScale() {
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        return gui == null ? 1.0F : (float) gui.getChat().getScale();
    }

    public int getLineCount() {
        var gui = net.minecraft.client.Minecraft.getInstance().gui;
        return gui == null ? 10 : gui.getChat().getLinesPerPage();
    }

    public static int calculateChatboxWidth(float setting) {
        return net.minecraft.client.gui.components.ChatComponent.getWidth(setting);
    }

    public static int calculateChatboxHeight(float setting) {
        return net.minecraft.client.gui.components.ChatComponent.getHeight(setting);
    }

    /** Phantom: the game. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc;

    public static legacyconnector.v1_7_10.net.minecraft.client.Minecraft mcc$get$mc(GuiNewChat e) {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
    }

    private static final org.apache.logging.log4j.Logger logger = org.apache.logging.log4j.LogManager.getLogger();

    /** The line as the chat shows it: without its colours when the player turned them off. */
    private String formatColors(String line) {
        var settings = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
        return legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$chatColours(settings) ? line
                : legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(line);
    }
}
