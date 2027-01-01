package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraftforge.client.event.ClientChatEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.ClientChatReceivedEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.FOVUpdateEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.MouseEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.sound.PlaySoundEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/**
 * Input, chat, field of view and sound events for 1.12.2 mods. While a legacy key or mouse event is posted its LWJGL 2 state is in
 * {@link InputEvent1122} (handlers read {@code Keyboard.getEventKey()}, {@code Mouse.getEventButton()}).
 */
final class InputEvents1122 {
    private InputEvents1122() {}

    static void register() {
        org.kylebeep.legacyconnector.core.input.KeyRepeats.install();
        NeoForge.EVENT_BUS.addListener(InputEvents1122::onKey);
        NeoForge.EVENT_BUS.addListener(InputEvents1122::onMouseButtonPre);
        NeoForge.EVENT_BUS.addListener(InputEvents1122::onMouseButtonPost);
        NeoForge.EVENT_BUS.addListener(InputEvents1122::onScroll);
        NeoForge.EVENT_BUS.addListener(InputEvents1122::onMouseMove);
        NeoForge.EVENT_BUS.addListener(InputEvents1122::onChatReceived);
        NeoForge.EVENT_BUS.addListener(InputEvents1122::onChatSent);
        NeoForge.EVENT_BUS.addListener(InputEvents1122::onFov);
        NeoForge.EVENT_BUS.addListener(InputEvents1122::onSound);
    }

    /** 1.12 read keys and clicks into InputEvents only while playing, or under a screen that lets them through: handlers rely on a player (#393). */
    private static boolean playing() {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        if (mc.screen == null) return true;
        return mc.screen instanceof LegacyScreen1122 ls && ls.legacy().allowUserInput;
    }

    /** FML posted KeyInputEvent for every key change while playing; a held key repeated under a screen only (LWJGL 2's repeat events were for text fields). */
    private static void onKey(net.neoforged.neoforge.client.event.InputEvent.Key e) {
        if (!playing() || !ScreenEvents1122.wants(InputEvent.KeyInputEvent.class)) return;
        if (e.getAction() == org.lwjgl.glfw.GLFW.GLFW_REPEAT && Minecraft.getInstance().screen == null) return;
        int key = org.kylebeep.legacyconnector.v1_7_10.client.LegacyKeys.toLegacy(e.getKey());
        boolean outer = InputEvent1122.keyDispatching;
        int ok = InputEvent1122.eventKey;
        boolean os = InputEvent1122.eventKeyState;
        char oc = InputEvent1122.eventCharacter;
        InputEvent1122.keyDispatching = true;
        InputEvent1122.eventKey = key;
        InputEvent1122.eventKeyState = e.getAction() != org.lwjgl.glfw.GLFW.GLFW_RELEASE;
        InputEvent1122.eventCharacter = org.kylebeep.legacyconnector.core.input.KeyCharacters.of(e.getKey(), e.getScanCode(), e.getAction(), e.getModifiers());
        try {
            ScreenEvents1122.post(new InputEvent.KeyInputEvent());
        } finally {
            InputEvent1122.keyDispatching = outer;
            InputEvent1122.eventKey = ok;
            InputEvent1122.eventKeyState = os;
            InputEvent1122.eventCharacter = oc;
        }
    }

    private static int[] pixel() {
        var mc = Minecraft.getInstance();
        var window = mc.getWindow();
        int x = (int) (mc.mouseHandler.xpos() * window.getWidth() / Math.max(1, window.getScreenWidth()));
        int y = window.getHeight() - (int) (mc.mouseHandler.ypos() * window.getHeight() / Math.max(1, window.getScreenHeight())) - 1;
        return new int[] {x, y};
    }

    private static boolean mouse(int button, boolean pressed, int wheel, Runnable post) {
        boolean outer = InputEvent1122.mouseDispatching;
        int ob = InputEvent1122.eventButton, ow = legacyconnector.v1_12_2.org.lwjgl.input.Mouse.mcc$getEventWheel(), ox = InputEvent1122.eventX, oy = InputEvent1122.eventY;
        boolean os = InputEvent1122.eventButtonState;
        int[] p = pixel();
        InputEvent1122.mouseDispatching = true;
        InputEvent1122.eventButton = button;
        InputEvent1122.eventButtonState = pressed;
        legacyconnector.v1_12_2.org.lwjgl.input.Mouse.mcc$setEventWheel(wheel);
        InputEvent1122.eventX = p[0];
        InputEvent1122.eventY = p[1];
        try {
            post.run();
            return true;
        } finally {
            InputEvent1122.mouseDispatching = outer;
            InputEvent1122.eventButton = ob;
            InputEvent1122.eventButtonState = os;
            legacyconnector.v1_12_2.org.lwjgl.input.Mouse.mcc$setEventWheel(ow);
            InputEvent1122.eventX = ox;
            InputEvent1122.eventY = oy;
        }
    }

    /** Forge's MouseEvent while playing (no screen); cancelling it stops the game from handling the click. */
    private static void onMouseButtonPre(net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre e) {
        if (Minecraft.getInstance().screen != null || !ScreenEvents1122.wants(MouseEvent.class)) return;
        boolean pressed = e.getAction() != org.lwjgl.glfw.GLFW.GLFW_RELEASE;
        int[] p = pixel();
        MouseEvent legacy = new MouseEvent(p[0], p[1], 0, 0, 0, e.getButton(), pressed, System.nanoTime());
        boolean[] cancelled = {false};
        mouse(e.getButton(), pressed, 0, () -> cancelled[0] = ScreenEvents1122.post(legacy));
        if (cancelled[0]) e.setCanceled(true);
    }

    private static void onMouseButtonPost(net.neoforged.neoforge.client.event.InputEvent.MouseButton.Post e) {
        if (!playing() || !ScreenEvents1122.wants(InputEvent.MouseInputEvent.class)) return;
        mouse(e.getButton(), e.getAction() != org.lwjgl.glfw.GLFW.GLFW_RELEASE, 0, () -> ScreenEvents1122.post(new InputEvent.MouseInputEvent()));
    }

    private static double lastX = Double.NaN, lastY = Double.NaN;

    /**
     * Forge 1.12 posted MouseEvent for plain mouse movement too (button -1, dx/dy the movement since the last event, positive y up): Sync's
     * radial menu sums them. The modern client has no such event, so the cursor travel since the last frame is posted while no screen is open.
     */
    private static void onMouseMove(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) {
        var mc = Minecraft.getInstance();
        var mh = mc.mouseHandler;
        double x = mh.xpos(), y = mh.ypos();
        double px = lastX, py = lastY;
        lastX = x;
        lastY = y;
        if (mc.screen != null || mc.player == null || Double.isNaN(px) || !mh.isMouseGrabbed()) return;
        int dx = (int) Math.round(x - px), dy = (int) Math.round(py - y);
        if ((dx == 0 && dy == 0) || !ScreenEvents1122.wants(MouseEvent.class)) return;
        int[] p = pixel();
        MouseEvent legacy = new MouseEvent(p[0], p[1], dx, dy, 0, -1, false, System.nanoTime());
        mouse(-1, false, 0, () -> ScreenEvents1122.post(legacy));
    }

    private static void onScroll(net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent e) {
        int wheel = (int) Math.round(e.getScrollDeltaY() * 120.0D);
        if (wheel == 0) return;
        if (ScreenEvents1122.wants(MouseEvent.class)) {
            int[] p = pixel();
            MouseEvent legacy = new MouseEvent(p[0], p[1], 0, 0, wheel, -1, false, System.nanoTime());
            boolean[] cancelled = {false};
            mouse(-1, false, wheel, () -> cancelled[0] = ScreenEvents1122.post(legacy));
            if (cancelled[0]) {
                e.setCanceled(true);
                return;
            }
        }
        if (!playing() || !ScreenEvents1122.wants(InputEvent.MouseInputEvent.class)) return;
        // once the hotbar has turned (Minecraft.runTickMouse: changeCurrentItem, then fireMouseInput)
        org.kylebeep.legacyconnector.core.input.WheelTurns.after(() -> {
            if (!e.isCanceled()) mouse(-1, false, wheel, () -> ScreenEvents1122.post(new InputEvent.MouseInputEvent()));
        });
    }

    private static void onChatReceived(net.neoforged.neoforge.client.event.ClientChatReceivedEvent e) {
        var hud = legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngame.mcc$INSTANCE;
        boolean heard = hud != null && hud.mcc$hasListeners();
        if (!heard && !ScreenEvents1122.wants(ClientChatReceivedEvent.class)) return;
        // an unchanged message keeps its modern form
        legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent original = org.kylebeep.legacyconnector.v1_12_2.bridge.Texts1122.legacy(
                org.kylebeep.legacyconnector.core.ChatLines.received(e.getBoundChatType(), e.getMessage()));
        var before = original.mcc$modern();
        var type = e instanceof net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System sys
                ? (sys.isOverlay() ? legacyconnector.v1_12_2.net.minecraft.util.text.ChatType.GAME_INFO : legacyconnector.v1_12_2.net.minecraft.util.text.ChatType.SYSTEM)
                : e.isSystem() && !org.kylebeep.legacyconnector.core.ChatLines.isLine(e.getBoundChatType()) ? legacyconnector.v1_12_2.net.minecraft.util.text.ChatType.SYSTEM : legacyconnector.v1_12_2.net.minecraft.util.text.ChatType.CHAT;
        ClientChatReceivedEvent legacy = new ClientChatReceivedEvent(type, original);
        if (ScreenEvents1122.post(legacy) || legacy.getMessage() == null) {
            e.setCanceled(true);
        } else {
            // another message, or the same one changed in place (appendText, a new style)
            var after = legacy.getMessage().mcc$modern();
            if (!after.equals(before)) e.setMessage(after);
            if (!heard) return;
            try {
                hud.mcc$heard(type, legacy.getMessage());
            } catch (RuntimeException | LinkageError ex) {
                RenderErrors1122.report("a legacy chat listener", ex);
            }
        }
    }

    private static void onChatSent(net.neoforged.neoforge.client.event.ClientChatEvent e) {
        if (ScreenEvents1122.wants(ClientChatEvent.class)) {
            ClientChatEvent legacy = new ClientChatEvent(e.getMessage());
            if (ScreenEvents1122.post(legacy)) {
                e.setCanceled(true);
                return;
            }
            e.setMessage(legacy.getMessage());
        }
        if (ClientCommands1122.said(e.getMessage())) e.setCanceled(true);
    }

    private static void onFov(net.neoforged.neoforge.client.event.ComputeFovModifierEvent e) {
        org.kylebeep.legacyconnector.client.OldBowZoom.before1122(e);
        float before = e.getNewFovModifier();
        postFov(e);
        org.kylebeep.legacyconnector.client.OldBowZoom.afterOlder(e, before);
    }

    private static void postFov(net.neoforged.neoforge.client.event.ComputeFovModifierEvent e) {
        if (!ScreenEvents1122.wants(FOVUpdateEvent.class)) return;
        if (!(EntityBridge1122.wrap(e.getPlayer()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return;
        FOVUpdateEvent legacy = new FOVUpdateEvent(player, e.getNewFovModifier());
        ScreenEvents1122.post(legacy);
        if (Float.isFinite(legacy.getNewfov())) e.setNewFovModifier(legacy.getNewfov());
    }

    private static void onSound(net.neoforged.neoforge.client.event.sound.PlaySoundEvent e) {
        if (e.getSound() == null || !ScreenEvents1122.wants(PlaySoundEvent.class)) return;
        // the legacy view of a sound is built from legacy classes a broken mod can leave unusable (a failed static initialiser):
        // the sound then plays as it is, it must never take the game down
        try {
            var original = LegacySounds1122.legacy(e.getSound());
            PlaySoundEvent legacy = new PlaySoundEvent(original);
            ScreenEvents1122.post(legacy);
            if (legacy.getResultSound() != original) LegacySounds1122.refused(e.getSound());
            if (legacy.getResultSound() == null) e.setSound(null);
            else if (legacy.getResultSound() != original) e.setSound(LegacySounds1122.instance(legacy.getResultSound()));
        } catch (VirtualMachineError vm) {
            throw vm;
        } catch (Throwable t) {
            if (soundFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2").warn("1.12.2 PlaySoundEvent could not be posted for {}; the sound plays unchanged: {}", e.getName(), t.toString());
        }
    }

    private static int soundFailures;
}
