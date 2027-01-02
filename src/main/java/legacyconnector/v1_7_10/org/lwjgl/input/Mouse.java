package legacyconnector.v1_7_10.org.lwjgl.input;

/** LWJGL 2 mouse polling on top of the modern game's window. */
public class Mouse {
    public static boolean isButtonDown(int button) {
        // LWJGL 2 returns false for an out-of-range button; GLFW reports an error instead.
        if (!org.kylebeep.legacyconnector.core.input.MouseButtons.valid(button)) return false;
        try {
            // LWJGL 2 answered false for a button the device does not have; mods poll key bindings on mouse buttons by their negative key code (#393)
            if (button < 0 || button > org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LAST) return false;
            if (org.kylebeep.legacyconnector.core.input.MouseButtons.forced(button)) return true;
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null || mc.getWindow() == null) return false;
            if (org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), button) == org.lwjgl.glfw.GLFW.GLFW_PRESS) return true;
            // a vanilla binding on this button held down without the physical button (the remote-control test client)
            if (mc.options == null) return false;
            for (var key : new net.minecraft.client.KeyMapping[] {mc.options.keyAttack, mc.options.keyUse, mc.options.keyPickItem}) {
                var k = key.getKey();
                if (k.getType() == com.mojang.blaze3d.platform.InputConstants.Type.MOUSE && k.getValue() == button && key.isDown()) return true;
            }
            return false;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * What {@link #setCursorPosition} moved a free pointer by, until the game's own position moves on: GLFW delivers the cursor callback later, and
     * LWJGL 2 read back at once what was set. A held mouse has its position in {@link org.kylebeep.legacyconnector.core.input.GrabbedPointer}.
     */
    private static volatile double offsetX;
    private static volatile double offsetY;
    private static volatile double baseX = Double.NaN;
    private static volatile double baseY = Double.NaN;

    /** LWJGL 2's poll, once a frame and before each answer. */
    public static void mcc$poll() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.mouseHandler == null || mc.getWindow() == null) return;
        var h = mc.mouseHandler;
        org.kylebeep.legacyconnector.core.input.GrabbedPointer.GAME.poll(h.xpos(), h.ypos(), h.isMouseGrabbed(), mc.getWindow().getWidth(), mc.getWindow().getHeight());
    }

    /** The mouse in a stand-in screen's frame (scaled coordinates, y down) while a callback runs that belongs to that screen, else null. */
    private static final ThreadLocal<java.awt.Point> STAND_IN = new ThreadLocal<>();

    /**
     * Runs {@code callback} with the mouse at {@code point}. The recipe handlers of a pack with a real CodeChickenLib ask that jar's GuiDraw, which
     * works its answer out from {@link #getX()} and {@link #getY()}; without this they saw the real mouse and not the one inside the recipe.
     */
    public static <T> T mcc$standIn(java.awt.Point point, java.util.function.Supplier<T> callback) {
        java.awt.Point previous = STAND_IN.get();
        STAND_IN.set(new java.awt.Point(point));
        try {
            return callback.get();
        } finally {
            if (previous == null) STAND_IN.remove();
            else STAND_IN.set(previous);
        }
    }

    /** The pixel column for which {@code x * scaled / pixels} is {@code at}. */
    public static int mcc$pixelX(int at, int scaled, int pixels) {
        return Math.ceilDiv(at * pixels, Math.max(1, scaled));
    }

    /** The pixel row, counted from the bottom, for which {@code scaled - y * scaled / pixels - 1} is {@code at}. */
    public static int mcc$pixelY(int at, int scaled, int pixels) {
        return mcc$pixelX(scaled - 1 - at, scaled, pixels);
    }

    /**
     * LWJGL 2's private state, which mods write by reflection: TooManyItems sets {@code event_dwheel} and {@code dwheel} to 0 when it used the wheel itself, Logistics Pipes
     * moves {@code x} and {@code y} away while it draws the screen under a sub window. A written position holds until the next frame's poll, a written event wheel until
     * the next event.
     */
    @Deprecated
    private static int x, y, dwheel, event_dwheel;
    private static volatile Integer writtenX;
    private static volatile Integer writtenY;
    private static volatile Integer writtenEventWheel;

    public static int mcc$get$x() {
        return getX();
    }

    public static void mcc$set$x(int value) {
        writtenX = value;
    }

    public static int mcc$get$y() {
        return getY();
    }

    public static void mcc$set$y(int value) {
        writtenY = value;
    }

    public static int mcc$get$dwheel() {
        return wheel;
    }

    public static void mcc$set$dwheel(int value) {
        wheel = value;
    }

    public static int mcc$get$event_dwheel() {
        return getEventDWheel();
    }

    public static void mcc$set$event_dwheel(int value) {
        writtenEventWheel = value;
    }

    /** The start of a frame, where LWJGL 2 was polled. */
    public static void mcc$beginFrame() {
        writtenX = null;
        writtenY = null;
        mcc$poll();
    }

    public static int getX() {
        Integer written = writtenX;
        if (written != null) return written;
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            java.awt.Point standIn = STAND_IN.get();
            if (standIn != null) return mcc$pixelX(standIn.x, scaledScreen().getScaledWidth(), mc.getWindow().getWidth());
            mcc$poll();
            var h = mc.mouseHandler;
            if (!h.isMouseGrabbed() && h.xpos() != baseX) offsetX = 0;
            return (int) (org.kylebeep.legacyconnector.core.input.GrabbedPointer.GAME.x() + (h.isMouseGrabbed() ? 0 : offsetX));
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    private static legacyconnector.v1_7_10.net.minecraft.client.gui.ScaledResolution scaledScreen() {
        return new legacyconnector.v1_7_10.net.minecraft.client.gui.ScaledResolution((legacyconnector.v1_7_10.net.minecraft.client.Minecraft) null, 0, 0);
    }

    /** LWJGL 2's origin is the bottom left. */
    public static int getY() {
        Integer written = writtenY;
        if (written != null) return written;
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            java.awt.Point standIn = STAND_IN.get();
            if (standIn != null) return mcc$pixelY(standIn.y, scaledScreen().getScaledHeight(), mc.getWindow().getHeight());
            mcc$poll();
            var h = mc.mouseHandler;
            if (!h.isMouseGrabbed() && h.ypos() != baseY) offsetY = 0;
            return (int) (mc.getWindow().getHeight() - (int) org.kylebeep.legacyconnector.core.input.GrabbedPointer.GAME.y() - 1 + (h.isMouseGrabbed() ? 0 : offsetY));
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    private static volatile int wheel;

    /** Scroll steps (one notch is 120, as in LWJGL 2) the game has seen since the last {@link #getDWheel()}. */
    public static void mcc$scrolled(double vertical) {
        writtenEventWheel = null;
        wheel += (int) Math.round(vertical * 120.0D);
    }

    /**
     * LWJGL 2's {@code setGrabbed} dropped the movement and wheel counted so far, which happened whenever a screen opened over the game: the wheel
     * turned in earlier screens is not the new screen's.
     */
    public static void mcc$resetMotion() {
        wheel = 0;
        org.kylebeep.legacyconnector.core.client.MouseMotion.LIBRARY.forget();
        MOTION.reset();
    }

    /** The movement of the event a screen handles, which getEventDX and getEventDY answer as often as they are asked. */
    private static final org.kylebeep.legacyconnector.core.input.EventMotion MOTION = new org.kylebeep.legacyconnector.core.input.EventMotion();

    public static void mcc$beginMotion() {
        MOTION.begin(getX(), getY());
    }

    public static void mcc$endMotion() {
        MOTION.end();
    }

    /** Movement since the last call, in window pixels (up is positive in LWJGL 2's y axis). */
    public static int getDX() {
        try {
            return org.kylebeep.legacyconnector.core.client.MouseMotion.LIBRARY.askX(net.minecraft.client.Minecraft.getInstance().mouseHandler.xpos());
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    public static int getDY() {
        try {
            return org.kylebeep.legacyconnector.core.client.MouseMotion.LIBRARY.askY(net.minecraft.client.Minecraft.getInstance().mouseHandler.ypos());
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    /** The event a mod took with {@link #next}, while no other is dispatched. */
    private static org.kylebeep.legacyconnector.core.client.MouseQueue.Event taken() {
        return inScreenEvent ? null : org.kylebeep.legacyconnector.core.client.MouseQueue.GAME.taken();
    }

    public static int getEventX() {
        var taken = taken();
        return taken != null ? taken.x : getX();
    }

    public static int getEventY() {
        var taken = taken();
        return taken != null ? taken.y : getY();
    }

    /** (a click or a wheel step has no movement; movements are not in the queue) */
    public static int getEventDX() {
        return MOTION.active() ? MOTION.dx() : taken() != null ? 0 : getDX();
    }

    public static int getEventDY() {
        return MOTION.active() ? MOTION.dy() : taken() != null ? 0 : getDY();
    }

    public static int getDWheel() {
        int w = wheel;
        wheel = 0;
        return w;
    }

    public static boolean isGrabbed() {
        try {
            return org.kylebeep.legacyconnector.core.client.ModCursorClient.CURSOR.hidden()
                    || net.minecraft.client.Minecraft.getInstance().mouseHandler.isMouseGrabbed();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Frees or takes the pointer ({@link org.kylebeep.legacyconnector.core.input.ModCursor}). */
    public static void setGrabbed(boolean grab) {
        try {
            org.kylebeep.legacyconnector.core.client.ModCursorClient.set(grab);
        } catch (RuntimeException | LinkageError e) {
            // no client
        }
    }

    public static boolean isInsideWindow() {
        return true;
    }

    public static boolean isCreated() {
        return true;
    }

    /** The next waiting event of a button or the wheel ({@link org.kylebeep.legacyconnector.core.client.MouseQueue}); false when there is none. */
    public static boolean next() {
        writtenEventWheel = null;
        return org.kylebeep.legacyconnector.core.client.MouseQueue.GAME.next();
    }

    /** The button event being handled (FML's MouseInputEvent and Forge's MouseEvent handlers read it); -1 for none. */
    private static volatile int eventButton = -1;
    private static volatile boolean eventButtonState;

    public static void mcc$setEvent(int button, boolean state) {
        eventButton = button;
        eventButtonState = state;
    }

    // While a screen event is dispatched it is that event which is read, also one without a button (a movement right after a click, in the same
    // frame): answered with the held click it was handled as a second press or release, which put a picked up item back into its slot.
    public static int getEventButton() {
        var taken = taken();
        if (taken != null) return taken.button;
        return !inScreenEvent && eventButton == -1 && readBuffer.hasRemaining() ? heldButton : eventButton;
    }

    public static boolean getEventButtonState() {
        var taken = taken();
        if (taken != null) return taken.pressed;
        return !inScreenEvent && eventButton == -1 && readBuffer.hasRemaining() ? heldState : eventButtonState;
    }

    /**
     * LWJGL 2's buffer of mouse events read from the device and not yet taken by {@link #next}. Mods peek at it by reflection while a screen
     * draws, to tell whether a mouse event arrived, and then read that event through {@code getEventButton}, {@code getEventButtonState} and
     * {@code getEventDWheel}. Modern input arrives as callbacks: a button or wheel event a legacy screen handled leaves one byte here, and its
     * values readable, until that frame's screen draw ends ({@link #mcc$frameDrawn}).
     */
    private static final java.nio.ByteBuffer readBuffer = java.nio.ByteBuffer.allocate(1).limit(0);
    private static volatile int heldButton = -1;
    private static volatile boolean heldState;
    private static volatile int heldWheel;

    /** A mouse event a legacy screen handled stays pending until the screen's next draw ends. */
    public static void mcc$holdEvent(int button, boolean state, int dwheel) {
        heldButton = button;
        heldState = state;
        heldWheel = dwheel;
        readBuffer.clear();
    }

    /** The end of a screen draw: the held event is consumed. */
    public static void mcc$frameDrawn() {
        if (!readBuffer.hasRemaining()) return;
        readBuffer.limit(0);
        heldButton = -1;
        heldState = false;
        heldWheel = 0;
    }

    /** While a legacy screen handles one mouse event ({@code GuiScreen.handleMouseInput}), its own wheel movement (0 for clicks). */
    private static volatile int eventWheel;
    private static volatile boolean inScreenEvent;

    public static void mcc$setEventWheel(int dwheel, boolean active) {
        eventWheel = dwheel;
        inScreenEvent = active;
        if (active) writtenEventWheel = null;
    }

    public static int getEventDWheel() {
        Integer written = writtenEventWheel;
        if (written != null) return written;
        if (inScreenEvent) return eventWheel;
        var taken = taken();
        if (taken != null) return taken.wheel;
        return heldWheel != 0 && readBuffer.hasRemaining() ? heldWheel : wheel;
    }

    /** Moves the pointer to (x, y) in window pixels, y from the bottom (LWJGL 2's origin). */
    public static void setCursorPosition(int x, int y) {
        var window = net.minecraft.client.Minecraft.getInstance().getWindow();
        if (window == null) return;
        if (isGrabbed()) {
            // LWJGL 2 left the device alone then; moved, it would turn the view
            mcc$poll();
            org.kylebeep.legacyconnector.core.input.GrabbedPointer.GAME.put(x, window.getHeight() - y - 1);
            return;
        }
        org.lwjgl.glfw.GLFW.glfwSetCursorPos(window.getWindow(), x, window.getScreenHeight() - y);
        try {
            var handler = net.minecraft.client.Minecraft.getInstance().mouseHandler;
            baseX = handler.xpos();
            baseY = handler.ypos();
            offsetX = x - handler.xpos();
            offsetY = y - (window.getHeight() - (int) handler.ypos() - 1);
        } catch (RuntimeException | LinkageError e) {
            offsetX = 0;
            offsetY = 0;
        }
    }

    private static volatile Cursor nativeCursor;

    /** The cursor shown over the window, null for the arrow. */
    public static Cursor getNativeCursor() {
        return nativeCursor;
    }

    static Cursor mcc$currentCursor() {
        return nativeCursor;
    }

    /**
     * Shows a native cursor over the window (null restores the arrow) and returns the one shown before. The GLFW cursor is created and set on the
     * render thread (now when called there).
     */
    public static Cursor setNativeCursor(Cursor cursor) throws legacyconnector.v1_7_10.org.lwjgl.LWJGLException {
        Cursor previous = nativeCursor;
        nativeCursor = cursor;
        var mc = net.minecraft.client.Minecraft.getInstance();
        Runnable apply = () -> {
            Cursor wanted = nativeCursor;
            long handle = wanted == null ? 0L : wanted.mcc$handle();
            org.lwjgl.glfw.GLFW.glfwSetCursor(mc.getWindow().getWindow(), handle);
        };
        if (mc.isSameThread()) apply.run();
        else mc.execute(apply);
        return previous;
    }


    public static int getButtonCount() {
        return 8;
    }

    /** The mouse always has a wheel on GLFW. */
    public static boolean hasWheel() {
        return true;
    }

    /** The game owns the mouse (GLFW); mods that recreate it to change its mode get a no-op. */
    public static void create() {
    }

    public static void destroy() {
    }

    /** LWJGL 2's button names: "BUTTON0", "BUTTON1", ... */
    public static String getButtonName(int button) {
        return button >= 0 && button < getButtonCount() ? "BUTTON" + button : null;
    }

    /** LWJGL 2's {@code getButtonIndex(name)}: the index of "BUTTON0", "BUTTON1", ... or -1. */
    public static int getButtonIndex(String name) {
        for (int i = 0; i < getButtonCount(); i++) if (("BUTTON" + i).equalsIgnoreCase(name)) return i;
        return -1;
    }

    /** When the current event happened (System.nanoTime() clock; events are delivered as they occur). */
    public static long getEventNanoseconds() {
        return System.nanoTime();
    }
}
