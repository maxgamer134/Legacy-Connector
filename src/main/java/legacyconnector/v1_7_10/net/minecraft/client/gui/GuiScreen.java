package legacyconnector.v1_7_10.net.minecraft.client.gui;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderItem;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesInput;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.7.10 screen. Shown inside a modern screen ({@code LegacyScreen}/{@code LegacyContainerScreen}) that forwards
 * sizing, ticking, drawing, mouse and keyboard to these methods. Key codes are translated to LWJGL 2 values.
 */
public class GuiScreen extends Gui implements GuiYesNoCallback {
    protected static RenderItem itemRender = new RenderItem();
    public Minecraft mc;
    public int width;
    public int height;
    protected List buttonList = new ArrayList();
    protected List labelList = new ArrayList();
    public boolean allowUserInput;
    protected FontRenderer fontRendererObj;
    private GuiButton selectedButton;
    /** The button held down (-1 for none) and when it was pressed; drags are reported for it (1.7.10's handleMouseInput). */
    private int eventButton = -1;
    private long lastMouseEvent;
    protected int touchValue;

    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.ModernViews1710.drawGame(this)) return; // the game's own screen, in a mod's version of it
        for (int i = 0; i < buttonList.size(); ++i) ((GuiButton) buttonList.get(i)).drawButton(mc, mouseX, mouseY);
        for (Object l : labelList) {
            if (l instanceof GuiLabel label) label.drawLabel(mc, mouseX, mouseY);
        }
    }

    protected void keyTyped(char c, int keyCode) {
        if (keyCode == 1) {
            mc.displayGuiScreen(null);
        }
    }

    public static String getClipboardString() {
        return net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard();
    }

    public static void setClipboardString(String s) {
        net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(s);
    }

    /** Screens that draw gradients, or tooltips, in a way of their own: they are asked for each, as 1.7.10 did. */
    private static final ClassValue<Boolean> OWN_GRADIENT =
            Gui.mcc$overrides(Gui.class, "drawGradientRect", int.class, int.class, int.class, int.class, int.class, int.class);
    private static final ClassValue<Boolean> OWN_TOOLTIP = Gui.mcc$overrides(GuiScreen.class, "drawHoveringText", List.class, int.class, int.class, FontRenderer.class);

    protected void renderToolTip(ItemStack stack, int x, int y) {
        if (stack != null && (OWN_TOOLTIP.get(getClass()) || OWN_GRADIENT.get(getClass()))) {
            List<String> lines = stack.getTooltip(Minecraft.mcc$get$thePlayer(mc),
                    legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings.mcc$get$advancedItemTooltips(Minecraft.mcc$get$gameSettings(mc)));
            for (int i = 0; i < lines.size(); i++) {
                lines.set(i, (i == 0 ? stack.getRarity().rarityColor : legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.GRAY) + lines.get(i));
            }
            FontRenderer font = stack.getItem().getFontRenderer(stack);
            drawHoveringText(lines, x, y, font == null ? fontRendererObj : font);
            return;
        }
        var gui = RenderContext.gui();
        if (gui != null && stack != null) gui.renderTooltip(net.minecraft.client.Minecraft.getInstance().font, stack.mcc$asOne(), x, y); // a used up stack keeps its name
    }

    /** {@link #renderToolTip} (a GUI's override) for the hosting screen. */
    public final void mcc$renderToolTip(ItemStack stack, int x, int y) {
        renderToolTip(stack, x, y);
    }

    protected void drawCreativeTabHoveringText(String text, int x, int y) {
        drawHoveringText(java.util.Arrays.asList(text), x, y);
    }

    protected void drawHoveringText(List lines, int x, int y) {
        drawHoveringText(lines, x, y, fontRendererObj);
    }

    /** Forge: a tooltip in a font of the caller's; null is the game's. */
    protected void drawHoveringText(List lines, int x, int y, FontRenderer font) {
        var gui = RenderContext.gui();
        if (lines.isEmpty()) return;
        if (OWN_GRADIENT.get(getClass())) {
            mcc$tooltip(lines, x, y, font == null ? fontRendererObj : font);
            return;
        }
        if (gui == null) return;
        List<net.minecraft.network.chat.Component> components = new ArrayList<>();
        for (Object o : lines) components.add(org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyText.literal(String.valueOf(o)));
        var own = org.kylebeep.legacyconnector.v1_7_10.client.LegacyFont1710.of(font);
        gui.renderComponentTooltip(own != null ? own : net.minecraft.client.Minecraft.getInstance().font, components, x, y);
    }

    /** 1.7.10's tooltip: nine gradients and the lines. */
    private void mcc$tooltip(List lines, int x, int y, FontRenderer font) {
        int w = 0;
        for (Object line : lines) w = Math.max(w, font.getStringWidth(String.valueOf(line)));
        int left = x + 12;
        int top = y - 12;
        int h = lines.size() > 1 ? 8 + 2 + (lines.size() - 1) * 10 : 8;
        if (left + w > width) left -= 28 + w;
        if (top + h + 6 > height) top = height - h - 6;
        zLevel = 300.0F;
        itemRender.zLevel = 300.0F;
        int back = -267386864;
        drawGradientRect(left - 3, top - 4, left + w + 3, top - 3, back, back);
        drawGradientRect(left - 3, top + h + 3, left + w + 3, top + h + 4, back, back);
        drawGradientRect(left - 3, top - 3, left + w + 3, top + h + 3, back, back);
        drawGradientRect(left - 4, top - 3, left - 3, top + h + 3, back, back);
        drawGradientRect(left + w + 3, top - 3, left + w + 4, top + h + 3, back, back);
        int edge = 1347420415;
        int lower = (edge & 16711422) >> 1 | edge & 0xFF000000;
        drawGradientRect(left - 3, top - 3 + 1, left - 3 + 1, top + h + 3 - 1, edge, lower);
        drawGradientRect(left + w + 2, top - 3 + 1, left + w + 3, top + h + 3 - 1, edge, lower);
        drawGradientRect(left - 3, top - 3, left + w + 3, top - 3 + 1, edge, edge);
        drawGradientRect(left - 3, top + h + 2, left + w + 3, top + h + 3, lower, lower);
        // 1.7.10 had the depth test off for the lines
        var gui = RenderContext.gui();
        if (gui != null) {
            gui.pose().pushPose();
            gui.pose().translate(0.0F, 0.0F, 300.0F);
        }
        try {
            for (int i = 0; i < lines.size(); i++) {
                font.drawStringWithShadow(String.valueOf(lines.get(i)), left, top, -1);
                top += i == 0 ? 12 : 10;
            }
        } finally {
            if (gui != null) gui.pose().popPose();
        }
        zLevel = 0.0F;
        itemRender.zLevel = 0.0F;
    }

    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0) {
            // by index: actionPerformed often clears and rebuilds buttonList (initGui), which 1.7.10 tolerated
            for (int i = 0; i < buttonList.size(); ++i) {
                GuiButton b = (GuiButton) buttonList.get(i);
                if (b.mousePressed(mc, mouseX, mouseY)) {
                    selectedButton = b;
                    var pre = new legacyconnector.v1_7_10.net.minecraftforge.client.event.GuiScreenEvent.ActionPerformedEvent.Pre(this, b, buttonList);
                    if (legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(pre)) break;
                    b = pre.button;
                    b.playPressSound(SoundHandler.INSTANCE);
                    actionPerformed(b);
                    // 1.7.10: Post only while this screen is still the current one (actionPerformed may have opened another)
                    if (org.kylebeep.legacyconnector.v1_7_10.client.ClientGui.currentLegacyScreen() == this) {
                        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                                new legacyconnector.v1_7_10.net.minecraftforge.client.event.GuiScreenEvent.ActionPerformedEvent.Post(this, b, buttonList));
                    }
                }
            }
        }
    }

    protected void mouseMovedOrUp(int mouseX, int mouseY, int which) {
        if (selectedButton != null && which == 0) {
            selectedButton.mouseReleased(mouseX, mouseY);
            selectedButton = null;
        }
    }

    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
    }

    protected void actionPerformed(GuiButton button) {
    }

    public void setWorldAndResolution(Minecraft mc, int width, int height) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.ModernViews1710.setUpAgain(this, width, height)) return;
        this.mc = mc;
        this.fontRendererObj = mc.fontRenderer;
        this.width = width;
        this.height = height;
        // 1.7.10: the list is cleared after Pre, so buttons a Pre handler added are gone unless it cancelled (Post: ScreenEvents1710)
        if (!legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_7_10.net.minecraftforge.client.event.GuiScreenEvent.InitGuiEvent.Pre(this, buttonList))) {
            this.buttonList.clear();
            initGui();
        }
    }

    /** A stand-in of a game screen: sized and given the game, without running initGui. */
    public void mcc$initView(Minecraft mc, int width, int height) {
        this.mc = mc;
        this.fontRendererObj = mc.fontRenderer;
        this.width = width;
        this.height = height;
    }

    public void initGui() {
    }

    /**
     * 1.7.10 called this every tick before {@link #updateScreen} to take the waiting mouse and key events. The hosting screen dispatches the
     * events; it makes this call too, because a mod's override does its own work in it (a map screen that sets the
     * distance to scroll back to 0 scrolled on forever after one drag).
     */
    public void handleInput() {
        org.kylebeep.legacyconnector.core.client.MouseQueue.GAME.deliver();
        mcc$input.take();
    }

    /** Mouse events the hosting screen passes on; a screen with its own {@code handleInput} gets them inside it, as in the original game. */
    public final org.kylebeep.legacyconnector.core.client.TickInput mcc$input = new org.kylebeep.legacyconnector.core.client.TickInput(this, GuiScreen.class, "handleInput");

    /**
     * One tick of the screen: {@link #handleInput}, then {@link #updateScreen} unless the input handling opened or closed a screen ({@code current}:
     * the game's screen now).
     */
    public void mcc$tick(java.util.function.Supplier<Object> current) {
        Object before = current.get();
        org.kylebeep.legacyconnector.core.client.MouseQueue.GAME.beginHandling(before);
        try {
            handleInput();
        } finally {
            org.kylebeep.legacyconnector.core.client.MouseQueue.GAME.endHandling();
        }
        mcc$besideInput = true; // an override that does not call this class: what mods changed in this class's method is not part of it
        try {
            mcc$input.take();
        } finally {
            mcc$besideInput = false;
        }
        if (current.get() == before) updateScreen();
    }

    /**
     * Turns the mouse event being dispatched into a click, release or drag, as 1.7.10 did. The hosting screen sends every modern
     * mouse event through here (see {@link #mcc$mouseClicked}), so mods that override this to read {@code Mouse.getEventDWheel()}
     * or {@code Mouse.getEventButton()} see them; the position is the event's GUI position.
     */
    public void handleMouseInput() {
        int x;
        int y;
        if (mcc$offering) {
            mcc$passed = true;
            return;
        }
        if (!mcc$dispatching && org.kylebeep.legacyconnector.core.client.MouseQueue.GAME.taken() != null) {
            // a mod passes on an event it took from the queue: the screen has it once, a screen of the game in the game's own way
            if (org.kylebeep.legacyconnector.core.client.MouseQueue.GAME.taken().seen()) return;
            if (this instanceof org.kylebeep.legacyconnector.v1_7_10.client.ModernViews1710.View) {
                org.kylebeep.legacyconnector.core.client.MouseQueue.GAME.deliverTaken();
                return;
            }
        }
        if (mcc$dispatching) {
            x = mcc$eventX;
            y = mcc$eventY;
        } else {
            x = legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getEventX() * width / Math.max(1, Minecraft.mcc$get$displayWidth(mc));
            y = height - legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getEventY() * height / Math.max(1, Minecraft.mcc$get$displayHeight(mc)) - 1;
        }
        int button = legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getEventButton();
        if (legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getEventButtonState()) {
            eventButton = button;
            lastMouseEvent = Minecraft.getSystemTime();
            mouseClicked(x, y, eventButton);
        } else if (button != -1) {
            eventButton = -1;
            mouseMovedOrUp(x, y, button);
        } else if (eventButton != -1 && lastMouseEvent > 0L) {
            mouseClickMove(x, y, eventButton, Minecraft.getSystemTime() - lastMouseEvent);
        }
    }

    /** A key press becomes {@link #keyTyped}; releases are only seen by overrides (1.7.10's handleKeyboardInput). */
    public void handleKeyboardInput() {
        if (mcc$offering) {
            mcc$passed = true;
            return;
        }
        if (legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.getEventKeyState()) {
            keyTyped(legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.getEventCharacter(), legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.getEventKey());
        }
    }

    public void updateScreen() {
    }

    public void onGuiClosed() {
    }

    public void drawDefaultBackground() {
        drawWorldBackground(0);
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyBackgrounds.drawn(this);
    }

    public void drawWorldBackground(int tint) {
        if (OWN_GRADIENT.get(getClass()) && net.minecraft.client.Minecraft.getInstance().level != null) {
            drawGradientRect(0, 0, width, height, -1072689136, -804253680);
            return;
        }
        var gui = RenderContext.gui();
        if (gui == null) return;
        if (net.minecraft.client.Minecraft.getInstance().level != null) {
            // drawGradientRect at the depth drawTexturedModalRect draws a panel at, whatever the screen's zLevel is
            mcc$gradient(gui, 0, 0, 0, width, height, -1072689136, -804253680);
        }
        else drawBackground(tint);
        // drawn now, its depth (z=0) kept as 1.7.10 kept it: screens draw behind it with GL_GEQUAL to mark the area they clip to
        // (the Thaumonomicon's research map at z=-200; see RenderContext.mcc$beginScreenDepth)
        RenderContext.mcc$flushGui(gui);
    }

    /**
     * The options background tiled over the screen (1.7.10's dirt image is the dirt block texture now). As in 1.7.10 the world background asks
     * for this one when no world is open, never the other way round: a screen's own drawWorldBackground may call it.
     */
    public void drawBackground(int tint) {
        var gui = RenderContext.gui();
        if (gui == null) return;
        gui.setColor(0.25F, 0.25F, 0.25F, 1.0F);
        gui.blit(net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/block/dirt.png"), 0, 0, 0.0F, (float) tint, width, height, 32, 32);
        gui.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public boolean doesGuiPauseGame() {
        return true;
    }

    public void confirmClicked(boolean result, int id) {
    }

    public static boolean isCtrlKeyDown() {
        return net.minecraft.client.gui.screens.Screen.hasControlDown();
    }

    public static boolean isShiftKeyDown() {
        return net.minecraft.client.gui.screens.Screen.hasShiftDown();
    }

    // ------------------------------------------------------------------ bridge entry points used by the hosting modern screen

    private boolean mcc$besideInput;
    /** A hook is asked about an event of a game screen this one stands for: letting it through means the game's screen has it. */
    private boolean mcc$offering, mcc$passed;

    /** Whether a mod's hook in {@code handleInput} takes this mouse event from the game's own screen (this is its stand-in). */
    public final boolean mcc$offerMouse(int x, int y, int button, boolean pressed, int wheel) {
        return CoremodSitesInput.MOUSE.active() && mcc$offer(() -> mcc$dispatchMouse(x, y, button, pressed, wheel));
    }

    /** As {@link #mcc$offerMouse}, for a key. */
    public final boolean mcc$offerKey(char c, int legacyKeyCode, boolean pressed) {
        return CoremodSitesInput.KEY.active() && mcc$offer(() -> mcc$dispatchKey(c, legacyKeyCode, pressed));
    }

    private boolean mcc$offer(Runnable event) {
        mcc$offering = true;
        mcc$passed = false;
        try {
            event.run();
            return !mcc$passed;
        } finally {
            mcc$offering = false;
        }
    }

    private boolean mcc$dispatching;
    private int mcc$eventX;
    private int mcc$eventY;
    private static int mcc$pendingWheel;
    private static int mcc$frameWheel;

    /** Runs {@link #handleMouseInput} with the LWJGL 2 event state of one modern mouse event. */
    private void mcc$dispatchMouse(int x, int y, int button, boolean pressed, int wheel) {
        boolean outer = mcc$dispatching;
        int ox = mcc$eventX;
        int oy = mcc$eventY;
        mcc$dispatching = true;
        mcc$eventX = x;
        mcc$eventY = y;
        legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEvent(button, pressed);
        legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEventWheel(wheel, true);
        legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$beginMotion();
        try {
            if (mcc$besideInput || !CoremodSitesInput.takes(CoremodSitesInput.MOUSE, this)) handleMouseInput();
        } finally {
            if (!outer && (button >= 0 || wheel != 0)) legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$holdEvent(button, pressed, wheel);
            mcc$dispatching = outer;
            mcc$eventX = ox;
            mcc$eventY = oy;
            legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEvent(-1, false);
            legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEventWheel(0, false);
            legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$endMotion();
        }
    }

    public void mcc$mouseClicked(int x, int y, int button) {
        mcc$dispatchMouse(x, y, button, true, 0);
    }

    public void mcc$mouseReleased(int x, int y, int button) {
        mcc$dispatchMouse(x, y, button, false, 0);
    }

    /** A movement, with a button held or without: 1.7.10 to 1.12 sent it through handleMouseInput too (CoFH GUIs take their tooltip position from it). */
    public void mcc$mouseMoved(int x, int y) {
        mcc$dispatchMouse(x, y, -1, false, 0);
    }

    /** A wheel event: {@code clicks} notches, positive away from the user (LWJGL 2 reports 120 per notch). */
    public void mcc$mouseScrolled(int x, int y, double clicks) {
        int wheel = (int) Math.round(clicks * 120.0D);
        if (wheel == 0) return;
        mcc$pendingWheel += wheel;
        mcc$dispatchMouse(x, y, -1, false, wheel);
    }

    /** Called by the hosting screen before each frame: the wheel movement {@link GuiSlot} lists see while drawing. */
    public static void mcc$beginFrame() {
        mcc$frameWheel = mcc$pendingWheel;
        mcc$pendingWheel = 0;
    }

    public static int mcc$frameWheel() {
        return mcc$frameWheel;
    }

    public void mcc$keyTyped(char c, int legacyKeyCode) {
        mcc$dispatchKey(c, legacyKeyCode, true);
    }

    /** Dispatches the physical key and reports whether a focused text field reserved it for text input. */
    public boolean mcc$keyPressed(char c, int legacyKeyCode) {
        return mcc$dispatchKey(c, legacyKeyCode, true);
    }

    public void mcc$keyReleased(int legacyKeyCode) {
        mcc$dispatchKey('\0', legacyKeyCode, false);
    }

    private boolean mcc$dispatchKey(char c, int legacyKeyCode, boolean pressed) {
        legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.mcc$setEvent(legacyKeyCode, pressed, c);
        try {
            if (mcc$besideInput || !CoremodSitesInput.takes(CoremodSitesInput.KEY, this)) handleKeyboardInput();
            return legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.mcc$isTextInput();
        } finally {
            legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.mcc$setEvent(0, false, '\0');
        }
    }

    public void mcc$actionPerformed(GuiButton button) {
        actionPerformed(button);
    }

    public List mcc$buttons() {
        return buttonList;
    }
}
