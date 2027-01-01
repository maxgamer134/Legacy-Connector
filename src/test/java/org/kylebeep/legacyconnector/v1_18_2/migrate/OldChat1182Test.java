package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.BitSet;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.LastSeenMessages;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.ServerChatEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.ChatLines;
import org.kylebeep.legacyconnector.loader.transform.OneCall1201;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A player's line of chat as mods of 1.14.4 to 1.18.2 read and change it, and the packet they send one with. */
class OldChat1182Test implements Opcodes {
    private static final String EVENT = "net/neoforged/neoforge/event/ServerChatEvent", LINE = "Lnet/minecraft/network/chat/Component;";

    public static class Steve extends ServerPlayer {
        private Steve() {
            super(null, null, null, null);
        }

        @Override
        public Component getDisplayName() {
            return Component.literal("Steve");
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static ServerChatEvent says(String words) throws ReflectiveOperationException {
        var player = Allocated.of(Steve.class);
        Allocated.set(player, net.minecraft.world.entity.player.Player.class, "gameProfile", new com.mojang.authlib.GameProfile(new java.util.UUID(0, 1), "Steve"));
        return new ServerChatEvent(player, words, Component.literal(words));
    }

    private static Component get(String version, ServerChatEvent event) {
        return (Component) OneCall1201.virtual(version, EVENT, "getComponent", "()" + LINE, event);
    }

    private static void set(String version, ServerChatEvent event, Component line) {
        OneCall1201.virtual(version, EVENT, "setComponent", "(" + LINE + ")V", event, line);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.14.4", "1.16.5", "1.17.1", "1.18.2"})
    void theComponentIsTheWholeLine(String version) throws ReflectiveOperationException {
        var event = says("hi");
        assertEquals(Component.translatable("chat.type.text", "Steve", "hi").getString(), get(version, event).getString());
        assertTrue(get(version, event).getString().contains("Steve"), get(version, event).getString());
        Component left = Component.literal("[Admin] ").append(get(version, event));
        set(version, event, left);
        assertEquals(left, ChatLines.line(event), "sent as it is");
        assertSame(left, get(version, event), "the next mod goes on from it");
        assertEquals("hi", event.getRawText());
        assertFalse(event.isCanceled());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.16.5", "1.18.2"})
    void newWordsNoLineAndTheSameLine(String version) throws ReflectiveOperationException {
        var event = says("hi");
        set(version, event, get(version, event));
        assertEquals(Component.literal("hi"), event.getMessage());
        assertNull(ChatLines.line(event));
        set(version, event, Component.translatable("chat.type.text", Component.literal("Steve"), "ho"));
        assertEquals(Component.literal("ho"), event.getMessage(), "the words alone: the game puts the name in front, once");
        assertNull(ChatLines.line(event));
        assertTrue(get(version, event).getString().contains("ho"));
        set(version, event, null);
        assertTrue(event.isCanceled());
    }

    /** {@code event.getComponent().getStyle()...} and {@code append} on the line itself, without a call of the setter. */
    @Test
    void aLineAddedToInPlace() throws ReflectiveOperationException {
        var event = says("hi");
        ((MutableComponent) get("1.18.2", event)).append("!");
        assertTrue(get("1.18.2", event).getString().endsWith("!"));
        set("1.18.2", event, get("1.18.2", event));
        assertNotNull(ChatLines.line(event));
        assertTrue(ChatLines.line(event).getString().endsWith("hi!") || ChatLines.line(event).getString().endsWith("!"));
    }

    @Test
    void linksCouldBeClickedUpTo1165() throws ReflectiveOperationException {
        assertEquals("http://example.com", link(get("1.16.5", says("see http://example.com"))));
        assertNull(link(get("1.18.2", says("see http://example.com"))));
    }

    private static String link(Component line) {
        return line.visit((style, text) -> style.getClickEvent() != null && style.getClickEvent().getAction() == ClickEvent.Action.OPEN_URL
                ? java.util.Optional.of(style.getClickEvent().getValue()) : java.util.Optional.<String>empty(), net.minecraft.network.chat.Style.EMPTY).orElse(null);
    }

    /** An item shown in chat: the mod makes the event with the whole line, posts it and sends what is left of the line to everybody itself. */
    @ParameterizedTest
    @ValueSource(strings = {"1.14.4", "1.16.5", "1.18.2"})
    void anEventAModMakesHasTheLineItWasMadeWith(String version) throws ReflectiveOperationException {
        Component line = Component.translatable("chat.type.text", "Steve", Component.literal("[Stick]"));
        String arguments = "(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;" + LINE + ")V";
        var event = (ServerChatEvent) made(version, EVENT, arguments, ServerPlayer.class, says("x").getPlayer(), String.class, "[Stick]", Component.class, line);
        assertEquals(Component.literal("[Stick]"), event.getMessage(), "the words for newer mods");
        assertSame(line, get(version, event), "no second name");
        Component left = Component.literal("* ").append(line);
        set(version, event, left);
        assertSame(left, get(version, event));
        ChatLines.answer(event, left, line);
        assertSame(line, ChatLines.line(event), "what mods of other versions left");
        ChatLines.listen();
        assertFalse(net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled(), "the mod sends it, not the layer");
        assertSame(line, get(version, event));
        set(version, event, null);
        assertTrue(event.isCanceled());
    }

    /** The control: the later event's own message has neither the name nor a place for one. */
    @Test
    void theLaterEventHasTheWordsAlone() throws ReflectiveOperationException {
        assertEquals("hi", says("hi").getMessage().getString());
    }

    private static int made;

    /** {@code new owner(arguments)} in a mod's class; the values with their types in front. */
    private static Object made(String version, String owner, String desc, Object... typed) throws ReflectiveOperationException {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = "testmod/Makes" + ++made;
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", desc.substring(0, desc.length() - 1) + "L" + owner + ";", null, null);
        m.instructions.add(new TypeInsnNode(NEW, owner));
        m.instructions.add(new InsnNode(DUP));
        Class<?>[] types = new Class<?>[typed.length / 2];
        Object[] values = new Object[types.length];
        for (int k = 0; k < types.length; k++) {
            types[k] = (Class<?>) typed[2 * k];
            values[k] = typed[2 * k + 1];
            m.instructions.add(new VarInsnNode(ALOAD, k));
        }
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, owner, "<init>", desc, false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = types.length + 2;
        m.maxLocals = types.length;
        node.methods.add(m);
        return OneCall1201.define(version, node).getMethod("run", types).invoke(null, values);
    }

    private static ServerboundChatPacket packet(String version, String text) throws ReflectiveOperationException {
        return (ServerboundChatPacket) made(version, "net/minecraft/network/protocol/game/ServerboundChatPacket", "(Ljava/lang/String;)V", String.class, text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.14.4", "1.16.5", "1.17.1", "1.18.2"})
    void aPacketOfTheTextAloneIsALineOnce(String version) throws ReflectiveOperationException {
        var packet = packet(version, "/say  hi ");
        assertEquals("/say  hi ", packet.message());
        assertEquals("/say hi", OldChatPackets1182.line(packet));
        assertNull(OldChatPackets1182.line(packet), "what goes out for it is a packet of its own");
        assertEquals(256, packet(version, "x".repeat(300)).message().length());
    }

    @Test
    void aSignedPacketOfTheGameIsLeftAlone() {
        var time = Instant.now();
        var seen = new LastSeenMessages.Update(0, new BitSet(20));
        OldChatPackets1182.packet("hi");
        assertNull(OldChatPackets1182.line(new ServerboundChatPacket("hi", time, 0L, null, seen)));
        assertNull(OldChatPackets1182.line(null));
    }
}
