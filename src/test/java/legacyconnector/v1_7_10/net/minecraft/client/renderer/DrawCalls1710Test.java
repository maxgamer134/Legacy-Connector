package legacyconnector.v1_7_10.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiIngame;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiStreamIndicator;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.culling.ICamera;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer;
import legacyconnector.v1_7_10.net.minecraft.client.shader.ShaderGroup;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** Old drawing code that can be watched without a window: who is asked, and what state is left. */
class DrawCalls1710Test {
    private static final class Counting extends Render {
        int draws;
        int after;

        @Override
        public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
            draws++;
        }

        @Override
        protected ResourceLocation getEntityTexture(Entity entity) {
            return null;
        }

        @Override
        public void doRenderShadowAndFire(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
            after++;
        }
    }

    private static final class Lit extends EntityItem {
        boolean burns;

        Lit() {
            super((World) null);
        }

        @Override
        public int getBrightnessForRender(float partialTicks) {
            return 12 << 20 | 5 << 4;
        }

        @Override
        public boolean isBurning() {
            return burns;
        }
    }

    private static final class Sign extends GuiStreamIndicator {
        int x;
        int y;

        Sign() {
            super((Minecraft) null);
        }

        @Override
        public void render(int atX, int atY) {
            x = atX;
            y = atY;
        }
    }

    private static final class Chain extends ShaderGroup {
        int width;
        int height;

        Chain() {
            super(null, null, null, null);
        }

        @Override
        public void createBindFramebuffers(int w, int h) {
            width = w;
            height = h;
        }
    }

    private RunningGame game;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void start() throws ReflectiveOperationException {
        game = new RunningGame();
    }

    @AfterEach
    void stop() throws ReflectiveOperationException {
        game.close();
    }

    private static Counting register() throws ReflectiveOperationException {
        Counting render = Allocated.of(Counting.class);
        RenderManager.instance.entityRenderMap.put(Lit.class, render);
        return render;
    }

    @Test
    void theDistanceToTheCameraIsSquared() {
        RenderManager manager = RenderManager.instance;
        double x = manager.viewerPosX, y = manager.viewerPosY, z = manager.viewerPosZ;
        try {
            manager.viewerPosX = 1;
            manager.viewerPosY = 2;
            manager.viewerPosZ = 3;
            assertEquals(14.0D, manager.getDistanceToCamera(2, 4, 6));
        } finally {
            manager.viewerPosX = x;
            manager.viewerPosY = y;
            manager.viewerPosZ = z;
        }
    }

    /** func_147939_a: the renderer draws, then is asked for its shadow and fire. */
    @Test
    void drawingThroughTheManagerAlsoAsksForShadowAndFire() throws Exception {
        Counting render = register();
        assertTrue(RenderManager.instance.doRenderEntity(Allocated.of(Lit.class), 1, 2, 3, 0.0F, 1.0F, false));
        assertEquals(1, render.draws);
        assertEquals(1, render.after);
    }

    /** func_147936_a: an entity never ticked is drawn where it is, and the light of its place is set first (full when it burns). */
    @Test
    void drawingAnEntityInPlaceLightsItAndStartsItWhereItIs() throws Exception {
        register();
        Lit entity = Allocated.of(Lit.class);
        Entity.mcc$set$posX(entity, 10.0D);
        RenderManager.instance.renderEntityStatic(entity, 0.5F, false);
        assertEquals(10.0D, Entity.mcc$get$lastTickPosX(entity));
        assertEquals(80.0F, OpenGlHelper.lastBrightnessX);
        assertEquals(192.0F, OpenGlHelper.lastBrightnessY);
        entity.burns = true;
        RenderManager.instance.renderEntitySimple(entity, 0.5F);
        assertEquals(240.0F, OpenGlHelper.lastBrightnessX);
        assertEquals(240.0F, OpenGlHelper.lastBrightnessY);
    }

    private static WorldRenderer section() {
        return new WorldRenderer(null, new java.util.ArrayList<>(), 16, 32, 48, 5);
    }

    @Test
    void aSectionHasAListOnlyWhenSeenAndNotEmpty() {
        WorldRenderer section = section();
        assertEquals(-1, section.getGLCallListForPass(1));
        section.isInFrustum = true;
        assertEquals(-1, section.getGLCallListForPass(1));
        section.skipRenderPass[1] = false;
        assertEquals(6, section.getGLCallListForPass(1));
    }

    /** The frustum is asked about the section with 6 blocks of margin. */
    @Test
    void aSectionAsksTheFrustumAboutItsWidenedBox() {
        WorldRenderer section = section();
        double[] asked = new double[2];
        section.updateInFrustum(new ICamera() {
            @Override
            public boolean isBoundingBoxInFrustum(AxisAlignedBB box) {
                asked[0] = box.minX;
                asked[1] = box.maxZ;
                return true;
            }

            @Override
            public void setPosition(double x, double y, double z) {
            }
        });
        assertTrue(section.isInFrustum);
        assertEquals(10.0D, asked[0]);
        assertEquals(70.0D, asked[1]);
    }

    /** setPosition calls setDontDraw before it moves. */
    @Test
    void aMovedSectionIsEmptyUntilItIsBuiltAgain() {
        WorldRenderer section = section();
        section.isInFrustum = true;
        section.isInitialized = true;
        section.skipRenderPass[0] = false;
        section.setPosition(16, 32, 48);
        assertTrue(section.isInitialized, "the same place changes nothing");
        section.setPosition(32, 32, 48);
        assertFalse(section.isInitialized);
        assertFalse(section.isInFrustum);
        assertTrue(section.skipRenderPass[0]);
        assertTrue(section.skipRenderPass[1]);
    }

    /** The old method wrote into the array it had, which code may be holding. */
    @Test
    void theClearColourIsWrittenIntoTheSameArray() {
        var buffer = new Framebuffer();
        float[] colour = buffer.framebufferColor;
        buffer.setFramebufferColor(0.1F, 0.2F, 0.3F, 0.4F);
        assertSame(colour, buffer.framebufferColor);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[] {0.1F, 0.2F, 0.3F, 0.4F}, colour);
    }

    /** The sign is drawn with its right edge 10 left of the screen's, 10 down. */
    @Test
    void theStreamSignIsPlacedFromTheRightEdge() throws Exception {
        GuiIngame hud = Allocated.of(GuiIngame.class);
        Sign sign = Allocated.of(Sign.class);
        Allocated.set(hud, GuiIngame.class, "streamIndicator", sign);
        hud.renderStreamIndicator(300.0F, 200.0F);
        assertEquals(290, sign.x);
        assertEquals(10, sign.y);
    }

    @Test
    void afterTheLastScreenShaderComesNone() throws Exception {
        EntityRenderer renderer = Allocated.of(EntityRenderer.class);
        var index = EntityRenderer.class.getDeclaredField("shaderIndex");
        index.setAccessible(true);
        index.setInt(renderer, EntityRenderer.shaderCount - 1);
        renderer.activateNextShader();
        assertEquals(EntityRenderer.shaderCount, index.getInt(renderer));
        assertNull(renderer.getShaderGroup());
    }

    @Test
    void aNewWindowSizeReachesTheShaderThatIsOn() throws Exception {
        EntityRenderer renderer = Allocated.of(EntityRenderer.class);
        Chain chain = Allocated.of(Chain.class);
        Allocated.set(renderer, EntityRenderer.class, "theShaderGroup", chain);
        renderer.updateShaderGroupSize(640, 360);
        assertEquals(640, chain.width);
        assertEquals(360, chain.height);
    }
}
