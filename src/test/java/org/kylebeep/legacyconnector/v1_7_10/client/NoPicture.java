package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;
import org.kylebeep.legacyconnector.Allocated;

/** A frame for tests that listen to what is asked while drawing: it has a pose and shows nothing. */
public final class NoPicture extends GuiGraphics {
    private NoPicture() {
        super(null, null);
    }

    /** Runs the drawing inside such a frame. */
    public static void during(Runnable draw) throws ReflectiveOperationException {
        NoPicture gui = Allocated.of(NoPicture.class);
        Allocated.set(gui, GuiGraphics.class, "pose", new PoseStack());
        RenderContext.beginGui(gui);
        try {
            draw.run();
        } finally {
            RenderContext.end();
        }
    }

    @Override
    public void flush() {}
}
