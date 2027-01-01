package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.vb1_7_3.org.lwjgl.opengl.GL11;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/** What a Beta HUD drawing (a round minimap: a mask that is only depth, turned quads, a picture of the mod's own) says about each quad. */
class HudStateB173Test {
    private static RendererContextB173.Scope open(List<String> order, List<ResourceLocation> textures) {
        return RendererContextB173.open(path -> ResourceLocation.withDefaultNamespace("missingno"), (draw, texture) -> {}, new RendererContextB173.Extras() {
            @Override
            public void clearDepth() {
                order.add("clear");
            }

            @Override
            public void quad(List<RendererContextB173.Vertex> vertices, Matrix4f transform, ResourceLocation texture, RendererContextB173.Style style) {
                order.add("quad " + style.colorMask());
                textures.add(texture);
            }
        });
    }

    private static List<RendererContextB173.Vertex> square(int argb) {
        return List.of(new RendererContextB173.Vertex(0, 1, 3, 0, 1, argb, 0, 1, 0), new RendererContextB173.Vertex(1, 1, 3, 1, 1, argb, 0, 1, 0),
                new RendererContextB173.Vertex(1, 0, 3, 1, 0, argb, 0, 1, 0), new RendererContextB173.Vertex(0, 0, 3, 0, 0, argb, 0, 1, 0));
    }

    @Test
    void theMaskIsDrawnWithoutColourAfterTheDepthWasCleared() {
        var order = new ArrayList<String>();
        try (var scope = open(order, new ArrayList<>())) {
            GL11.glClear(256);
            GL11.glColorMask(false, false, false, false);
            RendererContextB173.quad(square(-1));
            GL11.glColorMask(true, true, true, true);
            RendererContextB173.quad(square(-1));
            GL11.glClear(16384);
            GL11.glDepthMask(false);
            GL11.glClear(256);
        }
        assertEquals(List.of("clear", "quad 0", "quad 15"), order, "never the colours of the screen, and no depth while it is not written");
    }

    @Test
    void popAttribBringsBackTheGroupsOfTheMask() {
        try (var scope = open(new ArrayList<>(), new ArrayList<>())) {
            GL11.glPushAttrib(1048575);
            GL11.glDisable(3553);
            GL11.glEnable(3042);
            GL11.glDepthMask(false);
            GL11.glAlphaFunc(516, 0F);
            GL11.glColorMask(false, true, true, true);
            GL11.glPopAttrib();
            var style = RendererContextB173.style();
            assertTrue(style.texture2d() && !style.blend() && style.depthWrite());
            assertEquals(.1F, style.alphaRef());
            assertEquals(15, style.colorMask());
            GL11.glPushAttrib(8192);
            GL11.glDisable(3553);
            GL11.glDepthMask(false);
            GL11.glPopAttrib();
            assertTrue(RendererContextB173.style().texture2d());
            assertFalse(RendererContextB173.style().depthWrite(), "the depth mask is not in the enable group");
        }
    }

    @Test
    void aTurnedQuadKeepsItsCornersDepthAndTurnedPicture() {
        var corners = HudQuadB173.corners(square(-1), new Matrix4f().rotate((float) Math.toRadians(90), 0, 0, 1), new Matrix4f().translation(.5F, 0, 0), 0xFF102030, 2, 1, false);
        assertEquals(-2, corners[0].x(), 1e-5);
        assertEquals(0, corners[0].y(), 1e-5);
        assertEquals(3, corners[0].z(), 1e-5);
        assertEquals(.5F, corners[0].u(), 1e-5);
        assertEquals(1, corners[0].v(), 1e-5);
        assertEquals(0xFF102030, corners[0].argb());
        assertEquals(0x80FFFFFF, HudQuadB173.corners(square(0x80FFFFFF), new Matrix4f(), new Matrix4f(), 0xFF102030, 1, 1, true)[1].argb(), "its own colour");
        assertEquals(0, HudQuadB173.corners(square(-1), new Matrix4f(), new Matrix4f(), -1, 1, 1, true)[1].z(), "over a window");
    }

    @Test
    void theAlphaTestChoosesTheShader() {
        try (var scope = open(new ArrayList<>(), new ArrayList<>())) {
            assertEquals(HudQuadB173.Shader.CUTOUT, HudQuadB173.shader(RendererContextB173.style()));
            GL11.glAlphaFunc(516, 0F);
            assertEquals(HudQuadB173.Shader.TEXTURED, HudQuadB173.shader(RendererContextB173.style()));
            GL11.glDisable(3553);
            assertEquals(HudQuadB173.Shader.COLOR, HudQuadB173.shader(RendererContextB173.style()));
        }
    }

    /** Without the alpha test a fading picture (a colour of its own at each corner) must not take the first corner's colour for all of it. */
    @Test
    void aQuadOfSeveralColoursKeepsThem() {
        var one = HudQuadB173.corners(square(-1), new Matrix4f(), new Matrix4f(), 0x80102030, 1, 1, true);
        var several = one.clone();
        several[2] = new HudQuadB173.Corner(1, 1, 0, 1, 1, 0x00102030);
        try (var scope = open(new ArrayList<>(), new ArrayList<>())) {
            assertEquals(HudQuadB173.Shader.CUTOUT, HudQuadB173.shader(RendererContextB173.style(), several));
            GL11.glAlphaFunc(516, 0F);
            assertEquals(HudQuadB173.Shader.TEXTURED, HudQuadB173.shader(RendererContextB173.style(), one));
            assertEquals(HudQuadB173.Shader.BLENDED, HudQuadB173.shader(RendererContextB173.style(), several));
            GL11.glDisable(3553);
            assertEquals(HudQuadB173.Shader.COLOR, HudQuadB173.shader(RendererContextB173.style(), several));
        }
    }

    @Test
    void aBitmapMadeWhileTheHudIsRecordedIsDrawnWithItsPixels() {
        var image = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(1, 0, 0xFF112233);
        var textures = new ArrayList<ResourceLocation>();
        try (var scope = open(new ArrayList<>(), textures)) {
            int id = RawGlB173.load(image);
            assertTrue(RawGlB173.bind(id));
            RendererContextB173.quad(square(-1));
            var picture = RawGlB173.snapshot(textures.get(0));
            assertArrayEquals(new int[] {0, 0xFF112233}, picture.argb());
            assertTrue(RawGlB173.exists(textures.get(0)));
            RawGlB173.deleteTexture(id);
            assertFalse(RawGlB173.exists(textures.get(0)));
        }
    }

    @Test
    void theStyleOfAServersFrameComesBackWhole() {
        try (var scope = open(new ArrayList<>(), new ArrayList<>())) {
            GL11.glColorMask(true, false, true, false);
            GL11.glAlphaFunc(516, .25F);
            GL11.glDisable(3553);
            var style = RendererContextB173.style();
            var back = GameHookHudB173.style(GameHookHudB173.style(style));
            assertEquals(style.colorMask(), back.colorMask());
            assertEquals(style.alphaRef(), back.alphaRef());
            assertEquals(style.texture2d(), back.texture2d());
            assertEquals(style.depthFunc(), back.depthFunc());
        }
    }
}
