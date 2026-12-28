package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.Connection;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/**
 * Forward stage C (1.19.2 -> 1.20.1), stage 1 rows for commands, the network and chat (forward/1.19.2/mc-calls.tsv). Each method stands for a 1.19.2
 * member the translated code called; the comment names it.
 */
public final class Stage1Commands {
    private Stage1Commands() {}

    /** {@code CommandSourceStack.sendSuccess(Component, boolean)}: 1.20 takes a supplier. */
    public static void sendSuccess(CommandSourceStack source, Component message, boolean broadcast) {
        source.sendSuccess(() -> message, broadcast);
    }

    /** {@code ServerGamePacketListenerImpl.connection} (a public field in 1.19.2, protected in the common listener since 1.20.2). */
    public static Connection connection(ServerGamePacketListenerImpl listener) {
        return listener.getConnection();
    }

    /** 1.19.0's {@code ChatType.SYSTEM}. */
    public static ResourceKey<ChatType> systemChatType() {
        return ResourceKey.create(Registries.CHAT_TYPE, Identifier.withDefaultNamespace("system"));
    }

    /** 1.19.0's {@code ServerPlayer.sendSystemMessage(Component, ResourceKey<ChatType>)}: the "game info" type was the line above the hotbar. */
    public static void sendSystemMessage(ServerPlayer player, Component message, ResourceKey<ChatType> type) {
        player.sendSystemMessage(message, type != null && type.identifier().getPath().equals("game_info"));
    }
}
