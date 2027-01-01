package org.kylebeep.legacyconnector.compat.jade;

import java.awt.Dimension;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec2;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import snownee.jade.api.ui.Element;

/** A piece of the tooltip that a 1.12.2 mod measures and draws itself (Waila's tooltip renderers, The One Probe's custom elements). */
final class LegacyElement1122 extends Element {
    private final Vec2 measured;
    private final Runnable draw;
    private boolean broken;

    /** {@code draw} draws at (0, 0). A mod that fails to measure gets no room, one that fails to draw is not asked again. */
    LegacyElement1122(Supplier<Dimension> size, Runnable draw) {
        Vec2 at = Vec2.ZERO;
        try {
            Dimension d = size.get();
            if (d != null) at = new Vec2(d.width, d.height);
        } catch (RuntimeException | LinkageError e) {
            broken = true;
        }
        this.measured = at;
        this.draw = draw;
    }

    @Override
    public Vec2 getSize() {
        return measured;
    }

    @Override
    public void render(GuiGraphics graphics, float x, float y, float maxX, float maxY) {
        if (broken) return;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        RenderContext.beginGui(graphics);
        try {
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            draw.run();
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            broken = true;
        } finally {
            RenderContext.end();
            graphics.pose().popPose();
        }
    }
}
