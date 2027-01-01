package org.kylebeep.legacyconnector.v1_18_2.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Up to 1.18.2 mods were told the chat begins 48 above the bottom edge, and one that leaves it alone leaves it where it is. */
class ChatPlace1182Test {
    private static CustomizeGuiOverlayEvent.Chat chat() throws Exception {
        GameForTests.boot();
        return new CustomizeGuiOverlayEvent.Chat(null, Allocated.of(GuiGraphics.class), DeltaTracker.ONE, 0, 240 - 40);
    }

    @Test
    void aHandlerSeesTheOldPlaceAndMovesFromThere() throws Exception {
        var left = chat();
        int[] seen = new int[1];
        GuiEvents1182.chatPlace(left, old -> seen[0] = old.getPosY());
        assertEquals(240 - 48, seen[0]);
        assertEquals(240 - 40, left.getPosY());
        var moved = chat();
        GuiEvents1182.chatPlace(moved, old -> old.setPosY(old.getPosY() - 20));
        assertEquals(240 - 60, moved.getPosY());
    }

    /** 1.19.2's event is read and written by the mod itself. */
    @Test
    void aHandlerOf1192SeesTheOldPlaceToo() throws Exception {
        var chat = chat();
        int y = org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.chatPosY(chat);
        assertEquals(240 - 48, y);
        org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.setChatPosY(chat, y);
        assertEquals(240 - 40, chat.getPosY());
    }

    private static GuiGraphics graphics(com.mojang.blaze3d.vertex.PoseStack pose) throws Exception {
        GameForTests.boot();
        GuiGraphics graphics = Allocated.of(GuiGraphics.class);
        Allocated.set(graphics, GuiGraphics.class, "pose", pose);
        return graphics;
    }

    /** The chat's own event and the post event of CHAT, heard while {@code run} draws. */
    private static java.util.List<String> heard(java.util.function.Consumer<RenderGameOverlay1182.Chat> mod, java.util.function.Consumer<java.util.List<String>> run)
            throws Exception {
        var heard = new java.util.ArrayList<String>();
        try (var events = new org.kylebeep.legacyconnector.GameEvents()) {
            events.on(RenderGameOverlay1182.Chat.class, e -> {
                heard.add("chat");
                mod.accept(e);
            }).on(RenderGameOverlay1182.Post.class, e -> heard.add("post " + e.getType()));
            run.accept(heard);
        }
        return heard;
    }

    @Test
    void theChatOfTheHudIsFollowedByItsPostEvent() throws Exception {
        var g = graphics(new com.mojang.blaze3d.vertex.PoseStack());
        var e = chat();
        assertEquals(java.util.List.of("chat", "drawn", "post CHAT"), heard(c -> {}, h -> {
            GuiEvents1182.onChat(e);
            GuiEvents1182.hudChat(g, () -> h.add("drawn"));
        }));
        assertEquals(java.util.List.of("chat"), heard(c -> c.setCanceled(true), h -> {
            GuiEvents1182.onChat(e);
            GuiEvents1182.hudChat(g, () -> h.add("drawn"));
        }), "a mod that draws its own chat");
        assertEquals(java.util.List.of("drawn"), heard(c -> {}, h -> GuiEvents1182.hudChat(g, () -> h.add("drawn"))), "no old mod was asked");
    }

    @Test
    void theChatUnderTheChatScreenIsWhereTheModPutIt() throws Exception {
        var pose = new com.mojang.blaze3d.vertex.PoseStack();
        var g = graphics(pose);
        var at = new org.joml.Vector3f();
        assertEquals(java.util.List.of("chat", "drawn", "post CHAT"), heard(c -> {
            assertEquals(240 - 48, c.getPosY());
            c.setPosX(7);
            c.setPosY(c.getPosY() - 20);
        }, h -> GuiEvents1182.openChat(g, 240, () -> {
            h.add("drawn");
            pose.last().pose().getTranslation(at);
        })));
        assertEquals(new org.joml.Vector3f(7, -20, 0), at);
        assertEquals(new org.joml.Vector3f(), pose.last().pose().getTranslation(new org.joml.Vector3f()), "the rest of the screen stays");
        assertEquals(java.util.List.of("chat"), heard(c -> c.setCanceled(true), h -> GuiEvents1182.openChat(g, 240, () -> h.add("drawn"))));
    }
}
