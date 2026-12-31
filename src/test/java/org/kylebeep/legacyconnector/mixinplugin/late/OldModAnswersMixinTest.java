package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The places in the game's classes where an old mod's answer is asked for: their injectors are optional, so a wrong place would be left out without a word. */
class OldModAnswersMixinTest {
    @TempDir
    Path dir;

    /** The name the mixin's handler has in the class. */
    private static String handler(ClassNode node, String name) {
        return node.methods.stream().map(m -> m.name).filter(n -> n.contains(name)).findFirst().orElseThrow();
    }

    private static List<String> calls(ClassNode node, String name, String start) {
        MethodNode m = node.methods.stream().filter(x -> x.name.equals(name) && x.desc.startsWith(start)).findFirst().orElseThrow();
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode c) out.add(c.name.replaceAll(".*\\$legacyconnector\\$|\\$mixinextras\\$.*", "").replaceAll("^legacyconnector\\$", ""));
        }
        return out;
    }

    private static void inOrder(List<String> calls, String... names) {
        int at = -1;
        for (String name : names) {
            int next = calls.subList(at + 1, calls.size()).indexOf(name);
            assertTrue(next >= 0, name + " in " + calls);
            at += next + 1;
        }
    }

    @Test
    void neighbours() throws Exception {
        ClassNode node = PutBackHooks1165MixinTest.applied(dir, "ServerLevelNeighborRefusedLegacyMixin", "net.minecraft.server.level.ServerLevel");
        inOrder(calls(node, "updateNeighborsAt", "("), "onNeighborNotify", "asked", "staysUntold", "updateNeighborsAtExceptFromFacing");
    }

    @Test
    void explosions() throws Exception {
        ClassNode node = PutBackHooks1165MixinTest.applied(dir, "ExplosionWholeDamageLegacyMixin", "net.minecraft.world.level.Explosion");
        inOrder(calls(node, "explode", "("), "getEntityDamageAmount", "wholeDamage", "hurt");
        assertEquals(1, node.methods.stream().filter(m -> m.name.equals("<init>")).filter(m -> {
            for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c && c.name.contains("whoMadeIt")) return true;
            return false;
        }).count(), "the constructor every other one calls");
    }

    @Test
    void aChatPacket() throws Exception {
        ClassNode node = PutBackHooks1165MixinTest.applied(dir, "ClientConnectionOldChat1182Mixin", "net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl");
        inOrder(calls(node, "send", "(Lnet/minecraft/network/protocol/Packet;)V"), "oldChat", "send");
    }

    @Test
    void theLineOfAChatPacket() throws Exception {
        ClassNode node = PutBackHooks1165MixinTest.applied(dir, "ClientPacketListenerOldChat1182Mixin", "net.minecraft.client.multiplayer.ClientPacketListener");
        assertTrue(node.interfaces.contains("org/kylebeep/legacyconnector/v1_18_2/migrate/OldChatPackets1182$Sender"));
        inOrder(calls(node, "legacyconnector$sendOldChat", "("), "asItIs", "generateAndApplyUpdate", "pack", "send");
    }

    @Test
    void aFocusedChild() throws Exception {
        ClassNode node = PutBackHooks1165MixinTest.applied(dir, "ContainerRefocusLegacy1192Mixin", "net.minecraft.client.gui.components.events.AbstractContainerEventHandler");
        inOrder(calls(node, "setFocused", "(Lnet/minecraft/client/gui/components/events/GuiEventListener;)V"), "keepFocus", "focusWithoutFlag");
    }

    @Test
    void aButtonsPicture() throws Exception {
        ClassNode node = PutBackHooks1165MixinTest.applied(dir, "ButtonRenderBg1165Mixin", "net.minecraft.client.gui.components.AbstractButton");
        inOrder(calls(node, "renderWidget", "("), "ownRow", "blitSprite", "renderBg", "renderString");
    }

    @Test
    void theLevelIsACapabilityProvider() throws Exception {
        ClassNode node = PutBackHooks1165MixinTest.applied(dir, "LevelForgeCapsMixin", "net.minecraft.world.level.Level");
        assertTrue(node.interfaces.contains("legacyconnector/v1_20_1/net/minecraftforge/common/capabilities/ICapabilityProvider"));
        inOrder(calls(node, "getCapability", "(Llegacyconnector/"), "objectGetCapability");
    }

    /** The question is asked before 1.21.1 answers, for a block that inherits the answer and for a super call alike. */
    @Test
    void aWetBlockIsAsked() throws Exception {
        ClassNode node = PutBackHooks1165MixinTest.applied(dir, "SimpleWaterloggedBlockMixin", "net.minecraft.world.level.block.SimpleWaterloggedBlock");
        inOrder(calls(node, "canPlaceLiquid", "("), "oldWetBlock");
        inOrder(calls(node, handler(node, "oldWetBlock"), "("), "oldWetBlock", "setReturnValue");
    }

    @Test
    void aSignIsOpened() throws Exception {
        ClassNode node = PutBackHooks1165MixinTest.applied(dir, "SignBlockEditorMixin", "net.minecraft.world.level.block.SignBlock");
        inOrder(calls(node, "openTextEdit", "("), "rememberEditor", "setAllowedPlayerEditor");
        inOrder(calls(node, handler(node, "rememberEditor"), "("), "rememberEditor");
    }

    @Test
    void theWorldsServerConfigs() throws Exception {
        ClassNode node = PutBackHooks1165MixinTest.applied(dir, "ServerConfigDefaultsDropMixin", "net.neoforged.neoforge.server.ServerLifecycleHooks");
        inOrder(calls(node, "handleServerAboutToStart", "("), "dropDefaults", "loadConfigs");
        inOrder(calls(node, handler(node, "dropDefaults"), "("), "beforeWorldConfigs", "intoWorld");
    }
}
