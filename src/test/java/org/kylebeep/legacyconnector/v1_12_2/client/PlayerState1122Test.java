package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP;
import legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngame;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer;
import legacyconnector.v1_12_2.net.minecraft.util.MouseFilter;
import legacyconnector.v1_12_2.net.minecraft.util.MovementInput;
import legacyconnector.v1_12_2.net.minecraft.util.MovementInputFromOptions;
import legacyconnector.v1_12_2.net.minecraft.util.text.ChatType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** State a mod puts into the client's own objects that 1.12.2 then acted on. */
class PlayerState1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** As a mod's potion that holds the player does it. */
    static final class Held extends MovementInput {
        int asked;

        @Override
        public void updatePlayerMoveState() {
            asked++;
            MovementInput.mcc$set$sneak(this, true);
        }
    }

    @Test
    void aModsInputSteersThePlayer() throws Exception {
        var input = new net.minecraft.client.player.Input();
        assertInstanceOf(MovementInputFromOptions.class, MovementInput.mcc$of(input), "mods tell the game's own by its class");
        EntityPlayerSP player = Allocated.of(EntityPlayerSP.class);
        Held held = new Held();
        EntityPlayerSP.mcc$set$movementInput(player, held);
        assertSame(held, player.mcc$steered());
        assertSame(held, EntityPlayerSP.mcc$get$movementInput(player));
        input.forwardImpulse = 1;
        input.jumping = input.up = true;
        held.updatePlayerMoveState();
        held.mcc$steer(input, false, 0.3F);
        assertEquals(0, input.forwardImpulse);
        assertFalse(input.jumping || input.up);
        assertTrue(input.shiftKeyDown);
        EntityPlayerSP.mcc$set$movementInput(player, new MovementInputFromOptions((legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings) null));
        assertNull(player.mcc$steered());
        EntityPlayerSP.mcc$set$movementInput(player, held);
        EntityPlayerSP.mcc$set$movementInput(player, MovementInput.mcc$of(input));
        assertNull(player.mcc$steered());
    }

    /** 1.12.2 made the player's input once: a mod keeps it, puts its own there and compares what it finds with what it kept. */
    @Test
    void theGamesInputIsOneObject() throws Exception {
        var input = new net.minecraft.client.player.Input();
        var modern = Allocated.of(net.minecraft.client.player.LocalPlayer.class);
        modern.input = input;
        EntityPlayerSP player = Allocated.of(EntityPlayerSP.class);
        Allocated.set(player, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, "mcc$entity", modern);
        MovementInput games = EntityPlayerSP.mcc$get$movementInput(player);
        assertInstanceOf(MovementInputFromOptions.class, games);
        assertSame(games, EntityPlayerSP.mcc$get$movementInput(player));
        EntityPlayerSP.mcc$set$movementInput(player, new Held());
        EntityPlayerSP.mcc$set$movementInput(player, games);
        assertSame(games, EntityPlayerSP.mcc$get$movementInput(player));
        input.jumping = true;
        assertTrue(MovementInput.mcc$get$jump(games));
        modern.input = new net.minecraft.client.player.Input();
        assertNotSame(games, EntityPlayerSP.mcc$get$movementInput(player), "the game made another one");
    }

    @Test
    void aModsInputIsSlowedAsTheGameSlowsNow() {
        MovementInput own = new MovementInput();
        var input = new net.minecraft.client.player.Input();
        MovementInput.mcc$set$moveForward(own, 1);
        own.mcc$steer(input, true, 0.45F);
        assertEquals(0.45F, input.forwardImpulse, 1.0E-5F, "crawling without the key");
        MovementInput.mcc$set$moveForward(own, 0.3F);
        MovementInput.mcc$set$sneak(own, true);
        own.mcc$steer(input, true, 0.45F);
        assertEquals(0.45F, input.forwardImpulse, 1.0E-5F, "the input slowed itself to 0.3");
        own.mcc$steer(input, true, 0.3F);
        assertEquals(0.3F, input.forwardImpulse, 1.0E-5F);
    }

    @Test
    void theCinematicCameraEasesWhatModsAdd() throws Exception {
        EntityRenderer renderer = Allocated.of(EntityRenderer.class);
        Allocated.set(renderer, EntityRenderer.class, "mouseFilterXAxis", new MouseFilter());
        Allocated.set(renderer, EntityRenderer.class, "mouseFilterYAxis", new MouseFilter());
        renderer.smoothCamYaw = 100;
        renderer.smoothCamPartialTicks = 0.5F;
        renderer.mcc$smooth(true, 0.5F);
        assertEquals(2.5F, renderer.smoothCamFilterX, 1.0E-4F);
        assertEquals(0, renderer.smoothCamYaw);
        assertEquals(0, renderer.smoothCamPartialTicks);
        renderer.mcc$smooth(true, 0.5F);
        assertEquals(3.6875F, renderer.smoothCamFilterX, 1.0E-4F);
        renderer.mcc$smooth(false, 0.5F);
        assertEquals(0, renderer.smoothCamFilterX);
        renderer.mcc$smooth(true, 0.5F);
        assertEquals(0, renderer.smoothCamFilterX);
    }

    @Test
    void aModsChatListenerHearsItsKind() {
        GuiIngame hud = GuiIngame.mcc$INSTANCE;
        assertFalse(hud.mcc$hasListeners());
        List<ChatType> said = new ArrayList<>();
        legacyconnector.v1_12_2.net.minecraft.client.gui.chat.IChatListener own = (kind, message) -> said.add(kind);
        hud.chatListeners.get(ChatType.SYSTEM).add(own);
        try {
            assertTrue(hud.mcc$hasListeners());
            hud.mcc$heard(ChatType.SYSTEM, null);
            hud.mcc$heard(ChatType.CHAT, null);
            assertEquals(List.of(ChatType.SYSTEM), said);
            said.clear();
            var louder = new legacyconnector.v1_12_2.net.minecraft.client.gui.chat.NormalChatListener(null) {
                @Override public void say(ChatType kind, legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent message) {
                    said.add(kind);
                    super.say(kind, message); // without a game this would fail: the message is shown already
                }
            };
            hud.chatListeners.get(ChatType.CHAT).add(louder);
            try {
                hud.mcc$heard(ChatType.CHAT, null);
            } finally {
                hud.chatListeners.get(ChatType.CHAT).remove(louder);
            }
            assertEquals(List.of(ChatType.CHAT), said);
        } finally {
            hud.chatListeners.get(ChatType.SYSTEM).remove(own);
        }
    }

    /** A mod's font that draws letter by letter; five letters are wider than the rest. */
    static final class Letters extends FontRenderer {
        final StringBuilder drawn = new StringBuilder();

        @Override public int getCharWidth(char c) { return c >= 'A' && c <= 'E' ? 6 : 5; }

        @Override
        public float renderChar(char c, boolean italic) {
            drawn.append(c);
            return 6;
        }
    }

    @Test
    void scrambledTextIsOtherLettersOfTheSameWidth() {
        Letters font = new Letters();
        font.fontRandom.setSeed(1);
        font.drawString("\u00a7kAAAAAAAAAAAA\u00a7rA", 0, 0, 0xFFFFFF, false);
        assertTrue(font.drawn.toString().matches("[A-E]{12}A"), font.drawn.toString());
        assertNotEquals("AAAAAAAAAAAAA", font.drawn.toString());
    }
}
