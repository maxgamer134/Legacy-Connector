package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;

/**
 * 1.19.2's {@code ChatType.BoundNetwork(chatType, name, targetName)}: a chat type by its network id, with the sender's and target's names. 1.21.1
 * sends a {@link ChatType.Bound} over the registry holder instead. A mod builds one for a chat packet of its own (shown through system chat,
 * {@link ClientChat1192#playerChatPacket}). Row: forward/1.19.2/mc-classes.tsv.
 */
public record LegacyChatTypeBound1192(int chatType, Component name, Component targetName) {
    /** The message as this chat type decorates it (its translation with the names), or the message itself when the id names no chat type. */
    public Component decorate(Component message, RegistryAccess access) {
        if (access != null) {
            Optional<Holder.Reference<ChatType>> type = access.lookup(Registries.CHAT_TYPE).flatMap(r -> r.get(chatType));
            if (type.isPresent()) return new ChatType.Bound(type.get(), name, Optional.ofNullable(targetName)).decorate(message);
        }
        return message;
    }
}
