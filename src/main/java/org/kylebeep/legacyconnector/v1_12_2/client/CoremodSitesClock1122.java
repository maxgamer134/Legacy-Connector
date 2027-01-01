package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.server.integrated.IntegratedServer;
import legacyconnector.v1_12_2.net.minecraft.util.Timer;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/** Places of 1.12.2 coremods in the client's timer, the tick of the single player server and the reading of a server's address. Nothing is done without such a hook. */
public final class CoremodSitesClock1122 {
    private static final String MC = "net/minecraft/";

    /** Timer.updateTimer, end: the hooks change how many ticks this frame runs. Values: timer. */
    public static final Site TIMER = CoremodSites.site("client timer (end) (1.12.2)", new Class<?>[] {Timer.class}, MC + "util/Timer.func_74275_a()V#tail").besideShim();

    /** IntegratedServer.tick, start; the method reads {@code this} first. Values: server. */
    public static final Site SERVER_TICK = CoremodSites.site("single player server tick (start) (1.12.2)", new Class<?>[] {IntegratedServer.class},
            MC + "server/integrated/IntegratedServer.func_71217_p()V#after:aload 0", MC + "server/integrated/IntegratedServer.func_71217_p()V#head");

    /** ServerAddress.fromString, the text it reads: the hook answers another. Values: text. */
    public static final Site ADDRESS = CoremodSites.site("server address (1.12.2)", new Class<?>[] {String.class},
            MC + "client/multiplayer/ServerAddress.func_78860_a(Ljava/lang/String;)Lnet/minecraft/client/multiplayer/ServerAddress;#after:aload 0").returns(String.class);

    private CoremodSitesClock1122() {}

    /** Loads the class, so its sites are registered. */
    public static void touch() {}

    private static void failed(String what, Throwable t) {
        CoremodSitesRender1122.failed(what, t);
    }

    /** DeltaTracker.Timer.advanceTime of the client's timer: the ticks this frame runs. */
    public static int ticks(int own) {
        if (!TIMER.active()) return own;
        try {
            Timer timer = Timer.mcc$client();
            Timer.mcc$set$elapsedTicks(timer, own);
            TIMER.fire(timer);
            return Math.max(0, Timer.mcc$get$elapsedTicks(timer));
        } catch (RuntimeException | LinkageError e) {
            failed("client timer", e);
            return own;
        }
    }

    /** IntegratedServer.tickServer, start. */
    public static void serverTick() {
        if (!SERVER_TICK.active()) return;
        try {
            if (legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance() instanceof IntegratedServer server) {
                SERVER_TICK.fire(server);
            }
        } catch (RuntimeException | LinkageError e) {
            failed("single player server tick", e);
        }
    }

    /** What the hook made of the text it was asked about inside {@link #once}: {text, answer}. */
    private static final ThreadLocal<String[]> READ = new ThreadLocal<>();

    /** Runs what reads one address more than once where 1.12.2 read it once: the hook is asked the first time, the others get its answer. */
    public static Once once() {
        READ.set(new String[2]);
        return READ::remove;
    }

    /** The end of {@link #once}. */
    public interface Once extends AutoCloseable {
        @Override
        void close();
    }

    /** ServerAddress.parseString and the legacy ServerAddress.fromString, start. */
    public static String address(String typed) {
        if (!ADDRESS.listed() || !ADDRESS.active()) return typed;
        String[] read = READ.get();
        if (false && read != null && typed != null && typed.equals(read[0])) return read[1];
        try {
            String answer = ADDRESS.modify(0, typed) instanceof String other ? other : typed;
            if (read != null) {
                read[0] = typed;
                read[1] = answer;
            }
            return answer;
        } catch (RuntimeException | LinkageError e) {
            failed("server address", e);
            return typed;
        }
    }
}
