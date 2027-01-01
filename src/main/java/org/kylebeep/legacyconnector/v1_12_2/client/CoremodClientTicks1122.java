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

    /** The attack key, right before the block under the crosshair is hit (1.12.2): true leaves the hit out. Value: the game. */
    public static final Site BLOCK_HIT = CoremodSites.site("attack key (before the block is hit, 1.12.2)", new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.client.Minecraft.class},
            "net/minecraft/client/Minecraft.func_147116_af()V#before:func_180511_b(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)Z").returns(boolean.class);

    /** {@link #BLOCK_HIT}, asked. */
    public static boolean blockHit() {
        return BLOCK_HIT.active() && BLOCK_HIT.cancels(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
    }

    private static final String LOAD = "net/minecraft/client/Minecraft.func_71403_a(Lnet/minecraft/client/multiplayer/WorldClient;)V#tail",
            LOAD_SAYING = "net/minecraft/client/Minecraft.func_71353_a(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V#tail";
    /** Minecraft.loadWorld, last thing: on joining, on each dimension change and on leaving (no world). Values: the world, as 1.7.10 and as 1.12.2, the message. */
    public static final Site WORLD_SET = CoremodSites.site("client world set", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient.class,
            legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient.class, String.class}, LOAD, LOAD_SAYING).returns(void.class);

    private static final String LEAVING = "net/minecraft/client/Minecraft.func_71353_a(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V#after:";
    /**
     * Minecraft.loadWorld without a world, while the game still has its own server. Values: that server as 1.7.10 and as 1.12.2, none after a game on
     * another's server.
     */
    public static final Site LEAVES_SERVER = CoremodSites.site("client leaves (server)", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.server.integrated.IntegratedServer.class,
            legacyconnector.v1_12_2.net.minecraft.server.integrated.IntegratedServer.class},
            LEAVING + "getfield net/minecraft/client/Minecraft.field_71437_Z Lnet/minecraft/server/integrated/IntegratedServer;").returns(void.class);
    /** 1.12.2's loadWorld without a world, after the renderer's data were reset. */
    public static final Site LEFT = CoremodSites.site("client left", new Class<?>[0],
            LEAVING + "invokevirtual net/minecraft/client/renderer/EntityRenderer.func_190564_k()V").returns(void.class);

    public static void leavesServer(boolean own) {
        if (LEAVES_SERVER.active()) LEAVES_SERVER.fire(own ? legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getIntegratedServer() : null,
                own ? legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getIntegratedServer() : null);
    }

    public static void left() {
        if (LEFT.active()) LEFT.fire();
    }

    public static void worldSet(net.minecraft.world.level.Level level) {
        if (!WORLD_SET.active()) return;
        Object old = level == null ? null : legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        Object view = level == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        WORLD_SET.fire(old, view, "");
    }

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
