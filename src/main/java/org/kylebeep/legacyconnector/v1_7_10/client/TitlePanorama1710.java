package org.kylebeep.legacyconnector.v1_7_10.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.resources.ResourceLocation;

/** The panorama behind a mod's version of 1.7.10's title screen: the game's six pictures, turning as they did then. */
public final class TitlePanorama1710 {
    private static final CubeMap PICTURES = new CubeMap(ResourceLocation.withDefaultNamespace("textures/gui/title/background/panorama"));

    private TitlePanorama1710() {}

    public static void draw(GuiGraphics gui, float ticks) {
        gui.flush();
        PICTURES.render(Minecraft.getInstance(), pitch(ticks), -ticks * 0.1F, 1.0F);
    }

    /** It nods between 5 and 45 degrees below the horizon's upper edge, once in about 2500 ticks. */
    static float pitch(float ticks) {
        return (float) Math.sin(ticks / 400.0F) * 25.0F + 20.0F;
    }
}
