package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.LastSeenMessages;
import net.minecraft.network.chat.LastSeenMessagesTracker;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.SignedMessageBody;
import net.minecraft.network.chat.SignedMessageChain;

/**
 * The client's 1.19.2 chat signing ({@code LocalPlayer.buildSignedContent}, {@code createMessageSigner}, {@code signMessage},
 * {@code ClientPacketListener.generateMessageAcknowledgements}), which a mod calls to send a chat message of its own through its own packet (an item
 * shared in chat). 1.19.3 moved signing into the connection: the message is signed by the connection's chain as {@code sendChat} signs it (plain text,
 * time, salt, the acknowledged messages), so the server checks it as any chat message.
 */
public final class ClientChat1192 {
    private ClientChat1192() {}


    private static Object read(Field[] cache, ClientPacketListener connection, String name) {
        try {
            Field f = cache[0];
            if (f == null) {
                f = ClientPacketListener.class.getDeclaredField(name);
                f.setAccessible(true);
                cache[0] = f;
            }
            return f.get(connection);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("ClientPacketListener." + name + " cannot be read", e);
        }
    }

    private static final Field[] ENCODER = new Field[1];
    private static final Field[] TRACKER = new Field[1];

    /** {@code player.buildSignedContent(plain, decorated)}: the message and the component the player previewed it as (null: none). */
    public static LegacyChatMessageContent1192 buildSignedContent(LocalPlayer player, String plain, Component decorated) {
        return decorated != null ? new LegacyChatMessageContent1192(plain, decorated) : new LegacyChatMessageContent1192(plain);
    }

    /** {@code player.createMessageSigner()}: the player's id, now, a new salt. */
    public static LegacyMessageSigner1192 createMessageSigner(LocalPlayer player) {
        return LegacyMessageSigner1192.create(player.getUUID());
    }

    /**
     * {@code player.signMessage(signer, content, lastSeen)}: the plain text signed by the connection's chain (null without a chat session: an unsigned
     * message, as 1.21.1 sends one). The decoration is not signed: 1.21.1's server decorates after its check.
     */
    public static MessageSignature signMessage(LocalPlayer player, LegacyMessageSigner1192 signer, LegacyChatMessageContent1192 content, LastSeenMessages lastSeen) {
        SignedMessageChain.Encoder chain = (SignedMessageChain.Encoder) read(ENCODER, player.connection, "signedMessageEncoder");
        if (chain == null) return null;
        return chain.pack(new SignedMessageBody(content.plain(), signer.timeStamp(), signer.salt(), lastSeen));
    }

    /** {@code connection.generateMessageAcknowledgements()}: the messages the next chat message acknowledges (applied, as {@code sendChat} does). */
    public static LegacyLastSeenUpdate1192 generateMessageAcknowledgements(ClientPacketListener connection) {
        LastSeenMessagesTracker.Update update = ((LastSeenMessagesTracker) read(TRACKER, connection, "lastSeenMessages")).generateAndApplyUpdate();
        return new LegacyLastSeenUpdate1192(update.lastSeen(), update.update());
    }

    /**
     * The sender's entry in the player list, which 1.19.2's {@code ChatListener.showMessageToPlayer} took where 1.19.3+ take the sender's profile (mixin
     * argument map): the listed player of that profile's id, null when the sender is not listed or there is no connection (1.19.2 passed null then too).
     */
    public static PlayerInfo playerInfoOf(GameProfile profile) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return profile == null || connection == null ? null : connection.getPlayerInfo(profile.getId());
    }

    /**
     * The message 1.19.2's {@code ChatListener.processNonPlayerChatMessage} received with a chat message no player sent (the server's own {@code /say},
     * {@code /me}, {@code /msg}): an unsigned message of the system sender with that text. 1.19.3 sends such messages as disguised chat, which carries
     * the decorated text only (mixin argument map of {@code handleDisguisedChatMessage}).
     */
    public static PlayerChatMessage systemMessage(Component decorated) {
        return PlayerChatMessage.system(decorated == null ? "" : decorated.getString());
    }

    /**
     * 1.19.2's {@code new ClientboundPlayerChatPacket(message, chatType)} built by a mod (a message shown to the local player only, as a waypoint
     * share): a system chat packet of the message as its chat type decorates it. Never a player chat packet: 1.21.1's needs the sender's signed chain
     * (index, session), and one that does not fit it disconnects the client.
     */
    public static net.minecraft.network.protocol.game.ClientboundSystemChatPacket playerChatPacket(PlayerChatMessage message, LegacyChatTypeBound1192 chatType) {
        Component content = message.decoratedContent();
        Minecraft mc = Minecraft.getInstance();
        net.minecraft.core.RegistryAccess access = mc != null && mc.getConnection() != null ? mc.getConnection().registryAccess() : null;
        return new net.minecraft.network.protocol.game.ClientboundSystemChatPacket(chatType == null ? content : chatType.decorate(content, access), false);
    }

    /**
     * {@code listener.handlePlayerChat(packet)}: a mod's own packet ({@link #playerChatPacket}) goes to the system chat handler, a real player chat
     * packet (one a mod forwards) to the player chat handler.
     */
    public static void handlePlayerChat(ClientPacketListener listener, Object packet) {
        if (packet instanceof net.minecraft.network.protocol.game.ClientboundSystemChatPacket system) listener.handleSystemChat(system);
        else listener.handlePlayerChat((net.minecraft.network.protocol.game.ClientboundPlayerChatPacket) packet);
    }

    /** Depth of the chat window's line rebuild on the render thread ({@code ChatRefreshLegacyFlagMixin}); re-entrant. */
    private static int refreshDepth;

    public static void refreshStart() {
        refreshDepth++;
    }

    public static void refreshDone() {
        refreshDepth--;
    }

    /**
     * The {@code refresh} argument of 1.19.2's {@code ChatComponent.addMessage(content, signature, addedTime, tag, refresh)} at the point 1.21.1 adds a
     * message's lines ({@code addMessageToDisplayQueue}): true while the window rebuilds its lines from its messages, false for a new message (mixin
     * argument tables).
     */
    public static boolean refreshing() {
        return refreshDepth > 0;
    }

    /**
     * The {@code addedTime} argument of 1.19.2's {@code ChatComponent.addMessage(content, signature, addedTime, tag, refresh)} for a new message: the GUI
     * ticks, which 1.21.1's {@code addMessage(content, signature, tag)} reads for the message it makes (mixin argument tables).
     */
    public static int guiTicks() {
        Minecraft mc = Minecraft.getInstance();
        return mc == null || mc.gui == null ? 0 : mc.gui.getGuiTicks();
    }

    // the arguments 1.19.2's ChatComponent.addMessage(content, signature, addedTime, tag, refresh) had, from the message 1.21.1's
    // addMessageToDisplayQueue(message) gets (mixin argument tables)

    public static Component messageContent(GuiMessage message) {
        return message.content();
    }

    public static MessageSignature messageSignature(GuiMessage message) {
        return message.signature();
    }

    public static int messageAddedTime(GuiMessage message) {
        return message.addedTime();
    }

    public static GuiMessageTag messageTag(GuiMessage message) {
        return message.tag();
    }
}
