package legacyconnector.v1_12_2.org.lwjgl.input;

/** LWJGL 2 mouse polling for 1.12.2 mods: the 1.7.10 shim's implementation on the modern window. */
public class Mouse extends legacyconnector.v1_7_10.org.lwjgl.input.Mouse {
    /** LWJGL 2's wheel delta for the current event, which mods change by reflection: the accessors keep it in {@link #wheelOfEvent}. */
    @Deprecated
    private static int event_dwheel;
    private static volatile int wheelOfEvent;

    public static int mcc$get$event_dwheel() {
        return wheelOfEvent;
    }

    public static void mcc$set$event_dwheel(int value) {
        wheelOfEvent = value;
    }

    public static int mcc$getEventWheel() {
        return wheelOfEvent;
    }

    public static void mcc$setEventWheel(int wheel) {
        wheelOfEvent = wheel;
    }


    /** Shows the cursor over the window (null restores the arrow) and returns the one shown before. */
    public static Cursor setNativeCursor(Cursor cursor) throws legacyconnector.v1_12_2.org.lwjgl.LWJGLException {
        Cursor old = getNativeCursor();
        try {
            legacyconnector.v1_7_10.org.lwjgl.input.Mouse.setNativeCursor(cursor);
        } catch (legacyconnector.v1_7_10.org.lwjgl.LWJGLException e) {
            throw new legacyconnector.v1_12_2.org.lwjgl.LWJGLException(e.getMessage(), e);
        }
        return old;
    }

    /** The cursor shown over the window; null for the arrow (and for one a mod of another version shows). */
    public static Cursor getNativeCursor() {
        return legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getNativeCursor() instanceof Cursor c ? c : null;
    }

    private static boolean clipMouseCoordinatesToWindow = !Boolean.getBoolean("org.lwjgl.input.Mouse.allowNegativeMouseCoords");

    /** Whether positions outside the window are cut to its edge: those of a held mouse are; a free one is where the game's window reports it. */
    public static boolean isClipMouseCoordinatesToWindow() {
        return clipMouseCoordinatesToWindow;
    }

    public static void setClipMouseCoordinatesToWindow(boolean clip) {
        clipMouseCoordinatesToWindow = clip;
        org.kylebeep.legacyconnector.core.input.GrabbedPointer.GAME.clip = clip;
    }

    /** LWJGL 2 names BUTTON0 through BUTTON15, independent of the current device. */
    public static int getButtonIndex(String buttonName) {
        if (buttonName == null || !buttonName.startsWith("BUTTON")) return -1;
        try {
            int i = Integer.parseInt(buttonName.substring(6));
            return i >= 0 && i < 16 && buttonName.equals("BUTTON" + i) ? i : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** LWJGL 2 sampled the device into its event queue here; the modern window delivers its input by callbacks. */
    public static void poll() {
    }

    /** The cursor is the modern window's. */
    public static void updateCursor() {
    }

    // The event being handled: while a 1.12.2 mouse event is dispatched (a legacy screen's handleMouseInput, Forge's GuiScreenEvent.MouseInputEvent
    // and InputEvent.MouseInputEvent) its LWJGL 2 state is in InputEvent1122; otherwise the 1.7.10 shim's (the event being played).

    public static int getEventButton() {
        return org.kylebeep.legacyconnector.v1_12_2.client.InputEvent1122.mouseDispatching
                ? org.kylebeep.legacyconnector.v1_12_2.client.InputEvent1122.eventButton : legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getEventButton();
    }

    public static boolean getEventButtonState() {
        return org.kylebeep.legacyconnector.v1_12_2.client.InputEvent1122.mouseDispatching
                ? org.kylebeep.legacyconnector.v1_12_2.client.InputEvent1122.eventButtonState : legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getEventButtonState();
    }

    public static int getEventX() {
        return org.kylebeep.legacyconnector.v1_12_2.client.InputEvent1122.mouseDispatching
                ? org.kylebeep.legacyconnector.v1_12_2.client.InputEvent1122.eventX : legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getEventX();
    }

    public static int getEventY() {
        return org.kylebeep.legacyconnector.v1_12_2.client.InputEvent1122.mouseDispatching
                ? org.kylebeep.legacyconnector.v1_12_2.client.InputEvent1122.eventY : legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getEventY();
    }

    public static int getEventDWheel() {
        return org.kylebeep.legacyconnector.v1_12_2.client.InputEvent1122.mouseDispatching
                ? wheelOfEvent : legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getEventDWheel();
    }
}
