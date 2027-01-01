package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** A renderer that saves GL_LIGHTING, GL_ALPHA_TEST or GL_FOG with glIsEnabled or glGetBoolean and restores it must not leave it off. */
class FixedFunctionQueries1710Test {
    /** Before anything asks which side this is: the answer is kept for every test after it. */
    @org.junit.jupiter.api.BeforeAll
    static void side() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
    }

    private static void remembers(int cap, Consumer<Boolean> track) {
        try {
            for (boolean on : new boolean[] {false, true}) {
                track.accept(on);
                assertEquals(on, GL11.glIsEnabled(cap), "glIsEnabled " + cap);
                assertEquals(on, GL11.glGetBoolean(cap), "glGetBoolean " + cap);
                assertEquals(on ? 1 : 0, GL11.glGetInteger(cap), "glGetInteger " + cap);
                assertEquals(on ? 1F : 0F, GL11.glGetFloat(cap), "glGetFloat " + cap);
                assertEquals(on ? 1D : 0D, GL11.glGetDouble(cap), "glGetDouble " + cap);
                var ints = java.nio.IntBuffer.allocate(16);
                GL11.glGetInteger(cap, ints);
                assertEquals(on ? 1 : 0, ints.get(0), "glGetInteger into a buffer " + cap);
            }
        } finally {
            track.accept(true); // on is what a frame starts with
        }
    }

    @Test
    void theTrackedStateAnswers() {
        remembers(GL11.GL_LIGHTING, RenderContext::setLighting);
        remembers(GL11.GL_ALPHA_TEST, RenderContext::setAlphaTest);
        remembers(GL11.GL_FOG, RenderContext::setFog);
        remembers(GL11.GL_TEXTURE_2D, RenderContext::setUnitTexture2d);
    }

    @Test
    void theAlphaFunctionComesBackAfterARenderersOwn() {
        try {
            RenderContext.setAlphaFunc(516, 0.1F);
            int func = GL11.glGetInteger(3009);
            float ref = GL11.glGetFloat(3010);
            assertEquals(516F, GL11.glGetFloat(3009));
            RenderContext.setAlphaFunc(519, 0.0F);
            assertEquals(519, GL11.glGetInteger(3009));
            RenderContext.setAlphaFunc(func, ref);
            assertEquals(516, GL11.glGetInteger(3009));
            assertEquals(0.1F, GL11.glGetFloat(3010));
        } finally {
            RenderContext.setAlphaFunc(516, 0.1F);
        }
    }

    @Test
    void shadeModelRescalingAndFogAnswer() {
        try {
            // what the game had set whenever it called a mod (the end of RenderHelper.enableStandardItemLighting)
            assertEquals(0x1D00, GL11.glGetInteger(2900));
            RenderContext.setShadeModel(0x1D01);
            assertEquals(0x1D01, GL11.glGetInteger(2900));
            RenderContext.setShadeModel(0x1D00);
            assertEquals(0x1D00, GL11.glGetInteger(2900));
            RenderContext.setRescaleNormal(true);
            org.junit.jupiter.api.Assertions.assertTrue(GL11.glIsEnabled(32826));
            // a test thread is no render thread, as one that builds chunks: GL's defaults, no exception
            assertEquals(0F, GL11.glGetFloat(2915));
            assertEquals(1F, GL11.glGetFloat(2916));
            assertEquals(0x2601, GL11.glGetInteger(2917));
            GL11.glGetFloat(2918, java.nio.FloatBuffer.allocate(16));
        } finally {
            RenderContext.resetState();
        }
    }

    @Test
    void blendAndDepthStateAnswerInsideAFrame() {
        RenderContext.beginWorld(new com.mojang.blaze3d.vertex.PoseStack(), type -> null, 0, 0, RenderContext.KIND_WORLD);
        try {
            assertEquals(false, GL11.glIsEnabled(3042));
            assertEquals(true, GL11.glGetBoolean(2929));
            RenderContext.setBlend(true);
            RenderContext.setDepthFunc(514);
            RenderContext.setDepthWrite(false);
            assertEquals(true, GL11.glIsEnabled(3042));
            assertEquals(514, GL11.glGetInteger(2932));
            assertEquals(false, GL11.glGetBoolean(2930));
            // culling: on until the renderer switches it, as the old game had it, and unchanged by a renderer that only saves and restores
            assertEquals(true, GL11.glIsEnabled(2884));
            RenderContext.startCulled();
            assertEquals(true, GL11.glGetBoolean(2884));
            int saved = RenderContext.saveCull();
            RenderContext.setCull(false);
            assertEquals(false, GL11.glIsEnabled(2884));
            RenderContext.restoreCull(saved);
            assertEquals(true, GL11.glIsEnabled(2884));
            RenderContext.setCull(true);
            assertEquals(true, GL11.glIsEnabled(2884));
            assertEquals(1029, GL11.glGetInteger(2885));
            assertEquals(2305, GL11.glGetInteger(2886));
        } finally {
            RenderContext.end();
        }
    }

    /** A renderer that keeps the matrix in a buffer of LWJGL 2's CacheUtil and asks for it as doubles got no buffer, and no matrix. */
    @Test
    void matricesAndColoursAnswerAsDoubles() {
        var pose = new com.mojang.blaze3d.vertex.PoseStack();
        pose.translate(3F, 4F, 5F);
        pose.scale(2F, 2F, 2F);
        RenderContext.beginWorld(pose, type -> null, 0, 0, RenderContext.KIND_WORLD);
        try {
            var doubles = legacyconnector.v1_7_10.org.lwjgl.util.mapped.CacheUtil.createDoubleBuffer(16);
            var floats = java.nio.FloatBuffer.allocate(16);
            GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, floats);
            GL11.glGetDouble(GL11.GL_MODELVIEW_MATRIX, doubles);
            for (int i = 0; i < 16; i++) assertEquals(floats.get(i), (float) doubles.get(i), "element " + i);
            assertEquals(3D, doubles.get(12));
            assertEquals(2D, doubles.get(5));
            assertEquals(0, doubles.position());
            doubles.put(12, 7D);
            GL11.glLoadMatrix(doubles);
            GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, floats);
            assertEquals(7F, floats.get(12), "the changed matrix is the one drawn with");
            GL11.glColor4f(0.25F, 0.5F, 0.75F, 1F);
            var colour = java.nio.DoubleBuffer.allocate(16);
            GL11.glGetDouble(0x0B00, colour); // GL_CURRENT_COLOR
            assertEquals(0.75D, colour.get(2));
        } finally {
            RenderContext.end();
        }
    }

    @Test
    void cacheLineBuffersAreWholeAndInNativeOrder() {
        for (int size : new int[] {1, 16, 1000}) {
            var d = legacyconnector.v1_7_10.org.lwjgl.util.mapped.CacheUtil.createDoubleBuffer(size);
            assertEquals(size, d.capacity());
            assertEquals(java.nio.ByteOrder.nativeOrder(), d.order());
            assertEquals(true, d.isDirect());
            var f = legacyconnector.v1_12_2.org.lwjgl.util.mapped.CacheUtil.createFloatBuffer(size);
            assertEquals(size, f.remaining());
            assertEquals(0L, org.lwjgl.system.MemoryUtil.memAddress(f) % legacyconnector.v1_12_2.org.lwjgl.util.mapped.CacheUtil.getCacheLineSize());
        }
    }
}
