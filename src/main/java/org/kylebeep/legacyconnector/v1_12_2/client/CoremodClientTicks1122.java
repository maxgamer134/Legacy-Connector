package org.kylebeep.legacyconnector.v1_12_2.client;

import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Coremod hook places of {@code Minecraft.runTick} and {@code middleClickMouse}, which have the same names in 1.7.10 and 1.12.2: one place serves the hooks
 * of both, each gets the game object of its own version. In 1.21 they are {@code Minecraft.tick} and {@code pickBlock} (mixin {@code ClientMinecraftTickHookMixin}).
 */
public final class CoremodClientTicks1122 {
    private CoremodClientTicks1122() {}

    private static final String TICK = "net/minecraft/client/Minecraft.func_71407_l()V#";
    private static final Class<?>[] GAMES = {legacyconnector.v1_7_10.net.minecraft.client.Minecraft.class, legacyconnector.v1_12_2.net.minecraft.client.Minecraft.class};

    /** First thing in the client's tick: true leaves the tick out. Values: the game, as 1.7.10 and as 1.12.2. */
    public static final Site START = CoremodSites.site("client tick (start)", GAMES, TICK + "head-cancel", TICK + "head").returns(boolean.class);
    /** The same for hooks that only watch. */
    public static final Site STARTED = CoremodSites.site("client tick (started)", GAMES, TICK + "head").returns(void.class);
    /** Last thing in the client's tick. */
    public static final Site END = CoremodSites.site("client tick (end)", GAMES, TICK + "tail").returns(void.class);

    /** The pick block key, first thing: true leaves the picking out. */
    public static final Site PICK = CoremodSites.site("pick block key (start)", GAMES, "net/minecraft/client/Minecraft.func_147112_ai()V#head-cancel").returns(boolean.class);

    public static void touch() {}

    /** Whether a hook takes the pick block key over. */
    public static boolean picks() {
        return PICK.active() && PICK.cancels(games());
    }

    /** Whether a hook leaves this tick out. */
    public static boolean starts() {
        if (STARTED.listed() && STARTED.active()) STARTED.fire(games());
        return START.listed() && START.active() && START.cancels(games());
    }

    public static void ends() {
        if (END.listed() && END.active()) END.fire(games());
    }

    private static Object[] games() {
        return new Object[] {legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft(), legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft()};
    }
}
