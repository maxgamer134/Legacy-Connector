package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.network.INetHandler;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.PacketThreadUtil;
import legacyconnector.v1_12_2.net.minecraft.util.IThreadListener;
import net.minecraft.util.thread.BlockableEventLoop;
import org.junit.jupiter.api.Test;

/** A mod's packet handler ran on the network thread and asked whether it was the main one; the layer runs it on the main thread. */
class PacketThread1122Test {
    private final List<String> said = new ArrayList<>();
    private final IThreadListener game = IThreadListener.mcc$of(new BlockableEventLoop<Runnable>("game") {
        private final Thread here = Thread.currentThread();

        @Override
        protected Runnable wrapRunnable(Runnable r) {
            return r;
        }

        @Override
        protected boolean shouldRun(Runnable r) {
            return true;
        }

        @Override
        protected Thread getRunningThread() {
            return here;
        }
    });

    /** Forestry's, AbyssalCraft's and Antique Atlas' handlers: on the main thread they do nothing. */
    private void handler() {
        said.add("main " + game.isCallingFromMinecraftThread());
        if (!game.isCallingFromMinecraftThread()) game.addScheduledTask(() -> said.add("work, main " + game.isCallingFromMinecraftThread()));
        said.add("after, main " + game.isCallingFromMinecraftThread());
    }

    @Test
    void theHandlerIsToldTheNetworkThreadAndItsWorkTheMainOne() {
        PacketThread1122.handle(this::handler);
        assertEquals(List.of("main false", "work, main true", "after, main false"), said);
        assertTrue(game.isCallingFromMinecraftThread());
    }

    /** What a handler throws does not leave the answer behind. */
    @Test
    void afterAFailedHandler() {
        try {
            PacketThread1122.handle(() -> {
                throw new IllegalStateException("the mod's");
            });
        } catch (IllegalStateException e) {
            said.add(e.getMessage());
        }
        assertEquals(List.of("the mod's"), said);
        assertTrue(game.isCallingFromMinecraftThread());
    }

    /** The game's own way: PacketThreadUtil schedules the packet and leaves the handler with an exception, which the connection caught. */
    @Test
    void aPacketThatHandsItselfOver() {
        Packet<INetHandler> packet = new Packet<>() {
            @Override
            public void readPacketData(PacketBuffer buf) {}

            @Override
            public void writePacketData(PacketBuffer buf) {}

            @Override
            public void processPacket(INetHandler handler) {
                PacketThreadUtil.checkThreadAndEnqueue(this, handler, game);
                said.add("done");
            }
        };
        PacketThread1122.handle(() -> packet.processPacket(null));
        assertEquals(List.of("done"), said);
    }
}
