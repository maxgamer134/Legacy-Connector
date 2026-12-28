package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientCommonPacketListener;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Raw packets of channels no 1.20.1 channel object owns end where Forge 1.20.1 ended them: {@code LegacyRawPayload.handle} gives such a packet once, on the
 * game thread, to the layer's {@code lc$unownedPayload} on the listener, which makes the call 1.20.1 mods inject at to read their raw channels. NeoForge's
 * {@code handleCustomPayload} is never entered a second time and the layer replaces no method of it.
 */
class RawPayloadListener1201Test {
    private static final Identifier CHANNEL = Identifier.fromNamespaceAndPath("example", "raw");
    private static final String SERVER_MIXIN = "org/kylebeep/legacyconnector/mixin/ServerPacketListenerPayload1201Mixin";
    private static final String CLIENT_MIXIN = "org/kylebeep/legacyconnector/mixin/ClientPacketListenerPayload1201Mixin";

    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        // the custom payload packet classes read the registries in their static initializers
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A client listener; with {@code end}, it also has the layer's method, which runs {@code end} (null: the method reaches its end). */
    private static Object listener(List<String> calls, boolean withEnd, Runnable end) {
        Class<?>[] types = withEnd ? new Class<?>[] {ClientCommonPacketListener.class, LegacyRawPayload.ClientEnd.class}
                : new Class<?>[] {ClientCommonPacketListener.class};
        return Proxy.newProxyInstance(RawPayloadListener1201Test.class.getClassLoader(), types, (proxy, method, args) -> {
            calls.add(method.getName());
            if (method.getName().equals("lc$unownedPayload")) {
                assertTrue(args[0] instanceof ClientboundCustomPayloadPacket);
                if (end == null) LegacyRawPayload.ended();
                else end.run();
            }
            return null;
        });
    }

    @Test
    void withoutTheLayerMethodThePacketFollowsNeoForgesPathUnchanged() {
        // no hosted mixin and no layer method on the listener: NeoForge delivered the payload once, nothing re-enters the listener, it ends untaken
        List<String> calls = new ArrayList<>();
        assertTrue(LegacyRawPayload.deliver(new LegacyRawPayload(CHANNEL, new byte[] {1}), PacketFlow.CLIENTBOUND, listener(calls, false, null)));
        assertEquals(List.of(), calls);
    }

    @Test
    void theLayerMethodGetsThePacketOnceAndHandleCustomPayloadNever() {
        // no injector at the old call: the method runs to its end, the packet is untaken (reported once per channel, as before)
        List<String> calls = new ArrayList<>();
        assertTrue(LegacyRawPayload.deliver(new LegacyRawPayload(CHANNEL, new byte[] {2}), PacketFlow.CLIENTBOUND, listener(calls, true, null)));
        assertEquals(List.of("lc$unownedPayload"), calls);
    }

    @Test
    void anInjectorThatCancelsAtTheOldCallTakesThePacket() {
        List<String> calls = new ArrayList<>();
        assertFalse(LegacyRawPayload.deliver(new LegacyRawPayload(CHANNEL, new byte[] {3}), PacketFlow.CLIENTBOUND, listener(calls, true, () -> {})));
        assertEquals(List.of("lc$unownedPayload"), calls);
        // the wrong side's packet is never handed to a listener
        List<String> other = new ArrayList<>();
        assertTrue(LegacyRawPayload.deliver(new LegacyRawPayload(CHANNEL, new byte[0]), PacketFlow.SERVERBOUND, listener(other, true, null)));
        assertEquals(List.of(), other);
    }

    @Test
    void theOldCallsLiveInTheLayersOwnMethodsAndNoNativeMethodIsReplaced() throws Exception {
        // Forge 1.20.1: the client warned "Unknown custom packet identifier: {}", the server asked NetworkHooks.onCustomPayload (mods' @At targets)
        assertTrue(calls(CLIENT_MIXIN, "lc$unownedPayload", "org/slf4j/Logger.warn(Ljava/lang/String;Ljava/lang/Object;)V"));
        assertTrue(calls(CLIENT_MIXIN, "lc$unownedPayload", "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyRawPayload.silentLogger()Lorg/slf4j/Logger;"));
        assertSame(org.slf4j.helpers.NOPLogger.NOP_LOGGER, LegacyRawPayload.silentLogger(), "1.21.1 prints no such line");
        assertTrue(calls(SERVER_MIXIN, "lc$unownedPayload", "legacyconnector/v1_20_1/net/minecraftforge/network/NetworkHooks.onCustomPayload("
                + "Llegacyconnector/v1_20_1/net/minecraftforge/network/ICustomPacket;Lnet/minecraft/network/Connection;)Z"));
        ClassNode server = node(SERVER_MIXIN);
        for (MethodNode m : server.methods) {
            assertFalse(m.name.equals("handleCustomPayload"), "NeoForge's server handleCustomPayload stays as it is");
            assertTrue(m.visibleAnnotations == null || m.visibleAnnotations.stream().noneMatch(a -> a.desc.contains("Overwrite")), m.name);
            assertTrue(m.invisibleAnnotations == null || m.invisibleAnnotations.stream().noneMatch(a -> a.desc.contains("Overwrite")), m.name);
        }
        // the client put-back of 1.20.1's handleCustomPayload only hands the packet to the parent
        for (MethodNode m : node(CLIENT_MIXIN).methods) {
            if (!m.name.equals("handleCustomPayload")) continue;
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode c) assertEquals("handleCustomPayload", c.name, "only the parent's method");
            }
        }
    }

    private static ClassNode node(String name) throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = RawPayloadListener1201Test.class.getClassLoader().getResourceAsStream(name + ".class")) {
            assertNotNull(in, name);
            new ClassReader(in).accept(node, 0);
        }
        return node;
    }

    private static boolean calls(String mixin, String method, String call) throws Exception {
        for (MethodNode m : node(mixin).methods) {
            if (!m.name.equals(method)) continue;
            for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c && (c.owner + "." + c.name + c.desc).equals(call)) return true;
        }
        return false;
    }
}
