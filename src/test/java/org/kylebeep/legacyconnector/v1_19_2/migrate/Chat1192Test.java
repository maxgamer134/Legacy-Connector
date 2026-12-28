package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.time.Instant;
import java.util.BitSet;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.LastSeenMessages;
import net.minecraft.network.chat.FilterMask;
import net.minecraft.network.chat.LastSeenMessagesTracker;
import net.minecraft.network.chat.LastSeenMessagesValidator;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.SignedMessageBody;
import net.minecraft.network.chat.SignedMessageChain;
import net.minecraft.network.chat.SignedMessageLink;
import net.minecraft.util.SignatureValidator;
import net.minecraft.util.Signer;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The 1.19.2 signed-chat stand-ins: content, preview cache, signature and acknowledgement wire forms, the chat packet. */
class Chat1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void contentIsDecoratedOnlyWithAnotherComponent() {
        assertFalse(new LegacyChatMessageContent1192("hi").isDecorated());
        assertTrue(new LegacyChatMessageContent1192("hi", Component.literal("hi").withStyle(s -> s.withBold(true))).isDecorated());
    }

    /** Handlers ask every chat line for its message and that one for its signer: a system line has both, from nobody (the nil id). */
    @Test
    void aSystemLineHasAMessageFromTheSystem() {
        Component line = Component.literal("Saved ").append(Component.literal("the game").withStyle(s -> s.withBold(true)));
        PlayerChatMessage message = ProbeClientGaps1192.playerChatMessage(new net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System(line, false));
        assertTrue(message.isSystem());
        assertEquals("Saved the game", message.signedContent());
        assertEquals(line, message.decoratedContent());
        assertEquals(net.minecraft.util.Util.NIL_UUID, LegacyMessageSigner1192.of(message).profileId());
    }

    @Test
    void previewIsPulledOnceForItsMessage() {
        LegacyChatPreviewCache1192 cache = new LegacyChatPreviewCache1192();
        Component item = Component.literal("[Diamond]");
        cache.set("[Diamond]", item);
        assertNull(cache.pull("other"));
        assertSame(item, cache.pull("[Diamond]"));
        assertNull(cache.pull("[Diamond]"), "a preview decorates one message");
    }

    @Test
    void signatureAndUpdateRoundTrip() {
        byte[] bytes = new byte[MessageSignature.BYTES];
        bytes[7] = 42;
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        Chat1192.writeSignature(new MessageSignature(bytes), buf);
        Chat1192.writeSignature(null, buf);
        BitSet acked = new BitSet();
        acked.set(3);
        new LegacyLastSeenUpdate1192(LastSeenMessages.EMPTY, new LastSeenMessages.Update(2, acked)).write(buf);
        assertArrayEquals(bytes, Chat1192.readSignature(buf).bytes());
        assertNull(Chat1192.readSignature(buf), "an unsigned message");
        LegacyLastSeenUpdate1192 back = new LegacyLastSeenUpdate1192(buf);
        assertEquals(2, back.modern().offset());
        assertEquals(acked, back.modern().acknowledged());
        assertEquals(0, buf.readableBytes());

        Instant now = Instant.now();
        ServerboundChatPacket packet = Chat1192.chatPacket("[Diamond]", now, 5L, null, true, back);
        assertEquals("[Diamond]", packet.message());
        assertEquals(now, packet.timeStamp());
        assertEquals(5L, packet.salt());
        assertSame(back.modern(), packet.lastSeenMessages());
    }

    /**
     * Online-mode signing (a signed profile key; a hidden client cannot get one from Mojang offline, so this checks it without a server): a message
     * signed through the connection's signing chain, its signature and acknowledgements carried in the 1.19.2 wire form (Quark's packet), passes
     * 1.21.1's own checks on the other side: the signature verifies against the player's public key, and the update applies to the server's
     * last-seen validator (an enforce-secure-profile server rejects the message when either fails).
     */
    @Test
    void signedMessageThroughTheLegacyWirePassesTheServersChecks() throws Exception {
        java.security.KeyPairGenerator generator = java.security.KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048); // a profile key's size: 256-byte signatures
        java.security.KeyPair keys = generator.generateKeyPair();
        UUID player = UUID.randomUUID();
        UUID session = UUID.randomUUID();
        MessageSignature seen = new MessageSignature(new byte[MessageSignature.BYTES]);

        LastSeenMessagesTracker client = new LastSeenMessagesTracker(20);
        client.addPending(seen, true);
        LastSeenMessagesTracker.Update acknowledgements = client.generateAndApplyUpdate();
        SignedMessageBody body = new SignedMessageBody("[Diamond]", Instant.now(), 17L, acknowledgements.lastSeen());
        MessageSignature signature = new SignedMessageChain(player, session).encoder(Signer.from(keys.getPrivate(), "SHA256withRSA")).pack(body);

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        Chat1192.writeSignature(signature, buf);
        new LegacyLastSeenUpdate1192(acknowledgements.lastSeen(), acknowledgements.update()).write(buf);
        MessageSignature received = Chat1192.readSignature(buf);
        LastSeenMessages.Update update = new LegacyLastSeenUpdate1192(buf).modern();

        LastSeenMessagesValidator server = new LastSeenMessagesValidator(20);
        server.addPending(seen);
        Optional<LastSeenMessages> lastSeen = server.applyUpdate(update);
        assertTrue(lastSeen.isPresent(), "the server's last-seen validator accepts the update");
        assertEquals(acknowledgements.lastSeen(), lastSeen.get());

        SignatureValidator validator = SignatureValidator.from(keys.getPublic(), "SHA256withRSA");
        SignedMessageBody serverBody = new SignedMessageBody(body.content(), body.timeStamp(), body.salt(), lastSeen.get());
        assertTrue(new PlayerChatMessage(SignedMessageLink.root(player, session), received, serverBody, null, FilterMask.PASS_THROUGH).verify(validator),
                "the signature verifies against the player's key");
        byte[] tampered = received.bytes().clone();
        tampered[0] ^= 1;
        assertFalse(new PlayerChatMessage(SignedMessageLink.root(player, session), new MessageSignature(tampered), serverBody, null, FilterMask.PASS_THROUGH)
                .verify(validator), "a changed signature does not");
    }
}
