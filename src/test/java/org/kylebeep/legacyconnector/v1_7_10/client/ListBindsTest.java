package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A texture bound while a display list is compiled belongs to the list (a mod's overlay bound its picture there and was drawn with the block atlas). */
class ListBindsTest {
    private static final net.minecraft.resources.ResourceLocation OTHER = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("examplemod", "textures/other.png");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void noBaking() {
        DisplayLists.setBake(false); // baking needs a graphics context
        RenderContext.bindTexture(OTHER);
    }

    @AfterEach
    void baking() {
        DisplayLists.setBake(true);
    }

    private static int list(int mode, Runnable body) {
        int id = DisplayLists.generate(1);
        DisplayLists.begin(id, mode);
        body.run();
        DisplayLists.end();
        return id;
    }

    private static String bound() {
        return RenderContext.texture().toString();
    }

    @Test
    void bindOf1710IsPartOfTheList() {
        int list = list(DisplayLists.GL_COMPILE, () -> TextureManager.INSTANCE.bindTexture(new ResourceLocation("examplemod:textures/overlay.png")));
        assertEquals(OTHER.toString(), bound(), "compiling binds nothing");
        DisplayLists.call(list);
        assertEquals("examplemod:textures/overlay.png", bound());
        RenderContext.bindTexture(OTHER);
        DisplayLists.call(list);
        assertEquals("examplemod:textures/overlay.png", bound(), "with every call");
    }

    @Test
    void compiledAndRunAtOnce() {
        int list = list(DisplayLists.GL_COMPILE_AND_EXECUTE, () -> TextureManager.INSTANCE.bindTexture(new ResourceLocation("examplemod:textures/overlay.png")));
        assertEquals("examplemod:textures/overlay.png", bound());
        RenderContext.bindTexture(OTHER);
        DisplayLists.call(list);
        assertEquals("examplemod:textures/overlay.png", bound());
    }

    @Test
    void bindOf1122IsLeftOutWhenTheTextureIsBoundAlready() {
        var textures = new legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager(null);
        var overlay = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("examplemod:textures/overlay.png");
        int list = list(DisplayLists.GL_COMPILE, () -> textures.bindTexture(overlay));
        assertEquals(OTHER.toString(), bound());
        DisplayLists.call(list);
        assertEquals("examplemod:textures/overlay.png", bound());
        // now it is the bound one: GlStateManager made no GL call, so the list draws with what is bound when it is called
        int same = list(DisplayLists.GL_COMPILE, () -> textures.bindTexture(overlay));
        RenderContext.bindTexture(OTHER);
        DisplayLists.call(same);
        assertEquals(OTHER.toString(), bound());
        // a texture bound in between was noted, so going back to the first one is kept
        textures.bindTexture(overlay);
        int back = list(DisplayLists.GL_COMPILE, () -> {
            textures.bindTexture(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("examplemod:textures/second.png"));
            textures.bindTexture(overlay);
        });
        RenderContext.bindTexture(OTHER);
        DisplayLists.call(back);
        assertEquals("examplemod:textures/overlay.png", bound());
    }

    @Test
    void lightmapCoordinatesArePartOfTheList() {
        RenderContext.setForcedLight(0);
        int list = list(DisplayLists.GL_COMPILE, () -> OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 160));
        assertEquals(0, RenderContext.vertexLight());
        assertEquals(240, OpenGlHelper.lastBrightnessX, "the field is set at once, as in the original");
        DisplayLists.call(list);
        assertEquals(240 | 160 << 16, RenderContext.vertexLight());
    }

    /** GL_FOG_COORDINATE_SOURCE (0x8450) between GL_FOG_COORDINATE (0x8451) and GL_FRAGMENT_DEPTH (0x8452). */
    @Test
    void theFogsSourceIsPartOfTheList() {
        RenderContext.mcc$fogSource(0x8452);
        try {
            for (Runnable set : new Runnable[] {() -> legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glFogi(0x8450, 0x8451),
                    () -> legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glFogf(0x8450, 0x8451)}) {
                int list = list(DisplayLists.GL_COMPILE, set);
                assertEquals(0x8452, legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glGetInteger(0x8450), "compiling changes nothing");
                DisplayLists.call(list);
                assertEquals(0x8451, legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glGetInteger(0x8450));
                RenderContext.mcc$fogSource(0x8452);
            }
        } finally {
            RenderContext.mcc$fogSource(0x8452);
        }
    }

    private static boolean dependent;

    /** What a baking run compares after the list, without a graphics context: the run's frame takes no geometry. */
    private static RenderContext.BoundTexture left(Runnable list, boolean bakeable) throws Exception {
        var pose = new com.mojang.blaze3d.vertex.PoseStack();
        net.minecraft.client.renderer.MultiBufferSource none = type -> {
            throw new AssertionError("nothing is drawn");
        };
        RenderContext.beginWorld(pose, none, 0, 0);
        try {
            RenderContext.bindTexture(OTHER);
            RenderContext.BakeState before = stateOfACall();
            org.junit.jupiter.api.Assertions.assertNotNull(before, "a list called here can be baked");
            RenderContext.BakeRun run = RenderContext.beginBake(none, null);
            try {
                list.run();
                assertEquals(bakeable, run.clean() && RenderContext.bakeStateIs(before, true, false));
                dependent = RenderContext.bakeTextureDependent(run);
                return RenderContext.bakeTextureSet(run, before);
            } finally {
                RenderContext.endBake(run, before);
                assertEquals(OTHER.toString(), bound(), "the run itself changes nothing");
            }
        } finally {
            RenderContext.end();
        }
    }

    /** The render thread is only this one for the question itself: everything else would call the graphics driver. */
    private static RenderContext.BakeState stateOfACall() throws Exception {
        var thread = com.mojang.blaze3d.systems.RenderSystem.class.getDeclaredField("renderThread");
        thread.setAccessible(true);
        Object before = thread.get(null);
        thread.set(null, Thread.currentThread());
        try {
            return RenderContext.bakeState();
        } finally {
            thread.set(null, before);
        }
    }

    @Test
    void aListThatLeavesAnotherTextureIsBakedAndBindsIt() throws Exception {
        var overlay = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("examplemod", "textures/overlay.png");
        var left = left(() -> RenderContext.bindTexture(overlay), true);
        assertEquals(overlay, left.texture());
        RenderContext.setTextureAfterBake(left);
        assertEquals(overlay.toString(), bound());
        org.junit.jupiter.api.Assertions.assertNull(left(() -> { }, true), "a list without a bind leaves the caller's");
    }

    @Test
    void onlyAListThatDrawsWithTheCallersTextureDependsOnIt() throws Exception {
        var overlay = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("examplemod", "textures/overlay.png");
        left(() -> {
            RenderContext.bindTexture(overlay);
            RenderContext.bakeDraws();
        }, true);
        org.junit.jupiter.api.Assertions.assertFalse(dependent);
        left(() -> {
            RenderContext.bakeDraws();
            RenderContext.bindTexture(overlay);
        }, true);
        org.junit.jupiter.api.Assertions.assertTrue(dependent);
        left(() -> {
            RenderContext.pushAttrib(0x40000); // GL_TEXTURE_BIT
            RenderContext.bindTexture(overlay);
            RenderContext.bakeDraws();
            RenderContext.popAttrib();
        }, true);
        org.junit.jupiter.api.Assertions.assertTrue(dependent, "it leaves the caller's texture");
    }

    @Test
    void textureGenerationSetInAListIsNotBaked() throws Exception {
        left(() -> RenderContext.mcc$texGenPlane(0x2000, 0x2501, 1, 0, 0, 0), false);
        left(() -> RenderContext.mcc$texGeni(0x2000, 0x2500, 0x2401), false);
    }

    @Test
    void texGenPlanesArePartOfTheList() {
        float[] plane = {1, 2, 3, 4};
        int list = list(DisplayLists.GL_COMPILE, () -> {
            var buffer = java.nio.FloatBuffer.wrap(plane);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glTexGen(0x2000, 0x2501, buffer);
            assertEquals(4, buffer.remaining(), "the mod's buffer stays as it was");
            plane[0] = 9; // the mod uses its buffer again
        });
        assertEquals(1, DisplayLists.get(list).actions.length);
    }
}
