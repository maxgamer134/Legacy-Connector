package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.WorldRenderer;
import org.joml.Matrix4f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Members of 1.7.10's world and entity renderers that mods count with or call by reflection. */
class MissingClientMembers1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /**
     * A mod marks the section of the block (100, 70, -33) by its place in the array, (z % deep * tall + y % tall) * wide + x % wide with negative rests
     * moved up, as RenderGlobal.markRenderersForNewPosition filled it. Without a game the render distance is 8 chunks: 17 by 16 by 17 sections.
     */
    @Test
    void theSectionsAreCountedAsLoadRenderersMadeThem() throws Exception {
        RenderGlobal renderer = Allocated.of(RenderGlobal.class);
        int wide = RenderGlobal.mcc$get$renderChunksWide(renderer);
        int tall = RenderGlobal.mcc$get$renderChunksTall(renderer);
        int deep = RenderGlobal.mcc$get$renderChunksDeep(renderer);
        assertEquals(17, wide);
        assertEquals(16, tall);
        assertEquals(17, deep);
        WorldRenderer[] sections = RenderGlobal.mcc$get$worldRenderers(renderer);
        assertEquals(4624, sections.length);
        int place = (Math.floorMod(-3, deep) * tall + 4) * wide + 6;
        assertEquals(3882, place);
        assertTrue(place < sections.length);
        assertEquals(sections.length, RenderGlobal.mcc$get$sortedWorldRenderers(renderer).length);
        sections[place] = new WorldRenderer();
        assertSame(sections[place], RenderGlobal.mcc$get$worldRenderers(renderer)[place], "a mod's own sections stay in the array");
        List<Object> asked = new ArrayList<>();
        sections[place].isInFrustum = false;
        renderer.clipRenderersByFrustum(new legacyconnector.v1_7_10.net.minecraft.client.renderer.culling.ICamera() {
            @Override public boolean isBoundingBoxInFrustum(legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box) { return asked.add("section"); }
            @Override public void setPosition(double x, double y, double z) {}
        }, 0);
        assertEquals(1, asked.size());
        assertTrue(sections[place].isInFrustum);
    }

    /** A mount that is steered down with the sneak key keeps its rider: the mod's input reads the key and tells the player nothing of it. */
    @Test
    void aModsInputReadsTheKeysForThePlayer() throws Exception {
        var player = Allocated.of(legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP.class);
        var in = new net.minecraft.client.player.Input();
        in.shiftKeyDown = true;
        in.forwardImpulse = 1;
        player.movementInput = new legacyconnector.v1_7_10.net.minecraft.util.MovementInputFromOptions(null);
        assertEquals(false, player.mcc$steer(in, true, 0.3F));
        assertTrue(in.shiftKeyDown, "the game's own input stays as it was read");
        player.movementInput = new legacyconnector.v1_7_10.net.minecraft.util.MovementInputFromOptions(null) {
            @Override public void updatePlayerMoveState() {
                moveForward = 0.3F;
                sneak = false;
                jump = true;
            }
        };
        assertTrue(player.mcc$steer(in, false, 0.3F));
        assertEquals(false, in.shiftKeyDown);
        assertTrue(in.jumping);
        assertEquals(0.3F, in.forwardImpulse, 1.0E-6F);
        player.movementInput = new legacyconnector.v1_7_10.net.minecraft.util.MovementInput() {
            @Override public void updatePlayerMoveState() {
                moveForward = 0.3F;
                sneak = true;
            }
        };
        assertTrue(player.mcc$steer(in, true, 0.45F));
        assertEquals(0.45F, in.forwardImpulse, 1.0E-6F, "the game's sneaking speed in place of 0.3");
    }

    /** Forge's order: the roll about z, the pitch about x, then the yaw and half a turn about y. */
    @Test
    void theCameraTurnIsThatOfOrientCamera() throws Exception {
        assertEquals(void.class, EntityRenderer.class.getDeclaredMethod("orientCamera", float.class).getReturnType());
        PoseStack pose = new PoseStack();
        RenderContext.beginItem(pose, null, 0, 0);
        try {
            CameraTurn.apply(10F, 30F, -60F);
            Matrix4f want = new Matrix4f().rotateZ((float) Math.toRadians(10)).rotateX((float) Math.toRadians(30)).rotateY((float) Math.toRadians(120));
            assertTrue(want.equals(RenderContext.pose().last().pose(), 1.0E-5F), () -> want + " but was " + RenderContext.pose().last().pose());
        } finally {
            RenderContext.endItem();
        }
    }
}
