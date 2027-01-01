package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;

/** Helpers of forward stage B (mc-calls.tsv) for the chat API 1.19 replaced. */
public final class Chat1182 {
    private Chat1182() {}

    /** 1.18.2's {@code Component.getContents()} answered the component's own text: a literal's text, "" for every other kind. */
    public static String contents(Component c) {
        if (c == null) return "";
        if (c.getContents() instanceof net.minecraft.network.chat.contents.SelectorContents selector) return selector.getPattern();
        return c.getContents() instanceof PlainTextContents text ? text.text() : "";
    }

    /** {@code ServerPlayer.sendMessage(Component, ChatType, UUID)}: GAME_INFO went to the action bar, the others to the chat. */
    public static void sendMessage(ServerPlayer player, Component message, LegacyChatType1182 type, UUID sender) {
        if (type == LegacyChatType1182.GAME_INFO) player.displayClientMessage(message, true);
        else player.sendSystemMessage(message);
    }

    /** {@code PlayerList.broadcastMessage(Component, ChatType, UUID)}. */
    public static void broadcastMessage(PlayerList list, Component message, LegacyChatType1182 type, UUID sender) {
        list.broadcastSystemMessage(message, type == LegacyChatType1182.GAME_INFO);
    }
    /** 1.18.2 {@code PlayerList.broadcastToTeam(player, message)} (removed in 1.19): the other members of the player's team get the message. */
    public static void broadcastToTeam(PlayerList list, net.minecraft.world.entity.player.Player player, Component message) {
        net.minecraft.world.scores.Team team = player.getTeam();
        if (team == null) return;
        for (String name : team.getPlayers()) {
            ServerPlayer member = list.getPlayerByName(name);
            if (member != null && member != player) member.sendSystemMessage(message);
        }
    }

    /** 1.18.2 {@code PlayerList.broadcastToAllExceptTeam(player, message)} (removed in 1.19): everyone outside the player's team, everyone when it has none. */
    public static void broadcastToAllExceptTeam(PlayerList list, net.minecraft.world.entity.player.Player player, Component message) {
        net.minecraft.world.scores.Team team = player.getTeam();
        if (team == null) {
            list.broadcastSystemMessage(message, false);
            return;
        }
        for (ServerPlayer p : list.getPlayers()) if (p.getTeam() != team) p.sendSystemMessage(message);
    }
}
