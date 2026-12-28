package org.kylebeep.legacyconnector.core.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.util.thread.ReentrantBlockableEventLoop;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** An old mod's packet receiver keeps the order it had on the network thread: what it queues runs before the next packet ({@link ReceiverTasks}). */
public class ReceiverOrderTest {
    /** A game loop wired as {@code BlockableEventLoopReceiverTasksMixin} wires the game's, on the test's thread. */
    public static final class Loop extends ReentrantBlockableEventLoop<Runnable> {
        private final Thread thread = Thread.currentThread();

        public Loop() {
            super("test");
        }

        @Override
        public void schedule(Runnable task) {
            if (!ReceiverTasks.keep(this, task)) super.schedule(task);
        }

        @Override
        public void managedBlock(BooleanSupplier done) {
            ReceiverTasks.release(this);
            super.managedBlock(done);
        }

        @Override
        protected Runnable wrapRunnable(Runnable task) {
            return task;
        }

        @Override
        protected boolean shouldRun(Runnable task) {
            return true;
        }

        @Override
        protected Thread getRunningThread() {
            return thread;
        }

        public void runQueued() {
            runAllTasks();
        }
    }

    /** A chunk source's executor: same thread, not a game loop. */
    private static final class OtherExecutor extends BlockableEventLoop<Runnable> {
        private final Thread thread = Thread.currentThread();

        OtherExecutor() {
            super("other");
        }

        @Override
        public void schedule(Runnable task) {
            if (!ReceiverTasks.keep(this, task)) super.schedule(task);
        }

        @Override
        protected Runnable wrapRunnable(Runnable task) {
            return task;
        }

        @Override
        protected boolean shouldRun(Runnable task) {
            return true;
        }

        @Override
        protected Thread getRunningThread() {
            return thread;
        }
    }

    private final List<String> order = new ArrayList<>();
    private final Loop loop = new Loop();

    /** As from the network thread: the packets are queued tasks of the loop. */
    private void packets(Runnable... handlers) {
        for (Runnable handler : handlers) loop.schedule(handler);
        loop.runQueued();
    }

    @Test
    void withoutItWhatAReceiverQueuesRunsBehindTheNextPacket() {
        packets(() -> loop.execute(() -> order.add("spawn")), () -> order.add("passengers"));
        assertEquals(List.of("passengers", "spawn"), order);
    }

    @Test
    void whatAReceiverQueuesRunsAfterItAndBeforeTheNextPacket() {
        packets(() -> ReceiverTasks.run(() -> {
            loop.execute(() -> order.add("spawn"));
            order.add("rest of the receiver");
        }), () -> order.add("passengers"));
        assertEquals(List.of("rest of the receiver", "spawn", "passengers"), order);
    }

    @Test
    void whatAKeptTaskQueuesAgainWaitsItsTurn() {
        Runnable[] again = new Runnable[1];
        int[] runs = {0};
        again[0] = () -> {
            order.add("task " + ++runs[0]);
            if (runs[0] < 3) loop.execute(again[0]);
        };
        packets(() -> ReceiverTasks.run(() -> loop.execute(again[0])), () -> order.add("next packet"));
        assertEquals(List.of("task 1", "next packet", "task 2", "task 3"), order);
    }

    @Test
    void aPacketDeliveredByAKeptTaskKeepsItsOwnOrderAfterTheReceiver() {
        packets(() -> ReceiverTasks.run(() -> {
            loop.execute(() -> ReceiverTasks.run(() -> {
                loop.execute(() -> order.add("inner task"));
                order.add("inner receiver");
            }));
            order.add("outer receiver");
        }));
        assertEquals(List.of("outer receiver", "inner receiver", "inner task"), order);
    }

    @Test
    void aTaskQueuedOutsideAReceiverWaitsItsTurn() {
        packets(() -> {
            loop.execute(() -> order.add("queued"));
            order.add("handler");
        }, () -> order.add("next packet"));
        assertEquals(List.of("handler", "next packet", "queued"), order);
    }

    @Test
    void aTaskFromAnotherThreadIsNotHeld() {
        packets(() -> ReceiverTasks.run(() -> {
            Thread other = new Thread(() -> loop.execute(() -> order.add("from another thread")));
            other.start();
            try {
                other.join();
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        }), () -> order.add("next packet"));
        assertEquals(List.of("next packet", "from another thread"), order);
    }

    @Test
    void aReceiverThatWaitsForItsTaskGetsItRun() {
        boolean[] done = {false};
        packets(() -> ReceiverTasks.run(() -> {
            loop.execute(() -> done[0] = true);
            loop.managedBlock(() -> done[0]);
            order.add("waited");
        }));
        assertEquals(List.of("waited"), order);
    }

    @Test
    void anotherExecutorOfTheThreadKeepsItsTasks() {
        OtherExecutor other = new OtherExecutor();
        ReceiverTasks.run(() -> {
            other.schedule(() -> order.add("chunk"));
            assertTrue(other.pollTask(), "it is in the executor's own queue");
        });
        assertEquals(List.of("chunk"), order);
    }

    @Test
    void aReceiverThatFailsStillHasItsTasksRun() {
        packets(() -> {
            try {
                ReceiverTasks.run(() -> {
                    loop.execute(() -> order.add("queued before the failure"));
                    throw new IllegalStateException("receiver");
                });
            } catch (IllegalStateException e) {
                order.add("failed");
            }
        });
        assertEquals(List.of("queued before the failure", "failed"), order);
    }

    /** The receivers need a connection and a player, so their wiring is read from the classes. */
    @Test
    void bothFabricReceiversGoThroughIt() throws IOException {
        for (String owner : new String[] {"org/kylebeep/legacyconnector/fabric/v1_20_1/FabricClientNetworking",
                "org/kylebeep/legacyconnector/fabric/v1_20_1/FabricNetworking"}) {
            ClassNode node = read(owner);
            MethodNode receive = node.methods.stream().filter(m -> m.name.equals("receive") && m.desc.endsWith("IPayloadContext;)Z")).findFirst().orElseThrow();
            assertTrue(calls(receive, "org/kylebeep/legacyconnector/core/network/ReceiverTasks", "run"), owner);
            assertTrue(!calls(receive, null, "receive"), owner + " calls the mod's receiver outside of it");
        }
    }

    @Test
    void theClientsScheduledTaskOfOneTwelveIsTheListenersThatRunsAtOnce() throws IOException {
        ClassNode node = read("legacyconnector/v1_12_2/net/minecraft/client/Minecraft");
        MethodNode schedule = node.methods.stream().filter(m -> m.name.equals("addScheduledTask") && m.desc.startsWith("(Ljava/lang/Runnable;)")).findFirst().orElseThrow();
        // the client itself is touched in a holder class only: a dedicated server verifies this one
        String holder = "legacyconnector/v1_12_2/net/minecraft/client/Minecraft$ClientTasks";
        assertTrue(calls(schedule, holder, "add"));
        MethodNode add = read(holder).methods.stream().filter(m -> m.name.equals("add")).findFirst().orElseThrow();
        assertTrue(calls(add, "legacyconnector/v1_12_2/net/minecraft/util/IThreadListener", "mcc$of"));
    }

    private static boolean calls(MethodNode method, String owner, String name) {
        for (AbstractInsnNode in : method.instructions) {
            if (in instanceof MethodInsnNode c && c.name.equals(name) && (owner == null || c.owner.equals(owner))) return true;
        }
        return false;
    }

    private static ClassNode read(String name) throws IOException {
        ClassNode node = new ClassNode();
        try (InputStream in = ReceiverOrderTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            new ClassReader(in).accept(node, 0);
        }
        return node;
    }
}
