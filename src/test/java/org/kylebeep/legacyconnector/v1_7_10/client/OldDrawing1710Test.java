package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What 1.7.10 mods ask of the text wrapping, the camera and the first person hand. Expected values follow the steps of 1.7.10's own methods. */
class OldDrawing1710Test {
    /** The game's font with every character ten wide. */
    public static final class Ten extends FontRenderer {
        @Override
        public int getCharWidth(char c) {
            return c == 167 ? -1 : 10;
        }
    }

    public static class OwnHand extends ItemRenderer {
        @Override
        public void renderItemInFirstPerson(float partialTicks) {}
    }

    public static final class SameHand extends OwnHand {}

    public static final class OtherTick extends ItemRenderer {
        @Override
        public void updateEquippedItem() {}
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aWrappedLineKeepsTheFormattingOfTheOneBefore() {
        var font = new Ten();
        assertEquals(List.of("\u00a7cab", "\u00a7c\u00a7lcd", "\u00a7c\u00a7lef"), font.listFormattedStringToWidth("\u00a7cab \u00a7lcd ef", 25));
        assertEquals(List.of("\u00a7lab\u00a79", "\u00a79cd"), font.listFormattedStringToWidth("\u00a7lab\u00a79 cd", 25), "a colour ends the styles before it");
        assertEquals("ab\n\ncd", font.wrapFormattedStringToWidth("ab\n\ncd", 25), "line breaks of the text stay");
        assertEquals(List.of(""), font.listFormattedStringToWidth("", 25));
        assertEquals(27, font.splitStringWidth("ab cd ef", 25));
    }

    @Test
    void aWidthBelowOneCharacterEnds() {
        assertEquals(List.of("\u00a7ca", "\u00a7cb", "\u00a7cc"), new Ten().listFormattedStringToWidth("\u00a7cabc", 5));
    }

    private static Vector3f seen(float roll, float pitch, float yaw, Vec3 origin, double x, double y, double z) {
        PoseStack pose = new PoseStack();
        RenderContext.beginWorld(pose, type -> {
            throw new AssertionError("nothing is drawn");
        }, 0, OverlayTexture.NO_OVERLAY, RenderContext.KIND_SKY);
        try {
            EntityRenderer.mcc$orient(roll, pitch, yaw, origin);
            return RenderContext.pose().last().pose().transformPosition(new Vector3f((float) x, (float) y, (float) z));
        } finally {
            RenderContext.end();
        }
    }

    private static void at(Vector3f got, double x, double y, double z) {
        assertEquals(0, got.distance((float) x, (float) y, (float) z), 1.0E-4, got + " for " + x + " " + y + " " + z);
    }

    @Test
    void theCameraTurnsAnEmptyMatrix() throws NoSuchMethodException {
        double yaw = Math.toRadians(45), pitch = Math.toRadians(30);
        at(seen(0, 30, 45, Vec3.ZERO, -Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch)), 0, 0, -1);
        at(seen(90, 0, 180, Vec3.ZERO, 1, 0, 0), 0, 1, 0);
        at(seen(0, 0, 0, new Vec3(0, 0, 4), 0, 0, 0), 0, 0, -4); // third person: the viewer stands four blocks before the camera
        assertEquals(void.class, EntityRenderer.class.getDeclaredMethod("orientCamera", float.class).getReturnType(), "mods look it up");
    }

    @Test
    void onlyAReplacedHandIsDrawnByTheMod() {
        assertFalse(ClientEvents1710.ownHand(ItemRenderer.class));
        assertFalse(ClientEvents1710.ownHand(OtherTick.class));
        assertTrue(ClientEvents1710.ownHand(OwnHand.class));
        assertTrue(ClientEvents1710.ownHand(SameHand.class));
    }
}
