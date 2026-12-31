package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.function.BooleanSupplier;
import net.minecraft.world.level.Level;

/**
 * A click on a block or entity of a mod of Minecraft 1.2.5 or older. Single player had one world and ran the mod's code once; here it runs on the client world
 * and again on the integrated server. Both runs would open the mod's GUI: the one of the server does, because its player, stacks and tile entities are the ones
 * that count ({@link SingleWorldGuis}), and the client's run only answers whether the click was used.
 */
public final class SingleWorldUse {
    private SingleWorldUse() {}

    private static final ThreadLocal<Integer> CLIENT = ThreadLocal.withInitial(() -> 0);

    /** Runs the click's callback of {@code legacy} (the mod's block or entity). */
    public static boolean run(Object legacy, Level level, BooleanSupplier click) {
        if (!level.isClientSide || !Mc125Host.singleWorld(legacy)) return click.getAsBoolean();
        CLIENT.set(CLIENT.get() + 1);
        try {
            return click.getAsBoolean();
        } finally {
            CLIENT.set(CLIENT.get() - 1);
        }
    }

    private static final ThreadLocal<Integer> GUI = ThreadLocal.withInitial(() -> 0);

    /** Runs code of a mod's GUI: drawing, ticks. */
    public static void inGui(Object gui, Runnable code) {
        if (!Mc125Host.active() || !Mc125Host.singleWorld(gui)) {
            code.run();
            return;
        }
        asGui(code);
    }

    /** Runs the input of a mod's GUI: what it changes in the world is changed on the server ({@link OneWorld125}). */
    public static void input(Object gui, Runnable code) {
        if (!Mc125Host.active() || !Mc125Host.singleWorld(gui)) {
            code.run();
            return;
        }
        OneWorld125.enter();
        try {
            asGui(code);
        } finally {
            OneWorld125.exit();
        }
    }

    static void asGui(Runnable code) {
        GUI.set(GUI.get() + 1);
        try {
            code.run();
        } finally {
            GUI.set(GUI.get() - 1);
        }
    }

    /** Whether the code of such a GUI is on this thread. */
    static boolean inGui() {
        return GUI.get() > 0;
    }

    /** Whether the client's run of such a click is on this thread. */
    public static boolean onClient() {
        return CLIENT.get() > 0;
    }
}
