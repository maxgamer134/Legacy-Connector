package org.kylebeep.legacyconnector.compat.jade;

import java.awt.Dimension;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaCommonAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaTooltipRenderer;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaVariableWidthTooltipRenderer;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec2;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import snownee.jade.api.ui.Element;

/** A piece of the tooltip that a 1.7.10 mod's renderer measures and draws. */
final class LegacyElement1710 extends Element {
    private final IWailaTooltipRenderer renderer;
    private final String[] params;
    private final IWailaCommonAccessor looking;
    private Vec2 measured = Vec2.ZERO;
    private boolean broken;

    /** A renderer that fails to measure gets no room, one that fails to draw is not asked again. */
    LegacyElement1710(IWailaTooltipRenderer renderer, String[] params, IWailaCommonAccessor looking) {
        this.renderer = renderer;
        this.params = params;
        this.looking = looking;
        try {
            Dimension d = renderer.getSize(params, looking);
            if (d != null) measured = new Vec2(d.width, d.height);
        } catch (RuntimeException | LinkageError e) {
            broken = true;
        }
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
            // Jade gives the last element of a line the room up to the tooltip's edge
            if (renderer instanceof IWailaVariableWidthTooltipRenderer wide) wide.setMaxLineWidth((int) Math.max(measured.x, maxX - x));
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            renderer.draw(params, looking);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            broken = true;
        } finally {
            RenderContext.end();
            graphics.pose().popPose();
        }
    }
}
