package legacyconnector.v1_7_10.mcp.mobius.waila.gui.helpers;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;

/** Waila's drawing helpers for block decorators: text and rectangles that stand in the world, a gradient and a piece of a 256 texture. */
public class UIHelper {
    private static final int GL_TEXTURE_2D = 3553, GL_BLEND = 3042, GL_ALPHA_TEST = 3008, GL_SRC_ALPHA = 770, GL_ONE_MINUS_SRC_ALPHA = 771,
            GL_SMOOTH = 7425, GL_FLAT = 7424, GL_LIGHTING = 2896, GL_DEPTH_TEST = 2929;
    /** What a billboard's text is scaled by: a 60th of a block, 1.6 times. */
    private static final float TEXT_SCALE = 0.016666668F * 1.6F;

    public static void drawTexture(int x, int y, int width, int height) {
        drawTexture(x, y, width, height, 0, 0, 256, 256);
    }

    public static void drawTexture(int x, int y, int width, int height, int u, int v, int textureWidth, int textureHeight) {
        float pixel = 0.00390625F;
        double left = u * pixel, right = (u + textureWidth) * pixel, top = v * pixel, bottom = (v + textureHeight) * pixel;
        Tessellator t = Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        t.addVertexWithUV(x, y + height, 0.0D, left, bottom);
        t.addVertexWithUV(x + width, y + height, 0.0D, right, bottom);
        t.addVertexWithUV(x + width, y, 0.0D, right, top);
        t.addVertexWithUV(x, y, 0.0D, left, top);
        t.draw();
    }

    public static void drawGradientRect(int left, int top, int right, int bottom, int z, int from, int to) {
        GL11.glDisable(GL_TEXTURE_2D);
        GL11.glEnable(GL_BLEND);
        GL11.glDisable(GL_ALPHA_TEST);
        GL11.glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        GL11.glShadeModel(GL_SMOOTH);
        Tessellator t = Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        colour(t, from);
        t.addVertex(right, top, z);
        t.addVertex(left, top, z);
        colour(t, to);
        t.addVertex(left, bottom, z);
        t.addVertex(right, bottom, z);
        t.draw();
        GL11.glShadeModel(GL_FLAT);
        GL11.glDisable(GL_BLEND);
        GL11.glEnable(GL_ALPHA_TEST);
        GL11.glEnable(GL_TEXTURE_2D);
    }

    private static void colour(Tessellator t, int argb) {
        t.setColorRGBA_F((argb >> 16 & 255) / 255.0F, (argb >> 8 & 255) / 255.0F, (argb & 255) / 255.0F, (argb >> 24 & 255) / 255.0F);
    }

    /** A rectangle that faces the viewer. */
    public static void drawBillboard(Vec3 at, float offX, float offY, float offZ, double x1, double y1, double x2, double y2, int r, int g, int b, int a,
            double partialTicks) {
        drawBillboard((float) at.xCoord, (float) at.yCoord, (float) at.zCoord, offX, offY, offZ, x1, y1, x2, y2, r, g, b, a, partialTicks);
    }

    public static void drawBillboard(float x, float y, float z, float offX, float offY, float offZ, double x1, double y1, double x2, double y2, int r, int g,
            int b, int a, double partialTicks) {
        drawBillboard(x, y, z, offX, offY, offZ, viewPitch(partialTicks), viewYaw(partialTicks) * -1.0F, 0.0F, x1, y1, x2, y2, r, g, b, a);
    }

    public static void drawBillboard(float x, float y, float z, float offX, float offY, float offZ, float rotX, float rotY, float rotZ, double x1, double y1,
            double x2, double y2, int r, int g, int b, int a) {
        stand(x + offX, y + offY, z + offZ, rotX, rotY, rotZ);
        overAll();
        drawRectangle(x1, y1, 0.0D, x2, y2, 0.0D, r, g, b, a);
        GL11.glPopMatrix(); // the switches stay as they are, as Waila left them
    }

    /** Text that faces the viewer. */
    public static void drawBillboardText(String text, Vec3 at, float offX, float offY, float offZ, double partialTicks) {
        drawBillboardText(text, (float) at.xCoord, (float) at.yCoord, (float) at.zCoord, offX, offY, offZ, partialTicks);
    }

    public static void drawBillboardText(String text, float x, float y, float z, float offX, float offY, float offZ, double partialTicks) {
        drawFloatingText(text, x, y, z, offX, offY, offZ, viewPitch(partialTicks), viewYaw(partialTicks) * -1.0F, 0.0F);
    }

    public static void drawFloatingText(String text, Vec3 at, float offX, float offY, float offZ, float rotX, float rotY, float rotZ) {
        drawFloatingText(text, (float) at.xCoord, (float) at.yCoord, (float) at.zCoord, offX, offY, offZ, rotX, rotY, rotZ);
    }

    /** Text on a dark plate: faint through walls, then clear where nothing stands before it. */
    public static void drawFloatingText(String text, float x, float y, float z, float offX, float offY, float offZ, float rotX, float rotY, float rotZ) {
        if (text.isEmpty()) return;
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        stand(x + offX, y + offY, z + offZ, rotX, rotY, rotZ);
        GL11.glScalef(-TEXT_SCALE, -TEXT_SCALE, TEXT_SCALE);
        overAll();
        GL11.glDisable(GL_TEXTURE_2D);
        int half = font.getStringWidth(text) / 2;
        drawRectangle(-half - 1, 8, 0.0D, half + 1, -1, 0.0D, 0, 0, 0, 64);
        GL11.glEnable(GL_TEXTURE_2D);
        font.drawString(text, -font.getStringWidth(text) / 2, 0, 0x20FFFFFF);
        GL11.glEnable(GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        font.drawString(text, -font.getStringWidth(text) / 2, 0, -1);
        GL11.glDisable(GL_TEXTURE_2D);
        GL11.glPopMatrix();
    }

    /** The first corner's height goes with the second's depth and the other way round, as in Waila: flat on the ground or upright along x. */
    public static void drawRectangle(double x1, double y1, double z1, double x2, double y2, double z2, int r, int g, int b, int a) {
        Tessellator t = Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        t.setColorRGBA(r, g, b, a);
        t.addVertex(x1, y2, z1);
        t.addVertex(x1, y1, z2);
        t.addVertex(x2, y1, z2);
        t.addVertex(x2, y2, z1);
        t.draw();
    }

    /** ... that rises from west to east. */
    public static void drawRectangleEW(double x1, double y1, double z1, double x2, double y2, double z2, int r, int g, int b, int a) {
        Tessellator t = Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        t.setColorRGBA(r, g, b, a);
        t.addVertex(x1, y1, z1);
        t.addVertex(x1, y1, z2);
        t.addVertex(x2, y2, z2);
        t.addVertex(x2, y2, z1);
        t.draw();
    }

    private static void stand(float x, float y, float z, float rotX, float rotY, float rotZ) {
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, z);
        GL11.glNormal3f(0.0F, 1.0F, 0.0F);
        GL11.glRotatef(rotY, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(rotX, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(rotZ, 0.0F, 0.0F, 1.0F);
    }

    private static void overAll() {
        GL11.glDisable(GL_LIGHTING);
        GL11.glDepthMask(false);
        GL11.glDisable(GL_DEPTH_TEST);
        GL11.glEnable(GL_BLEND);
        GL11.glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    }

    private static float viewYaw(double partialTicks) {
        EntityLivingBase viewer = Minecraft.mcc$get$renderViewEntity(Minecraft.getMinecraft());
        float before = Entity.mcc$get$prevRotationYaw(viewer);
        return before + (Entity.mcc$get$rotationYaw(viewer) - before) * (float) partialTicks;
    }

    private static float viewPitch(double partialTicks) {
        EntityLivingBase viewer = Minecraft.mcc$get$renderViewEntity(Minecraft.getMinecraft());
        float before = Entity.mcc$get$prevRotationPitch(viewer);
        return before + (Entity.mcc$get$rotationPitch(viewer) - before) * (float) partialTicks;
    }
}
