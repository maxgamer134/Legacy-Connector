package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;

/**
 * GL drew at any time: a mod may fill a framebuffer of its own from a client tick or the start of a render tick, with its own projection and program. The
 * layer's drawing needs a context ({@link RenderContext#beginWorld}), which a tick has none of. So one begins when legacy code calls a matrix or binds a framebuffer
 * of its own in such an event, whichever comes first (a screen's projection is often set before its framebuffer is bound), and ends with the event. An event that
 * does neither costs nothing. What one draws into the game's own target is cleared before the next picture, as it was.
 * <p>The end of the render tick came after the whole frame, and what it drew into the game's target was seen. The HUD's or the screen's last event posts it, in
 * that one's context; a frame without either gives it a context of its own here.
 */
public final class TickDrawing {
    /** What the drawing needs of the game. */
    interface Place {
        boolean renderThread();

        /** Whether legacy drawing has a context already. */
        boolean active();

        /** The loading picture lies over the frame. 1.7.10 and 1.12.2 drew no frame while they loaded their resources: nothing is to appear on it. */
        boolean covered();

        /** The switches as the original had them when a tick event came, or after a world drawn inside one. */
        void tickState(boolean afterWorld);

        /** The switches as the layer's other drawing expects them. */
        void usualState();

        /** Begins a context for a framebuffer of the mod's. */
        void beginOwn();

        /** Begins a context on the game's picture, in the overlay's coordinates; gives back what puts the game's own state back after {@link #end}. */
        Runnable beginScreen();

        void flush();

        void end();
    }

    private static final TickDrawing GAME = new TickDrawing(new Game());

    private final Place place;
    private boolean posting;
    private boolean open;

    TickDrawing(Place place) {
        this.place = place;
    }

    /** Posts a legacy client tick event, or the start of a render tick. */
    public static void during(Runnable event) {
        GAME.post(event);
    }

    /** Posts the end of a render tick that neither the HUD nor a screen has posted, after the frame. */
    public static void afterFrame(Runnable event) {
        GAME.postAfterFrame(event);
    }

    /** Legacy code has bound a framebuffer that is not the game's. */
    public static void ownTarget() {
        GAME.own();
    }

    /** Legacy code calls a matrix and no context is open; whether one is now. */
    static boolean begins() {
        if (!GAME.posting) return false;
        GAME.own();
        return GAME.open;
    }

    /** Runs the game's drawing of a whole world that legacy code asked for: it has its own state, and no context of a tick may be open around it. */
    public static boolean outside(BooleanSupplier drawing) {
        return GAME.aside(drawing);
    }

    void post(Runnable event) {
        if (posting || !place.renderThread()) {
            event.run();
            return;
        }
        boolean alone = !place.active(); // inside another context the switches are that one's
        posting = true;
        try {
            if (alone) place.tickState(false); // now, not when a context begins: what the legacy code switches before that stays
            event.run();
        } finally {
            posting = false;
            try {
                close();
            } finally {
                if (alone) place.usualState();
            }
        }
    }

    void postAfterFrame(Runnable event) {
        if (posting || !place.renderThread() || place.active()) {
            event.run();
            return;
        }
        if (place.covered()) {
            post(event);
            return;
        }
        Runnable restore = place.beginScreen();
        try {
            event.run();
        } finally {
            try {
                place.flush();
            } finally {
                try {
                    place.end();
                } finally {
                    restore.run();
                }
            }
        }
    }

    void own() {
        if (!posting || open || !place.renderThread() || place.active()) return;
        open = true; // first: beginning looks at the matrices itself
        try {
            place.beginOwn();
        } catch (RuntimeException | Error e) {
            open = false;
            throw e;
        }
    }

    boolean aside(BooleanSupplier drawing) {
        if (!posting || !open && place.active()) return drawing.getAsBoolean();
        boolean reopen = open;
        close();
        try {
            return drawing.getAsBoolean();
        } finally {
            place.tickState(true);
            if (reopen) own(); // the mod's framebuffer is still bound: it may draw over the view
        }
    }

    private void close() {
        if (!open) return;
        open = false;
        try {
            place.flush(); // into the target bound now, as GL did
        } finally {
            place.end();
        }
    }

    private static final class Game implements Place {
        /** Above the HUD and the screens, where the HUD's last events draw too. */
        private static final float OVERLAY_Z = 400.0F;

        @Override
        public boolean renderThread() {
            return RenderSystem.isOnRenderThread();
        }

        @Override
        public boolean active() {
            return RenderContext.active();
        }

        @Override
        public boolean covered() {
            return Minecraft.getInstance().getOverlay() != null;
        }

        @Override
        public void beginOwn() {
            RenderContext.beginTick();
        }

        @Override
        public void tickState(boolean afterWorld) {
            RenderContext.tickState(afterWorld);
        }

        @Override
        public void usualState() {
            RenderContext.resetState();
        }

        /** The matrices of {@code GameRenderer.render} for the HUD and the screens; it has put its own back when the frame ends. */
        @Override
        public Runnable beginScreen() {
            Minecraft mc = Minecraft.getInstance();
            var window = mc.getWindow();
            var projection = new Matrix4f(RenderSystem.getProjectionMatrix());
            var sorting = RenderSystem.getVertexSorting();
            var modelView = RenderSystem.getModelViewStack();
            float far = net.neoforged.neoforge.client.ClientHooks.getGuiFarPlane();
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, (float) (window.getWidth() / window.getGuiScale()),
                    (float) (window.getHeight() / window.getGuiScale()), 0, 1000, far), VertexSorting.ORTHOGRAPHIC_Z);
            modelView.pushMatrix();
            modelView.translation(0, 0, 10000 - far);
            RenderSystem.applyModelViewMatrix();
            var graphics = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            graphics.pose().translate(0, 0, OVERLAY_Z);
            RenderContext.beginGui(graphics);
            return () -> {
                try {
                    graphics.flush();
                } finally {
                    modelView.popMatrix();
                    RenderSystem.applyModelViewMatrix();
                    RenderSystem.setProjectionMatrix(projection, sorting);
                }
            };
        }

        @Override
        public void flush() {
            RenderContext.flushPending();
        }

        @Override
        public void end() {
            RenderContext.end();
        }
    }
}
