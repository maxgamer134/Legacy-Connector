package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.stream.StreamSupport;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.loader.transform.OneCall1201;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/**
 * Which fake players an old mod's class gets, and when a menu one opened is closed. That these players sit down and open menus is the mixin's work, which
 * no class loaded here has: {@code FakePlayers1201MixinTest} applies it and asks the real class.
 */
class FakePlayers1201Test implements Opcodes {
    private static final String FAKE = "net/neoforged/neoforge/common/util/FakePlayer", LEVEL = "Lnet/minecraft/server/level/ServerLevel;", PROFILE = "Lcom/mojang/authlib/GameProfile;";

    private static List<String> calls(ClassNode node, String version) {
        OneCall1201.define(version, node);
        return node.methods.stream().filter(m -> m.name.equals("run") || m.name.equals("<init>")).flatMap(m -> StreamSupport.stream(m.instructions.spliterator(), false)).filter(MethodInsnNode.class::isInstance)
                .map(MethodInsnNode.class::cast).map(c -> c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name).toList();
    }

    private static ClassNode type(String parent) {
        ClassNode node = new ClassNode();
        node.visit(V17, ACC_PUBLIC, "testmod/Uses", null, parent, null);
        return node;
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.16.5", "1.18.2", "1.20.1"})
    void theOnesAModAsksForAreClosing(String version) {
        ClassNode node = type("java/lang/Object");
        var m = node.visitMethod(ACC_STATIC, "run", "(" + LEVEL + PROFILE + ")V", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKESTATIC, FAKE + "Factory", "get", "(" + LEVEL + PROFILE + ")L" + FAKE + ";", false);
        m.visitInsn(POP);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESTATIC, FAKE + "Factory", "getMinecraft", "(" + LEVEL + ")L" + FAKE + ";", false);
        m.visitInsn(POP);
        m.visitTypeInsn(NEW, FAKE);
        m.visitInsn(DUP);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKESPECIAL, FAKE, "<init>", "(" + LEVEL + PROFILE + ")V", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        m.visitMaxs(4, 2);
        assertEquals(List.of("FakePlayers1201.get", "FakePlayers1201.getMinecraft", "FakePlayers1201.made"), calls(node, version));
    }

    /** Its class tells whose it is; the constructor of the parent stays. */
    @Test
    void aClassOfItsOwnKeepsItsConstructor() {
        ClassNode node = type(FAKE);
        var m = node.visitMethod(ACC_PUBLIC, "<init>", "(" + LEVEL + PROFILE + ")V", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitVarInsn(ALOAD, 2);
        m.visitMethodInsn(INVOKESPECIAL, FAKE, "<init>", "(" + LEVEL + PROFILE + ")V", false);
        m.visitInsn(RETURN);
        m.visitMaxs(3, 3);
        assertEquals(List.of("FakePlayer.<init>"), calls(node, "1.20.1"));
        assertFalse(FakePlayers1201.oldClass(FakePlayer.class));
    }

    /** What the mixin replaces is there: NeoForge's refusals. */
    @Test
    void theRefusalIsNeoForges() throws ReflectiveOperationException {
        assertEquals(boolean.class, FakePlayer.class.getDeclaredMethod("startRiding", Entity.class, boolean.class).getReturnType());
        assertEquals(OptionalInt.class, FakePlayer.class.getDeclaredMethod("openMenu", MenuProvider.class, Consumer.class).getReturnType());
        assertEquals(void.class, FakePlayer.class.getDeclaredMethod("openHorseInventory", AbstractHorse.class, Container.class).getReturnType());
    }

    /** Made without a server; counts how often its menu is closed. */
    private static final class Closing extends FakePlayer {
        int closed;

        private Closing() {
            super(null, null);
        }

        @Override
        public void closeContainer() {
            closed++;
            containerMenu = inventoryMenu;
        }
    }

    private static final class Menu extends AbstractContainerMenu {
        private Menu() {
            super(null, 1);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    private static Closing player() throws ReflectiveOperationException {
        GameForTests.boot();
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) field.get(null);
        Closing player = (Closing) unsafe.allocateInstance(Closing.class);
        var inventory = Player.class.getDeclaredField("inventoryMenu");
        inventory.setAccessible(true);
        inventory.set(player, unsafe.allocateInstance(InventoryMenu.class));
        player.containerMenu = player.inventoryMenu;
        return player;
    }

    @Test
    void anOpenedMenuIsClosedAndThePlayerHasItsOwnAgain() throws ReflectiveOperationException {
        Closing player = player();
        Menu menu = new Menu();
        player.containerMenu = menu;
        Runnable close = FakePlayers1201.closing(player);
        assertNotNull(close);
        assertSame(menu, player.containerMenu, "the caller can still use it");
        close.run();
        assertSame(player.inventoryMenu, player.containerMenu);
        assertEquals(1, player.closed);
        close.run();
        assertEquals(1, player.closed, "once");
    }

    /** The next menu closes the one before by itself (ServerPlayer.openMenu); the first one's end must not take the second away. */
    @Test
    void aLaterMenuIsLeftToItsOwnEnd() throws ReflectiveOperationException {
        Closing player = player();
        player.containerMenu = new Menu();
        Runnable first = FakePlayers1201.closing(player);
        Menu second = new Menu();
        player.containerMenu = second;
        assertNotNull(first);
        first.run();
        assertSame(second, player.containerMenu);
        assertEquals(0, player.closed);
    }

    /** The provider made none: nothing to do later. */
    @Test
    void withoutAMenuNothingWaits() throws ReflectiveOperationException {
        assertNull(FakePlayers1201.closing(player()));
    }
}
