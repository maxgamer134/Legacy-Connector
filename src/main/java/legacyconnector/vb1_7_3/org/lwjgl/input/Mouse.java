package legacyconnector.vb1_7_3.org.lwjgl.input;

/** LWJGL 2 mouse polling on top of the modern game's window. */
public class Mouse {
    /**
     * Only a client has a window. On a dedicated server (Beta client mods' hooks run there for each player) every answer is "no input": a
     * load of the client's Minecraft class there fails, and the loader logs each attempt, so the shim must not try.
     */
    private static boolean window() {
        var dist = net.neoforged.fml.loading.FMLEnvironment.dist;
        return dist != null && dist.isClient();
    }

    public static boolean isButtonDown(int button) {
        try {
            if (org.kylebeep.legacyconnector.core.input.MouseButtons.forced(button)) return true;
            if (!window()) return false;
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
        if (window()) Handler.poll();
    }

    public static int getX() {
        if (!window()) return 0;
        try {
            mcc$poll();
            if (!Handler.grabbed() && Handler.xpos() != baseX) offsetX = 0;
            return (int) (org.kylebeep.legacyconnector.core.input.GrabbedPointer.GAME.x() + (Handler.grabbed() ? 0 : offsetX));
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    /** LWJGL 2's origin is the bottom left. */
    public static int getY() {
        if (!window()) return 0;
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            mcc$poll();
            if (!Handler.grabbed() && Handler.ypos() != baseY) offsetY = 0;
            return (int) (mc.getWindow().getHeight() - (int) org.kylebeep.legacyconnector.core.input.GrabbedPointer.GAME.y() - 1 + (Handler.grabbed() ? 0 : offsetY));
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    private static double lastX = Double.NaN;
    private static double lastY = Double.NaN;
    private static volatile int wheel;

    /** Scroll steps (one notch is 120, as in LWJGL 2) the game has seen since the last {@link #getDWheel()}. */
    public static void mcc$scrolled(double vertical) {
        wheel += (int) Math.round(vertical * 120.0D);
    }

    /** Movement since the last call, in window pixels (up is positive in LWJGL 2's y axis). */
    public static int getDX() {
        if (!window()) return 0;
        try {
            double x = net.minecraft.client.Minecraft.getInstance().mouseHandler.xpos();
            int d = Double.isNaN(lastX) ? 0 : (int) (x - lastX);
            lastX = x;
            return d;
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    public static int getDY() {
        if (!window()) return 0;
        try {
            double y = net.minecraft.client.Minecraft.getInstance().mouseHandler.ypos();
            int d = Double.isNaN(lastY) ? 0 : (int) (lastY - y);
            lastY = y;
            return d;
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    /** The events a mod's per-frame hook may poll ({@code HookInputB173}): x, y, button, pressed, wheel each. */
    private static final class Turn {
        final java.util.ArrayDeque<int[]> waiting;
        int[] now;
        boolean polled;

        Turn(java.util.List<int[]> events) { waiting = new java.util.ArrayDeque<>(events); }
    }

    private static final ThreadLocal<Turn> TURN = new ThreadLocal<>();

    /** Runs a hook with these events waiting for {@link #next()}; true when it polled. What it leaves is dropped. */
    public static boolean mcc$turn(java.util.List<int[]> events, Runnable hook) {
        Turn before = TURN.get(), turn = new Turn(events);
        TURN.set(turn);
        try {
            hook.run();
        } finally {
            if (before == null) TURN.remove(); else TURN.set(before);
        }
        return turn.polled;
    }

    /** One number of the event the hook on this thread polled last, or the answer without one. */
    private static int event(int index, java.util.function.IntSupplier otherwise) {
        Turn turn = TURN.get();
        return turn != null && turn.now != null ? turn.now[index] : otherwise.getAsInt();
    }

    public static int getEventX() {
        return event(0, Mouse::getX);
    }

    public static int getEventY() {
        return event(1, Mouse::getY);
    }

    public static int getEventDX() {
        return getDX();
    }

    public static int getEventDY() {
        return getDY();
    }

    /** LWJGL 2's {@code setGrabbed} dropped the movement and wheel counted so far, which happened whenever a screen opened over the game. */
    public static void mcc$resetMotion() {
        wheel = 0;
        lastX = Double.NaN;
        lastY = Double.NaN;
    }

    public static int getDWheel() {
        int w = wheel;
        wheel = 0;
        return w;
    }

    public static boolean isGrabbed() {
        if (!window()) return false;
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

    public static boolean next() {
        Turn turn = TURN.get();
        if (turn == null) return false;
        turn.polled = true;
        turn.now = turn.waiting.poll();
        return turn.now != null;
    }

    /** The button event being handled (FML's MouseInputEvent and Forge's MouseEvent handlers read it); -1 for none. */
    private static volatile int eventButton = -1;
    private static volatile boolean eventButtonState;

    public static void mcc$setEvent(int button, boolean state) {
        eventButton = button;
        eventButtonState = state;
    }

    public static int getEventButton() {
        return event(2, () -> eventButton);
    }

    public static boolean getEventButtonState() {
        return event(3, () -> eventButtonState ? 1 : 0) != 0;
    }

    /** While a legacy screen handles one mouse event ({@code GuiScreen.handleMouseInput}), its own wheel movement (0 for clicks). */
    private static volatile int eventWheel;
    private static volatile boolean inScreenEvent;

    public static void mcc$setEventWheel(int dwheel, boolean active) {
        eventWheel = dwheel;
        inScreenEvent = active;
    }

    public static int getEventDWheel() {
        return event(4, () -> inScreenEvent ? eventWheel : wheel);
    }

    /** Moves the pointer to (x, y) in window pixels, y from the bottom (LWJGL 2's origin). */
    public static void setCursorPosition(int x, int y) {
        if (!window()) return;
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
            baseX = Handler.xpos();
            baseY = Handler.ypos();
            offsetX = x - Handler.xpos();
            offsetY = y - (window.getHeight() - (int) Handler.ypos() - 1);
        } catch (RuntimeException | LinkageError e) {
            offsetX = 0;
            offsetY = 0;
        }
    }

    private static volatile Cursor nativeCursor;

    static Cursor mcc$currentCursor() {
        return nativeCursor;
    }

    /**
     * Shows a native cursor over the window (null restores the arrow) and returns the one shown before. The GLFW cursor is created and set on the
     * render thread (now when called there).
     */
    public static Cursor setNativeCursor(Cursor cursor) throws legacyconnector.vb1_7_3.org.lwjgl.LWJGLException {
        Cursor previous = nativeCursor;
        nativeCursor = cursor;
        if (!window()) return previous;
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

    /** The game's mouse handler, kept in a holder so a dedicated server never loads the client class to verify this one. */
    private static final class Handler {
        static void poll() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null || mc.mouseHandler == null || mc.getWindow() == null) return;
            org.kylebeep.legacyconnector.core.input.GrabbedPointer.GAME.poll(xpos(), ypos(), grabbed(), mc.getWindow().getWidth(), mc.getWindow().getHeight());
        }
        static double xpos() { return net.minecraft.client.Minecraft.getInstance().mouseHandler.xpos(); }
        static double ypos() { return net.minecraft.client.Minecraft.getInstance().mouseHandler.ypos(); }
        static boolean grabbed() { return net.minecraft.client.Minecraft.getInstance().mouseHandler.isMouseGrabbed(); }
    }
}
