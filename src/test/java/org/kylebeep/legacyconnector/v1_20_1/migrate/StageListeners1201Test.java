package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.ForgeApi1201;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforgespi.language.IModInfo;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameEvents;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201;

/**
 * Each way a translated mod can listen to a level stage, registered as its jar does and posted on a real bus: the pose of {@link StageModelView1201} is there
 * in all of them. The listeners only note what they see: the guard of the annotated ones keeps a failure for itself while the game loads.
 */
public class StageListeners1201Test {
    private static final Matrix4f VIEW = new Matrix4f().rotationX(0.4F).rotateY(2);
    private static final String MOD = "stagemod";

    /** A stage that counts how often the layer asks for its pose stack, which it does once each time it enters a listener. */
    public static final class Posted extends RenderLevelStageEvent {
        int asked;

        Posted() {
            super(RenderLevelStageEvent.Stage.AFTER_PARTICLES, null, new PoseStack(), VIEW, new Matrix4f(), 0, null, null, null);
        }

        @Override
        public PoseStack getPoseStack() {
            asked++;
            return super.getPoseStack();
        }
    }

    /** What the mod's listener does and saw. */
    private static final class Seen {
        int runs, askedBefore;
        boolean asks = true, throwsAfter, leavesPushed;
        Matrix4f pose, system;

        void onStage(RenderLevelStageEvent event) {
            runs++;
            askedBefore = ((Posted) event).asked;
            if (asks) {
                pose = new Matrix4f(StageModelView1201.pose(event).last().pose());
                system = new Matrix4f(RenderSystem.getModelViewMatrix());
            }
            if (leavesPushed) event.getPoseStack().pushPose();
            if (throwsAfter) throw new IllegalStateException("the mod's own failure");
        }
    }

    public static final class Annotated {
        private final Seen seen;

        Annotated(Seen seen) {
            this.seen = seen;
        }

        @SubscribeEvent
        public void onStage(RenderLevelStageEvent event) {
            seen.onStage(event);
        }
    }

    private interface Way {
        void register(IEventBus bus, Seen seen);
    }

    private record Named(String name, Way way) {}

    private static final List<Named> ADDED = List.of(
            new Named("addListener(this::onStage)", (bus, seen) -> ForgeApi1201.addListenerSafe(bus, (Consumer<RenderLevelStageEvent>) seen::onStage)),
            new Named("addListener(priority, this::onStage)",
                    (bus, seen) -> ForgeApi1201.addListenerSafe(bus, EventPriority.HIGH, (Consumer<RenderLevelStageEvent>) seen::onStage)),
            new Named("addListener with the type the loader found", (bus, seen) -> {
                Consumer<RenderLevelStageEvent> listener = seen::onStage;
                ForgeApi1201.addListenerSafeTyped(bus, listener, RenderLevelStageEvent.class);
            }),
            new Named("addListener(priority, receiveCanceled, type, this::onStage)",
                    (bus, seen) -> ForgeApi1201.addListenerSafe(bus, EventPriority.NORMAL, false, RenderLevelStageEvent.class, seen::onStage)));

    private Object renderThread, flush, client, modIds;
    private ModContainer active;
    private final List<Matrix4f> flushed = new ArrayList<>();

    private static Object swap(Class<?> owner, String name, Object value) throws ReflectiveOperationException {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        Object before = f.get(null);
        f.set(null, value);
        return before;
    }

    private static ModContainer container() {
        IModInfo info = (IModInfo) Proxy.newProxyInstance(IModInfo.class.getClassLoader(), new Class<?>[] {IModInfo.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getModId", "getNamespace", "toString" -> MOD;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> method.getReturnType() == boolean.class ? false : method.getReturnType() == int.class ? 0 : null;
                });
        return new ModContainer(info) {
            @Override
            public IEventBus getEventBus() {
                return null;
            }
        };
    }

    @BeforeEach
    void aClientWithTheMod() throws ReflectiveOperationException {
        GameForTests.boot();
        renderThread = swap(RenderSystem.class, "renderThread", Thread.currentThread());
        flush = swap(StageModelView1201.class, "flush", (Runnable) () -> flushed.add(new Matrix4f(RenderSystem.getModelViewMatrix())));
        client = swap(LoadGuard1201.class, "client", true);
        modIds = swap(Forge1201Runtime.class, "modIds", Set.of(MOD));
        try {
            active = ModLoadingContext.get().getActiveContainer();
        } catch (RuntimeException e) {
            active = null; // no minecraft container in a unit test
        }
        ModLoadingContext.get().setActiveContainer(container());
        RenderSystem.getModelViewStack().pushMatrix().mul(VIEW);
        RenderSystem.applyModelViewMatrix();
    }

    @AfterEach
    void back() throws ReflectiveOperationException {
        RenderSystem.getModelViewStack().clear(); // also what a listener that was not left would have kept for the next test
        RenderSystem.applyModelViewMatrix();
        ModLoadingContext.get().setActiveContainer(active);
        swap(Forge1201Runtime.class, "modIds", modIds);
        swap(LoadGuard1201.class, "client", client);
        swap(StageModelView1201.class, "flush", flush);
        swap(RenderSystem.class, "renderThread", renderThread);
    }

    private static void near(Matrix4f expected, Matrix4f actual, String way) {
        assertTrue(actual != null && expected.equals(actual, 1.0E-5F), () -> way + ": " + expected + " but was " + actual);
    }

    /** The listener had 1.20.1's pose and model view, was entered once, and everything is as it was after it. */
    private void whole(String way, Seen seen) {
        assertEquals(1, seen.runs, way);
        near(VIEW, seen.pose, way + ", pose");
        near(new Matrix4f(), seen.system, way + ", model view while it runs");
        assertEquals(1, seen.askedBefore, way + ": entered once");
        assertEquals(2, flushed.size(), way + ": the buffers are drawn before and after");
        near(VIEW, RenderSystem.getModelViewMatrix(), way + ", model view after it");
        near(VIEW, new Matrix4f(RenderSystem.getModelViewStack()), way + ", stack after it");
        flushed.clear();
    }

    /** Posts a stage; what a listener threw through the bus is the answer. */
    private static RuntimeException post(IEventBus bus, Posted stage) {
        try {
            bus.post(stage);
            return null;
        } catch (RuntimeException e) {
            return e;
        }
    }

    private static Seen annotated(Seen seen) throws ReflectiveOperationException {
        Annotated target = new Annotated(seen);
        try (GameEvents game = new GameEvents()) {
            ForgeApi1201.busRegister(NeoForge.EVENT_BUS, target);
            try {
                post(NeoForge.EVENT_BUS, new Posted());
            } finally {
                ForgeApi1201.busUnregister(NeoForge.EVENT_BUS, target);
            }
        }
        return seen;
    }

    @Test
    void aListenerAddedByReferenceHasTheWholePose() {
        for (Named n : ADDED) {
            IEventBus bus = BusBuilder.builder().build();
            Seen seen = new Seen();
            n.way.register(bus, seen);
            post(bus, new Posted());
            whole(n.name, seen);
        }
    }

    @Test
    void anAnnotatedHandlerHasTheWholePose() throws ReflectiveOperationException {
        whole("@SubscribeEvent", annotated(new Seen()));
    }

    @Test
    void anAddedListenerThatThrowsLeavesNothingBehind() {
        for (Named n : ADDED) {
            IEventBus bus = BusBuilder.builder().build();
            Seen seen = new Seen();
            seen.throwsAfter = true;
            n.way.register(bus, seen);
            RuntimeException thrown = post(bus, new Posted());
            assertTrue(thrown instanceof IllegalStateException, n.name + " threw " + thrown);
            whole(n.name, seen);
        }
    }

    @Test
    void anAnnotatedHandlerThatThrowsLeavesNothingBehind() throws ReflectiveOperationException {
        Seen seen = new Seen();
        seen.throwsAfter = true;
        whole("@SubscribeEvent", annotated(seen));
    }

    /** The same guard takes off what a listener left on the frame's pose stack. */
    @Test
    void whatAnAddedListenerLeavesPushedIsTakenOff() {
        for (Named n : ADDED) {
            IEventBus bus = BusBuilder.builder().build();
            Seen seen = new Seen();
            seen.leavesPushed = true;
            n.way.register(bus, seen);
            Posted stage = new Posted();
            post(bus, stage);
            assertEquals(1, seen.runs, n.name);
            assertTrue(stage.getPoseStack().clear(), n.name);
        }
    }

    /** A dedicated server and a mod that is not translated: the event is not asked for anything. */
    @Test
    void nothingIsAskedWhereItIsNotNeeded() throws ReflectiveOperationException {
        for (boolean server : new boolean[] {true, false}) {
            swap(LoadGuard1201.class, "client", !server);
            swap(Forge1201Runtime.class, "modIds", server ? Set.of(MOD) : Set.of("anothermod"));
            for (Named n : ADDED) {
                IEventBus bus = BusBuilder.builder().build();
                Seen seen = new Seen();
                seen.asks = false;
                n.way.register(bus, seen);
                Posted stage = new Posted();
                post(bus, stage);
                assertEquals(1, seen.runs, n.name);
                assertEquals(0, stage.asked, n.name);
            }
        }
    }
}
