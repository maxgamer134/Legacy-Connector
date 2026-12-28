package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngame;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiNewChat;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.Style;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * A chat window of a mod: a {@code GuiNewChat} subclass put into the HUD's {@code persistantChatGUI}, or answered by a mod HUD's {@code getChatGUI}.
 * 1.12.2 and 1.8.9 drew it and gave it every message, scroll and click; here the modern chat window asks it at the same points
 * ({@code ChatComponentReplacedMixin}). What the mod leaves to {@code GuiNewChat} comes back to the modern chat, which then goes on as usual.
 *
 * <p>The modern chat keeps the messages too (the original had the mod's list only): it takes over again when the mod's chat fails.
 */
public final class Chat1122 {
    /** Chats that threw: the game's is used again instead of them. */
    private static final Set<GuiNewChat> FAILED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    /** What is going on in a thread: a mod may call its chat from one of its own. */
    private static final class State {
        /** {@code GuiNewChat}'s own methods are at work on the modern chat, which must not ask the mod's chat again. */
        boolean gamePart;
        /** The mod's chat asked last left at least a part to {@code GuiNewChat}. */
        boolean reached;
        /** The message the mod's chat is being given. */
        Passing passing;
    }

    private static final ThreadLocal<State> STATE = ThreadLocal.withInitial(State::new);

    /** A message on its way through the mod's chat, which knows only its 1.12.2 form. */
    private static final class Passing {
        final String handed;
        final Runnable original;
        /** It came back to {@code GuiNewChat} as it was: the modern message itself goes into the modern chat, with its colours, signature and tag. */
        boolean unchanged;
        boolean added;

        Passing(String handed, Runnable original) {
            this.handed = handed;
            this.original = original;
        }
    }

    private static boolean listening;

    private Chat1122() {}

    /** From now on a mod can have replaced the chat (called once there are 1.12.2 mods). */
    static void listen() {
        listening = true;
    }

    /** The mod's chat in use, null for the game's. */
    private static GuiNewChat replaced() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.isSameThread() ? installed(mc) : null;
    }

    private static GuiNewChat installed(Minecraft mc) {
        if (!listening || mc.gui == null || STATE.get().gamePart) return null;
        GuiIngame hud = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().ingameGUI;
        GuiNewChat chat = hud == null ? null : hud.getChatGUI();
        return isOwn(chat) && !FAILED.contains(chat) ? chat : null;
    }

    static boolean isOwn(GuiNewChat chat) {
        return chat != null && chat.getClass() != GuiNewChat.class;
    }

    /** Asks the mod's chat; null when there is none. */
    private static <T> Answer<T> ask(String what, Function<GuiNewChat, T> question) {
        GuiNewChat chat = replaced();
        return chat == null ? null : ask(chat, what, question);
    }

    static <T> Answer<T> ask(GuiNewChat chat, String what, Function<GuiNewChat, T> question) {
        State state = STATE.get();
        boolean before = state.reached;
        state.reached = false;
        try {
            T value = question.apply(chat);
            return new Answer<>(value, state.reached, false);
        } catch (RuntimeException | LinkageError e) {
            FAILED.add(chat);
            RenderErrors1122.report(what + " the chat " + chat.getClass().getName() + " (the game's chat is used instead from now on)", e);
            return new Answer<>(null, state.reached, true);
        } finally {
            state.reached = before;
        }
    }

    /** What {@code GuiNewChat}'s own methods do: done on the modern chat itself, also when a mod's chat calls super from anywhere. */
    public static <T> T gamePart(java.util.function.Supplier<T> work) {
        settle();
        State state = STATE.get();
        boolean before = state.gamePart;
        state.gamePart = true;
        state.reached = true;
        try {
            return work.get();
        } finally {
            state.gamePart = before;
        }
    }

    /**
     * {@code GuiNewChat.printChatMessage}: true when it is given the message the game is just giving the mod's chat, unchanged. The original then goes
     * into the modern chat when the mod's chat is done, or earlier if that chat does more with the list ({@link #settle}).
     */
    public static boolean passOn(ITextComponent message) {
        Passing now = STATE.get().passing;
        if (now == null || now.unchanged || !now.handed.equals(ITextComponent.Serializer.componentToJson(message))) return false;
        return now.unchanged = true;
    }

    /** A message passed on is in the list before anything else is done with the list. */
    public static void settle() {
        State state = STATE.get();
        Passing now = state.passing;
        if (now == null || !now.unchanged || now.added) return;
        now.added = true;
        boolean before = state.gamePart;
        state.gamePart = true;
        try {
            now.original.run();
        } finally {
            state.gamePart = before;
        }
    }

    public static void gamePart(Runnable work) {
        gamePart(() -> {
            work.run();
            return null;
        });
    }

    /** An answer, and whether {@code GuiNewChat}'s own method was part of it (also when the mod's chat failed after that). */
    record Answer<T>(T value, boolean gameReached, boolean failed) {}

    /** Whether nothing is left to do for the modern chat: the mod's chat did it, or the modern one had its part before the mod's failed. */
    private static boolean done(Answer<?> answer) {
        return answer != null && (!answer.failed() || answer.gameReached());
    }

    private static Answer<Void> tell(String what, Consumer<GuiNewChat> message) {
        return ask(what, chat -> {
            message.accept(chat);
            return null;
        });
    }

    // ------------------------------------------------------------------ what the modern chat asks; true: it has nothing left to do

    /** Drawn from 48 above the bottom edge, where 1.12.2's HUD had moved the origin to. */
    public static boolean draw(GuiGraphicsExtractor graphics, int updateCounter) {
        if (replaced() == null) return false;
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, graphics.guiHeight() - 48.0F, 0.0F);
        RenderContext.beginGui(graphics);
        try {
            return done(tell("drawing", chat -> chat.drawChat(updateCounter)));
        } finally {
            RenderContext.end();
            graphics.pose().popPose();
        }
    }

    /**
     * A message for the chat. 1.12.2 gave it to the mod's chat on whichever thread it came; from another than the render thread the whole message moves
     * there first, so that both chats get it in the same order. What the mod's chat changes goes into the modern chat in its 1.12.2 form, without a
     * signature (the server cannot take that line back).
     */
    public static boolean add(Component message, MessageSignature signature, GuiMessageTag tag) {
        Minecraft mc = Minecraft.getInstance();
        GuiNewChat chat = mc == null ? null : installed(mc);
        if (chat == null) return false;
        Runnable original = () -> mc.gui.getChat().addMessage(message, signature, tag);
        if (!mc.isSameThread()) {
            mc.execute(original);
            return true;
        }
        settle(); // a message the mod's chat sends while it is given one comes after that
        return add(chat, Fields1122.legacy(message), original);
    }

    /** Gives the mod's chat a message; false when the modern chat is to go on with it. */
    static boolean add(GuiNewChat chat, ITextComponent message, Runnable original) {
        State state = STATE.get();
        Passing outer = state.passing;
        Passing now = state.passing = new Passing(ITextComponent.Serializer.componentToJson(message), original);
        Answer<Void> answer;
        try {
            answer = ask(chat, "adding a message to", c -> {
                c.printChatMessage(message);
                return null;
            });
        } finally {
            state.passing = outer;
        }
        return now.unchanged ? now.added : answer.gameReached();
    }

    public static boolean clear(boolean sentToo) {
        var answer = tell("clearing", chat -> chat.clearChatMessages(sentToo));
        return answer != null && answer.gameReached();
    }

    public static boolean refresh() {
        var answer = tell("refreshing", GuiNewChat::refreshChat);
        return answer != null && answer.gameReached();
    }

    public static boolean sent(String message) {
        var answer = tell("adding a sent message to", chat -> chat.addToSentMessages(message));
        return answer != null && answer.gameReached();
    }

    public static boolean scroll(int lines) {
        return done(tell("scrolling", chat -> chat.scroll(lines)));
    }

    public static boolean resetScroll() {
        return done(tell("scrolling", GuiNewChat::resetScroll));
    }

    /** The lines of a page, for a page up or down; null for the modern answer. */
    public static Integer lineCount() {
        var answer = ask("measuring", GuiNewChat::getLineCount);
        return answer == null || answer.failed() ? null : answer.value();
    }

    /** What is under the mouse (GUI pixels from the top left): the mod's chat is asked in window pixels from the bottom left, as {@code GuiChat} did. */
    public static java.util.Optional<Style> clicked(double x, double y) {
        var window = Minecraft.getInstance().getWindow();
        int mouseX = (int) (x * window.getWidth() / window.getGuiScaledWidth());
        int mouseY = window.getHeight() - 1 - (int) (y * window.getHeight() / window.getGuiScaledHeight());
        var answer = ask("reading", chat -> chat.getChatComponent(mouseX, mouseY));
        if (answer == null || answer.failed()) return null;
        return answer.value() == null ? java.util.Optional.empty() : java.util.Optional.of(answer.value().getStyle().mcc$modern());
    }

    public static boolean inUse() {
        return replaced() != null;
    }
}
