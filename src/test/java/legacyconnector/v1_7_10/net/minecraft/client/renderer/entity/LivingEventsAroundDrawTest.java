package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

/**
 * A living entity a mod draws itself gets RenderLivingEvent around the draw, as in Forge 1.7.10 (#151: a mod pushed its render state in Pre, popped it in
 * Post, and read an empty stack, index -1, when a suit was drawn in its own screen).
 */
class LivingEventsAroundDrawTest {
    public static final class Listener {
        final List<String> calls = new ArrayList<>();
        boolean cancel;

        @SubscribeEvent
        public void onPre(RenderLivingEvent.Pre e) {
            calls.add("pre " + e.x + " " + e.y + " " + e.z);
            if (cancel) e.setCanceled(true);
        }

        @SubscribeEvent
        public void onPost(RenderLivingEvent.Post e) {
            calls.add("post " + e.x + " " + e.y + " " + e.z);
        }
    }

    private final Listener listener = new Listener();

    @BeforeEach
    void listen() {
        MinecraftForge.EVENT_BUS.register(listener);
    }

    @AfterEach
    void stopListening() {
        MinecraftForge.EVENT_BUS.unregister(listener);
    }

    private void draw(Runnable body) {
        RendererLivingEntity.mcc$betweenLivingEvents(null, null, 1, 2, 3, body);
    }

    @Test
    void theDrawRunsBetweenPreAndPost() {
        draw(() -> listener.calls.add("draw"));
        assertEquals(List.of("pre 1.0 2.0 3.0", "draw", "post 1.0 2.0 3.0"), listener.calls);
    }

    @Test
    void aCancelledPreSkipsTheDrawAndPost() {
        listener.cancel = true;
        draw(() -> listener.calls.add("draw"));
        assertEquals(List.of("pre 1.0 2.0 3.0"), listener.calls);
    }

    @Test
    void postFollowsAFailingDraw() {
        assertThrows(IllegalStateException.class, () -> draw(() -> {
            throw new IllegalStateException("draw");
        }));
        assertEquals(List.of("pre 1.0 2.0 3.0", "post 1.0 2.0 3.0"), listener.calls);
    }

    @Test
    void aPlayerRendererThatOnlyAddsLeavesTheEventToTheGamesDraw() throws Exception {
        var f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        RenderPlayer renderer = (RenderPlayer) ((Unsafe) f.get(null)).allocateInstance(RenderPlayer.class);
        assertTrue(renderer.mcc$postsLivingEvents());
        RenderPlayer.mcc$additionsOnly = true;
        try {
            assertFalse(renderer.mcc$postsLivingEvents());
        } finally {
            RenderPlayer.mcc$additionsOnly = false;
        }
    }

    public static final class NameTagListener {
        final List<String> calls = new ArrayList<>();
        boolean cancel;

        @SubscribeEvent
        public void onPre(RenderLivingEvent.Specials.Pre e) {
            calls.add("pre " + e.x + " " + e.y + " " + e.z);
            if (cancel) e.setCanceled(true);
        }

        @SubscribeEvent
        public void onPost(RenderLivingEvent.Specials.Post e) {
            calls.add("post " + e.x + " " + e.y + " " + e.z);
        }
    }

    /** RenderLivingEvent.Specials was never posted; cancelling Pre hides the name tag and leaves Post out. */
    @Test
    void theNameTagEventsArePosted() throws Exception {
        NameTagListener tags = new NameTagListener();
        class Tagged extends RendererLivingEntity {
            List<String> drawn;

            Tagged() {
                super(null, 0);
            }

            @Override
            public legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation getEntityTexture(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
                return null;
            }

            @Override
            public boolean canRenderName(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
                drawn.add("name");
                return false;
            }
        }
        Tagged renderer = org.kylebeep.legacyconnector.Allocated.of(Tagged.class);
        renderer.drawn = tags.calls;
        var pig = org.kylebeep.legacyconnector.Allocated.of(OwnRenderSteps1710Test.Pig.class);
        MinecraftForge.EVENT_BUS.register(tags);
        try {
            renderer.passSpecialRender(pig, 1, 2, 3);
            assertFalse(RendererLivingEntity.mcc$isTagHidden(pig));
            assertEquals(List.of("pre 1.0 2.0 3.0", "name", "post 1.0 2.0 3.0"), tags.calls);
            tags.calls.clear();
            tags.cancel = true;
            renderer.passSpecialRender(pig, 1, 2, 3);
            assertTrue(RendererLivingEntity.mcc$isTagHidden(pig));
            RendererLivingEntity.mcc$takeTagHidden(null);
            assertEquals(List.of("pre 1.0 2.0 3.0"), tags.calls);
            assertEquals(List.of(), listener.calls);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(tags);
        }
    }
}
