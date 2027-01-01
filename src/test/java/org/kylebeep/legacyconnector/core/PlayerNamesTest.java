package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.LinkedList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A player's name as mods of 1.7.10 and 1.12.2 read it, and the parts 1.12.2 mods put around it. */
class PlayerNamesTest {
    private ServerPlayer modern;

    public static class Teamless extends ServerPlayer {
        public Teamless() {
            super(null, null, null, null);
        }

        @Override
        public net.minecraft.world.scores.PlayerTeam getTeam() {
            return null;
        }
    }

    public static class Fake1710 extends legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP {
        public Fake1710() {
            super(null);
        }

        @Override
        public String getCommandSenderName() {
            return "Machine";
        }

        @Override
        public String getDisplayName() {
            return "The Machine";
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void aPlayer() throws Exception {
        modern = Allocated.of(Teamless.class);
        Allocated.set(modern, Player.class, "gameProfile", new com.mojang.authlib.GameProfile(new java.util.UUID(0, 1), "Steve"));
        Allocated.set(modern, Player.class, "prefixes", new LinkedList<>());
        Allocated.set(modern, Player.class, "suffixes", new LinkedList<>());
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "type", net.minecraft.world.entity.EntityType.PLAYER);
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "uuid", new java.util.UUID(0, 1));
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "stringUUID", new java.util.UUID(0, 1).toString());
    }

    @Test
    void in1710ItIsOneText() throws Exception {
        var player = Allocated.of(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.class);
        player.mcc$entity = modern;
        var name = player.getFormattedCommandSenderName();
        assertEquals("Steve", name.getUnformattedTextForChat());
        assertEquals("Steve\u00a7r", name.getFormattedText());
        assertEquals("/msg Steve ", name.getChatStyle().getChatClickEvent().getValue());
        assertNotNull(name.mcc$toModern().getStyle().getHoverEvent(), "the modern tooltip stays");
        var fake = Allocated.of(Fake1710.class);
        fake.mcc$entity = modern;
        assertEquals("The Machine", fake.getFormattedCommandSenderName().getUnformattedTextForChat());
        assertEquals("/msg Machine ", fake.getFormattedCommandSenderName().getChatStyle().getChatClickEvent().getValue());
    }

    @Test
    void a1122ModsPrefixIsTheGames() throws Exception {
        var player = Allocated.of(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.class);
        player.mcc$entity = modern;
        var vip = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString("[VIP] ");
        player.addPrefix(vip);
        player.addSuffix(new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString("!"));
        assertEquals("[VIP] Steve!", player.getDisplayName().getUnformattedText());
        assertEquals("Steve", player.getDisplayNameString());
        assertEquals("[VIP] Steve!", modern.getDisplayName().getString());
        var style = player.getDisplayName().getStyle();
        assertEquals("/msg Steve ", style.getClickEvent().getValue());
        assertEquals("Steve", style.getInsertion());
        var shown = net.minecraft.nbt.TagParser.parseTag(style.getHoverEvent().getValue().getUnformattedText());
        assertEquals(modern.getStringUUID(), shown.getString("id"));
        assertEquals("Steve", shown.getString("name"));
        assertFalse(shown.contains("type"), "a player was in no entity registry");
        assertSame(net.minecraft.world.entity.EntityType.PLAYER,
                style.getHoverEvent().mcc$modern().getValue(net.minecraft.network.chat.HoverEvent.Action.SHOW_ENTITY).type);
        var old = Allocated.of(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.class);
        old.mcc$entity = modern;
        assertEquals("[VIP] Steve!", old.getFormattedCommandSenderName().getUnformattedTextForChat());
        assertEquals("Steve", old.getDisplayName());
        assertTrue(player.getPrefixes().contains(vip));
        assertTrue(player.getPrefixes().remove(vip));
        assertEquals(List.of(), List.copyOf(modern.getPrefixes()));
        player.getSuffixes().clear();
        assertEquals("Steve", player.getDisplayName().getUnformattedText());
    }
}
