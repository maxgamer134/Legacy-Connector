package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.network.ThreadQuickExitException;

/**
 * Since 1.8 a mod's packet handler ran on the network thread ({@code NetworkManager.channelRead0} handled the packet at once; 1.7.10 queued it for the main
 * thread). Here it runs on the main thread, where its work is safe, but is told what it was told then: this is not the main thread. Some mods hand their work
 * over only on that answer and do nothing otherwise. What the handler schedules runs at once and is told the main thread.
 */
public final class PacketThread1122 {
    private static final ThreadLocal<Boolean> HANDLING = new ThreadLocal<>();

    private PacketThread1122() {}

    /** Whether a packet handler is asking, not the work it scheduled. */
    public static boolean handling() {
        return HANDLING.get() != null;
    }

    /** Runs a mod's handler of a packet that arrived. */
    public static void handle(Runnable handler) {
        as(Boolean.TRUE, () -> {
            try {
                handler.run();
            } catch (ThreadQuickExitException e) {
                // PacketThreadUtil has scheduled the packet and leaves the handler this way; the game's connection caught it too
            }
        });
    }

    /** Runs work that was handed to the main thread. */
    public static void scheduled(Runnable work) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) {
            Runnable task = work;
            work = () -> Client.run(task);
        }
        if (HANDLING.get() == null) work.run();
        else as(null, work);
    }

    /** 1.12.2 emptied its queue of tasks at the start of every frame, before the ticks, and a task may draw (into a framebuffer of its own) as a tick event may. */
    private static final class Client {
        static void run(Runnable task) {
            org.kylebeep.legacyconnector.v1_7_10.client.TickDrawing.during(task);
        }
    }

    private static void as(Boolean handling, Runnable run) {
        Boolean before = HANDLING.get();
        set(handling);
        try {
            run.run();
        } finally {
            set(before);
        }
    }

    private static void set(Boolean handling) {
        if (handling == null) HANDLING.remove();
        else HANDLING.set(handling);
    }
}
