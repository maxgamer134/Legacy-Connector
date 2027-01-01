package legacyconnector.v1_12_2.net.minecraft.client.gui;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;

/**
 * The chat window as a view over the modern chat. Messages a mod prints with an id replace the earlier message with that id (1.12's
 * {@code printChatMessageWithOptionalDeletion}); the id becomes a message signature of the modern chat, which deletes by signature.
 */
public class GuiNewChat extends Gui {
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger();
    public static final GuiNewChat mcc$INSTANCE = new GuiNewChat(null);
    private static final java.util.Map<Integer, net.minecraft.network.chat.MessageSignature> SIGNATURES = new java.util.concurrent.ConcurrentHashMap<>();

    public GuiNewChat(Minecraft mcIn) {
        // a live view of the modern chat's lines, for mods that read the field by reflection or a method handle (Quark's chat item symbols);
        // set by reflection: shim code never touches a mimicked field directly
        try {
            for (String name : new String[] {"drawnChatLines", "chatLines"}) {
                var field = GuiNewChat.class.getDeclaredField(name);
                field.setAccessible(true);
                field.set(this, name.equals("chatLines") ? Lists.LINES : Lists.DRAWN);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // the accessor still answers translated code
        }
    }

    /** Phantom: the client ({@link #mcc$get$mc}). */
    @Deprecated
    private Minecraft mc;

    public static Minecraft mcc$get$mc(GuiNewChat chat) {
        return Minecraft.getMinecraft();
    }

    private static net.minecraft.client.gui.components.ChatComponent chat() {
        return net.minecraft.client.Minecraft.getInstance().gui.getChat();
    }

    private static net.minecraft.network.chat.MessageSignature signature(int id) {
        return SIGNATURES.computeIfAbsent(id, i -> {
            byte[] bytes = new byte[256];
            java.nio.ByteBuffer.wrap(bytes).putLong(0x4C4547414359L).putInt(i); // "LEGACY" + the id: never a real signature
            return new net.minecraft.network.chat.MessageSignature(bytes);
        });
    }

    /** The id a 1.12.2 mod printed the line with, 0 for any other line. */
    static int idOf(net.minecraft.network.chat.MessageSignature signature) {
        if (signature == null || signature.bytes().length < 16) return 0;
        var bytes = java.nio.ByteBuffer.wrap(signature.bytes());
        return bytes.getLong(0) == 0x4C4547414359L && bytes.getInt(12) == 0 ? bytes.getInt(8) : 0;
    }

    public void printChatMessage(ITextComponent chatComponent) {
        printChatMessageWithOptionalDeletion(chatComponent, 0);
    }

    public void printChatMessageWithOptionalDeletion(ITextComponent chatComponent, int chatLineId) {
        if (chatLineId == 0 && chatComponent != null && org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.passOn(chatComponent)) return;
        if (chatComponent == null || net.minecraft.client.Minecraft.getInstance().gui == null) return; // before the HUD exists
        setChatLine(chatComponent, chatLineId, net.minecraft.client.Minecraft.getInstance().gui.getGuiTicks(), false);
    }

    /**
     * Puts a message into the chat as arrived at the given HUD tick (its age, by which it fades), in place of the one with the same id;
     * {@code displayOnly} only wraps it into the lines shown, for messages the chat has already.
     */
    private void setChatLine(ITextComponent chatComponent, int chatLineId, int updateCounter, boolean displayOnly) {
        if (chatLineId != 0) deleteChatLine(chatLineId);
        var signature = chatLineId == 0 ? null : signature(chatLineId);
        if (!displayOnly && updateCounter == net.minecraft.client.Minecraft.getInstance().gui.getGuiTicks()) {
            org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.gamePart(() -> {
                if (signature == null) chat().addMessage(chatComponent.mcc$modern());
                else chat().addMessage(chatComponent.mcc$modern(), signature, net.minecraft.client.GuiMessageTag.system());
            });
            return;
        }
        var message = new net.minecraft.client.GuiMessage(updateCounter, chatComponent.mcc$modern(), signature, net.minecraft.client.GuiMessageTag.system());
        mcc$add("addMessageToDisplayQueue", message);
        if (!displayOnly) mcc$add("addMessageToQueue", message);
    }

    /** One of the modern chat's two private lists of messages. */
    private static void mcc$add(String method, net.minecraft.client.GuiMessage message) {
        try {
            var m = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredMethod(method, net.minecraft.client.GuiMessage.class);
            m.setAccessible(true);
            org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.gamePart(() -> {
                try {
                    m.invoke(chat(), message);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("The chat did not take a message", e);
                }
            });
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The chat has no " + method, e);
        }
    }

    public void deleteChatLine(int id) {
        org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.settle();
        var sig = SIGNATURES.get(id);
        if (sig != null) chat().deleteMessage(sig);
    }

    public void clearChatMessages(boolean clearSentMsgHistory) {
        org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.gamePart(() -> chat().clearMessages(clearSentMsgHistory));
    }

    public void refreshChat() {
        org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.gamePart(() -> chat().rescaleChat());
    }

    public java.util.List<String> getSentMessages() {
        return chat().getRecentChat().stream().toList();
    }

    public void addToSentMessages(String message) {
        org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.gamePart(() -> chat().addRecentChat(message));
    }

    public void resetScroll() {
        org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.gamePart(() -> chat().resetChatScroll());
    }

    public void scroll(int amount) {
        org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.gamePart(() -> chat().scrollChat(amount));
    }

    /** Whether a chat screen is open: the game's own, or a mod's chat screen (a {@link GuiChat} subclass shown as a legacy screen). */
    public boolean getChatOpen() {
        var screen = net.minecraft.client.Minecraft.getInstance().screen;
        return screen instanceof net.minecraft.client.gui.screens.ChatScreen || mcc$legacyChatOpen();
    }

    /** Whether the open screen is a mod's own chat screen (the modern chat then shows its history and answers clicks, as for the game's). */
    public static boolean mcc$legacyChatOpen() {
        return net.minecraft.client.Minecraft.getInstance().screen instanceof org.kylebeep.legacyconnector.v1_12_2.client.LegacyScreen1122 ls
                && ls.legacy() instanceof GuiChat;
    }

    /**
     * The piece of text under the mouse, its words on that line behind the codes of its style as 1.12 kept them; the mouse in the window's pixels from the bottom left (1.12's {@code Mouse.getX()/getY()}), or null: only
     * while the chat is open, as in 1.12.
     */
    public ITextComponent getChatComponent(int mouseX, int mouseY) {
        if (!getChatOpen()) return null;
        var window = net.minecraft.client.Minecraft.getInstance().getWindow();
        if (window.getWidth() <= 0 || window.getHeight() <= 0) return null;
        double x = mouseX * (double) window.getGuiScaledWidth() / window.getWidth();
        double y = (window.getHeight() - 1 - mouseY) * (double) window.getGuiScaledHeight() / window.getHeight();
        return mcc$piece(org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.gamePart(() -> org.kylebeep.legacyconnector.core.client.ChatPieces.under(x, y)));
    }

    static ITextComponent mcc$piece(net.minecraft.network.chat.Component piece) {
        if (piece == null) return null;
        var style = org.kylebeep.legacyconnector.v1_12_2.bridge.Texts1122.legacy(piece).getStyle();
        return new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(style.getFormattingCode() + piece.getString()).setStyle(style);
    }

    public int getChatWidth() {
        return chat().getWidth();
    }

    public int getChatHeight() {
        return chat().getHeight();
    }

    /** The width in pixels for a chat width setting of 0 to 1: 40 to 320. */
    public static int calculateChatboxWidth(float scale) {
        return legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(scale * 280.0F + 40.0F);
    }

    /** The height in pixels for a chat height setting of 0 to 1: 20 to 180. */
    public static int calculateChatboxHeight(float scale) {
        return legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(scale * 160.0F + 20.0F);
    }

    public float getChatScale() {
        return (float) chat().getScale();
    }

    public int getLineCount() {
        return org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.gamePart(() -> chat().getLinesPerPage());
    }

    // ------------------------------------------------------------------ 1.12 fields over the modern chat

    /** Phantom: the wrapped lines shown, newest first (a live view of the modern chat's lines). */
    @Deprecated
    public java.util.List<ChatLine> drawnChatLines;
    /** Phantom: the chat was scrolled up and a message arrived since. */
    @Deprecated
    public boolean isScrolled;
    /** Phantom: how many lines the chat is scrolled up. */
    @Deprecated
    public int scrollPos;

    private static Class<?> chatClass() {
        return net.minecraft.client.gui.components.ChatComponent.class;
    }

    /** Phantom: the received messages, newest first, unwrapped (a live view of the modern chat's messages). */
    @Deprecated
    public java.util.List<ChatLine> chatLines;

    /** Apart from the window: the first window is made before the statics that follow it. */
    private static final class Lists {
        static final java.util.List<ChatLine> LINES = new org.kylebeep.legacyconnector.core.client.ChatLineList<>(() -> {
            org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.settle();
            var gui = net.minecraft.client.Minecraft.getInstance().gui;
            return gui == null ? new java.util.ArrayList<net.minecraft.client.GuiMessage>() : gui.getChat().allMessages;
        }, m -> new ChatLine(m.addedTime(), org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.legacy(m.content()), idOf(m.signature())),
                l -> new net.minecraft.client.GuiMessage(l.getUpdatedCounter(), mcc$text(l), l.getChatLineID() == 0 ? null : signature(l.getChatLineID()), net.minecraft.client.GuiMessageTag.system()),
                () -> net.minecraft.client.Minecraft.getInstance().gui.getChat().refreshTrimmedMessages());

        static final java.util.List<ChatLine> DRAWN = new org.kylebeep.legacyconnector.core.client.ChatLineList<>(() -> {
            org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.settle();
            var gui = net.minecraft.client.Minecraft.getInstance().gui;
            return gui == null ? new java.util.ArrayList<net.minecraft.client.GuiMessage.Line>() : gui.getChat().trimmedMessages;
        }, l -> new ChatLine(l.addedTime(), org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.legacy(org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.component(l.content())), 0),
                l -> new net.minecraft.client.GuiMessage.Line(l.getUpdatedCounter(), mcc$text(l).getVisualOrderText(), null, true), () -> {});
    }

    private static net.minecraft.network.chat.Component mcc$text(ChatLine line) {
        return line.getChatComponent() == null ? net.minecraft.network.chat.Component.empty() : line.getChatComponent().mcc$modern();
    }

    public static java.util.List<ChatLine> mcc$get$chatLines(GuiNewChat chat) {
        return Lists.LINES;
    }

    /** The lines as wrapped to the window's width: taking one out or putting one in holds until the chat is wrapped again. */
    public static java.util.List<ChatLine> mcc$get$drawnChatLines(GuiNewChat chat) {
        return Lists.DRAWN;
    }

    public static boolean mcc$get$isScrolled(GuiNewChat chat) {
        org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.settle();
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getBoolean(chatClass(), chat(), "newMessageSinceScroll");
    }

    public static void mcc$set$isScrolled(GuiNewChat chat, boolean value) {
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(chatClass(), chat(), "newMessageSinceScroll", value);
    }

    public static int mcc$get$scrollPos(GuiNewChat chat) {
        org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.settle();
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getInt(chatClass(), chat(), "chatScrollbarPos");
    }

    public static void mcc$set$scrollPos(GuiNewChat chat, int value) {
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(chatClass(), chat(), "chatScrollbarPos", value);
    }

    /**
     * Draws the chat (mods that move or redraw it call this). 1.12.2's HUD moved the origin to 48 above the bottom edge first and the chat drew itself
     * from there; the modern chat finds that place itself, so its own offset is taken back.
     */
    public void drawChat(int updateCounter) {
        var gui = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.gui();
        if (gui == null) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        double scale = mc.getWindow().getGuiScale();
        gui.pose().pushPose();
        gui.pose().translate(0.0F, 48.0F - gui.guiHeight(), 0.0F);
        try {
            boolean open = getChatOpen();
            org.kylebeep.legacyconnector.v1_12_2.client.Chat1122.gamePart(() -> chat().render(gui, updateCounter, (int) (mc.mouseHandler.xpos() / scale), (int) (mc.mouseHandler.ypos() / scale), open));
        } finally {
            gui.pose().popPose();
        }
    }
}
