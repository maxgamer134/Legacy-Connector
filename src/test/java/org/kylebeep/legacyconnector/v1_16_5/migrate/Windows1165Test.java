package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.loader.transform.OneCall1201;
import org.kylebeep.legacyconnector.testsupport.SmallLevel;
import org.kylebeep.legacyconnector.v1_16_5.client.ClientEvents1165;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import testentries.OldChest1165;

/** What a mod's window of 1.14.4 to 1.16.5 is answered: the text of an item, the stack a click returned, a click that was handled already. */
class Windows1165Test implements Opcodes {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.15.2", "1.16.5", "1.18.2", "1.20.1"})
    void anItemInATextIsItsPath(String version) {
        String builder = "java/lang/StringBuilder";
        assertEquals("a stick", OneCall1201.virtual(version, builder, "append", "(Ljava/lang/Object;)Ljava/lang/StringBuilder;", new StringBuilder("a "), Items.STICK).toString());
        assertEquals("a stick", OneCall1201.virtual(version, "java/lang/StringBuffer", "append", "(Ljava/lang/Object;)Ljava/lang/StringBuffer;", new StringBuffer("a "), Items.STICK).toString());
        assertEquals("a null", OneCall1201.virtual(version, builder, "append", "(Ljava/lang/Object;)Ljava/lang/StringBuilder;", new StringBuilder("a "), null).toString());
        String format = "(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;";
        Object[] arguments = {Items.STICK, 3, "x", null};
        assertEquals("stick 3 x null", OneCall1201.ofStatic(version, "java/lang/String", "format", format, "%s %d %s %s", arguments));
        assertEquals(Items.STICK, arguments[0], "the mod's own array");
        assertEquals("STICK", OneCall1201.ofStatic(version, "java/lang/String", "format", "(Ljava/util/Locale;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;",
                java.util.Locale.ROOT, "%S", new Object[] {Items.STICK}));
        assertEquals("stick", OneCall1201.ofStatic(version, "java/util/Objects", "toString", "(Ljava/lang/Object;)Ljava/lang/String;", Items.STICK));
        assertEquals("none", OneCall1201.ofStatic(version, "java/util/Objects", "toString", "(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/String;", null, "none"));
        assertEquals("minecraft:stick", new StringBuilder().append(Items.STICK).toString(), "the control: the game's own text");
    }

    /** A mod's menu that hands a click on to the game's and returns what that returned. */
    private static OldChest1165 menu(String version) throws ReflectiveOperationException {
        return menu(version, "click");
    }

    /** {@code click}: the name of the method that hands the click on; {@code clicked} is an override of the game's own. */
    private static OldChest1165 menu(String version, String name) throws ReflectiveOperationException {
        String menu = "net/minecraft/world/inventory/AbstractContainerMenu";
        String clicked = "(IILnet/minecraft/world/inventory/ClickType;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/item/ItemStack;";
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC | ACC_SUPER;
        node.name = "testmod/Chest" + name + version.replace('.', '_');
        node.superName = "testentries/OldChest1165";
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(ALOAD, 0));
        init.instructions.add(new MethodInsnNode(INVOKESPECIAL, node.superName, "<init>", "()V", false));
        init.instructions.add(new InsnNode(RETURN));
        MethodNode click = new MethodNode(ACC_PUBLIC, name, clicked, null, null);
        click.instructions.add(new VarInsnNode(ALOAD, 0));
        click.instructions.add(new VarInsnNode(ALOAD, 0));
        click.instructions.add(new VarInsnNode(ILOAD, 1));
        click.instructions.add(new VarInsnNode(ILOAD, 2));
        click.instructions.add(new VarInsnNode(ALOAD, 3));
        click.instructions.add(new VarInsnNode(ALOAD, 4));
        click.instructions.add(new MethodInsnNode(INVOKESPECIAL, menu, "clicked", clicked, false));
        click.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, node.superName, "answer", "(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;", false));
        click.instructions.add(new InsnNode(ARETURN));
        init.maxLocals = init.maxStack = 1;
        click.maxLocals = click.maxStack = 6;
        node.methods.addAll(List.of(init, click));
        return (OldChest1165) OneCall1201.define(version, node).getConstructor().newInstance();
    }

    private static String click(OldChest1165 menu, int slot, int button, ClickType type) throws ReflectiveOperationException {
        Player player = AServerPlayer.source(SmallLevel.make());
        ItemStack out = (ItemStack) menu.getClass().getMethod("click", int.class, int.class, ClickType.class, Player.class).invoke(menu, slot, button, type, player);
        return out.isEmpty() ? "nothing" : out.getCount() + " " + ObjectText.of(out);
    }

    private static final class ObjectText {
        static String of(ItemStack stack) {
            return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        }
    }

    /** 1.16.5's {@code slotClick}: a plain click answered the slot's stack before it, a shift click what it moved, everything else nothing. */
    @ParameterizedTest
    @ValueSource(strings = {"1.14.4", "1.15.2", "1.16.5"})
    void aClickHandedOnAnswersTheOldStack(String version) throws ReflectiveOperationException {
        OldChest1165 menu = menu(version);
        menu.items.setItem(0, new ItemStack(Items.STICK, 5));
        assertEquals("5 stick", click(menu, 0, 1, ClickType.PICKUP));
        assertEquals(3, menu.getCarried().getCount(), "the click itself is done, once");
        assertEquals("2 stick", click(menu, 0, 0, ClickType.PICKUP));
        assertEquals("nothing", click(menu, 1, 0, ClickType.PICKUP));
        menu.items.setItem(0, new ItemStack(Items.APPLE, 7));
        menu.items.setItem(1, ItemStack.EMPTY);
        assertEquals("7 apple", click(menu, 0, 0, ClickType.QUICK_MOVE));
        assertEquals("nothing", click(menu, 0, 0, ClickType.QUICK_MOVE));
        ClickResult1165.quickMoved(new ItemStack(Items.STICK)); // outside of a click: nobody records it
        assertEquals("nothing", click(menu, 0, 0, ClickType.PICKUP));
    }

    /** A mod's call of a menu's click got what the menu's class returned, its own override first, whatever the click was. */
    @ParameterizedTest
    @ValueSource(strings = {"1.14.4", "1.15.2", "1.16.5"})
    void aModsClickGetsTheOverridesAnswer(String version) throws ReflectiveOperationException {
        Player player = AServerPlayer.source(SmallLevel.make());
        OldChest1165 menu = menu(version, "clicked"), other = menu(version, "clicked");
        menu.items.setItem(0, new ItemStack(Items.STICK, 5));
        assertEquals("5 stick", made(version, menu, 0, ClickType.PICKUP, player), "the override returns the game's answer");
        menu.own = new ItemStack(Items.APPLE, 3);
        assertEquals("3 apple", made(version, menu, 1, ClickType.THROW, player));
        menu.own = ItemStack.EMPTY;
        menu.items.setItem(0, new ItemStack(Items.STICK, 5));
        assertEquals("nothing", made(version, menu, 0, ClickType.PICKUP, player), "an override may keep its answer back");
        ClickResult1165.answered(new ItemStack(Items.APPLE), other); // nobody asked
        assertEquals("nothing", made(version, other, 0, ClickType.PICKUP, player));
        OldChest1165 plain = new OldChest1165();
        plain.items.setItem(0, new ItemStack(Items.STICK, 2));
        assertEquals("2 stick", made(version, plain, 0, ClickType.PICKUP, player), "a menu without an override");
    }

    private static String made(String version, OldChest1165 menu, int slot, ClickType type, Player player) {
        ItemStack out = (ItemStack) OneCall1201.virtual(version, "net/minecraft/world/inventory/AbstractContainerMenu", "clicked",
                "(IILnet/minecraft/world/inventory/ClickType;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/item/ItemStack;", menu, slot, 0, type, player);
        return out.isEmpty() ? "nothing" : out.getCount() + " " + ObjectText.of(out);
    }

    @Test
    void onlyAClickTheScreenHandledIsKeptFromTheListener() {
        Screen screen = new Screen(Component.empty()) {};
        assertTrue(ClientEvents1165.clickHandled(new ScreenEvent.MouseButtonPressed.Post(screen, 1, 2, 0, true)));
        assertFalse(ClientEvents1165.clickHandled(new ScreenEvent.MouseButtonPressed.Post(screen, 1, 2, 0, false)));
        assertFalse(ClientEvents1165.clickHandled(new ScreenEvent.MouseButtonPressed.Pre(screen, 1, 2, 0)));
        assertTrue(ClientEvents1165.clickHandled(new ScreenEvent.MouseButtonReleased.Post(screen, 1, 2, 0, true)));
        assertFalse(ClientEvents1165.clickHandled(new ScreenEvent.MouseButtonReleased.Post(screen, 1, 2, 0, false)));
        assertFalse(ClientEvents1165.clickHandled(null));
    }
}
