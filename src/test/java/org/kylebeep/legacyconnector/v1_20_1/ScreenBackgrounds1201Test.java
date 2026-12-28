package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.client.ContainerBackgrounds;

/** A 1.13.2 to 1.20.1 mod's background listener hears about containers and books, which NeoForge posts nothing for. */
class ScreenBackgrounds1201Test {
    private static final List<String> TOLD = new ArrayList<>();
    private Screen screen;
    private GuiGraphicsExtractor graphics;

    public static final class Handler {
        @SubscribeEvent
        public void drawn(ScreenEvent.BackgroundRendered e) {
            TOLD.add("handler");
        }

        @SubscribeEvent
        public void other(ScreenEvent.Closing e) {
            TOLD.add("closing");
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T blank(Class<T> type) throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (T) ((sun.misc.Unsafe) f.get(null)).allocateInstance(type);
    }

    @BeforeEach
    void screenAndBus() throws Exception {
        GameForTests.boot();
        environment(Dist.CLIENT); // read once by the class: an earlier test of the same process may have made it a server
        NeoForge.EVENT_BUS.start();
        screen = blank(net.minecraft.client.gui.screens.inventory.BookViewScreen.class);
        graphics = blank(GuiGraphicsExtractor.class);
        Field pose = GuiGraphicsExtractor.class.getDeclaredField("pose");
        pose.setAccessible(true);
        pose.set(graphics, new com.mojang.blaze3d.vertex.PoseStack());
        TOLD.clear();
    }

    private static Dist before;

    @BeforeAll
    static void rememberSide() {
        GameForTests.boot();
        before = FMLEnvironment.getDist();
    }

    @AfterAll
    static void restoreSide() throws Exception {
        environment(before);
    }

    @SuppressWarnings("removal")
    private static void environment(Dist dist) throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        sun.misc.Unsafe u = (sun.misc.Unsafe) f.get(null);
        Field side = FMLEnvironment.class.getDeclaredField("dist");
        u.putObjectVolatile(u.staticFieldBase(side), u.staticFieldOffset(side), dist);
    }

    private final List<Object> owners = new ArrayList<>();

    @AfterEach
    void removeListeners() {
        owners.forEach(o -> Subscriptions1201.release(NeoForge.EVENT_BUS, o));
        frame();
    }

    private static void frame() {
        NeoForge.EVENT_BUS.post(new RenderFrameEvent.Pre(null));
    }

    private void listen(EventPriority priority, String name) {
        Object owner = new Object();
        owners.add(owner);
        ScreenBackgrounds1201.addListener(NeoForge.EVENT_BUS, priority, false, ScreenEvent.BackgroundRendered.class,
                e -> TOLD.add(name + (((ScreenEvent.BackgroundRendered) e).getScreen() == screen)), owner);
    }

    @Test
    void oncePerFrameInTheListenersPriorities() {
        listen(EventPriority.LOW, "low ");
        listen(EventPriority.HIGH, "high ");
        ContainerBackgrounds.drawn(screen, graphics);
        ContainerBackgrounds.drawn(screen, graphics);
        assertEquals(List.of("high true", "low true"), TOLD);
        frame();
        ContainerBackgrounds.drawn(screen, graphics);
        assertEquals(4, TOLD.size());
    }

    @Test
    void notAgainAfterNeoForgesOwnEvent() {
        listen(EventPriority.NORMAL, "");
        NeoForge.EVENT_BUS.post(new ScreenEvent.BackgroundRendered(screen, graphics));
        ContainerBackgrounds.drawn(screen, graphics);
        assertEquals(List.of("true"), TOLD);
    }

    @Test
    void aRegisteredHandlerObjectUntilItIsUnregistered() {
        Handler h = new Handler();
        ScreenBackgrounds1201.registered(NeoForge.EVENT_BUS, h);
        ContainerBackgrounds.drawn(screen, graphics);
        assertEquals(List.of("handler"), TOLD);
        Subscriptions1201.release(NeoForge.EVENT_BUS, h);
        frame();
        ContainerBackgrounds.drawn(screen, graphics);
        assertEquals(1, TOLD.size());
    }
}
