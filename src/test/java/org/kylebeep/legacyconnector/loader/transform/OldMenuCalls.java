package org.kylebeep.legacyconnector.loader.transform;

import java.util.function.Consumer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** What a 1.16.5 mod does with the listeners of a menu, after the loader's passes. Each takes the listener (the player itself too) and the menu. */
public final class OldMenuCalls implements Opcodes {
    private static final String LISTENER = PlayerListener1165Pass.LISTENER, MENU = "net/minecraft/world/inventory/AbstractContainerMenu",
            PLAYER = "net/minecraft/server/level/ServerPlayer", STACK = "net/minecraft/world/item/ItemStack";
    private static int made;

    private OldMenuCalls() {}

    /** {@code listener instanceof ServerPlayer ? (ServerPlayer) listener : null}. */
    public static Object player(Object listener) throws Throwable {
        return run(listener, null, m -> {
            var no = new org.objectweb.asm.Label();
            m.visitVarInsn(ALOAD, 0);
            m.visitTypeInsn(INSTANCEOF, PLAYER);
            m.visitJumpInsn(IFEQ, no);
            m.visitVarInsn(ALOAD, 0);
            m.visitTypeInsn(CHECKCAST, PLAYER);
            m.visitInsn(ARETURN);
            m.visitLabel(no);
        });
    }

    /** {@code menu.addSlotListener(listener)}. */
    public static void add(Object listener, AbstractContainerMenu menu) throws Throwable {
        run(listener, menu, m -> {
            m.visitVarInsn(ALOAD, 1);
            m.visitVarInsn(ALOAD, 0);
            m.visitMethodInsn(INVOKEVIRTUAL, MENU, "addSlotListener", "(L" + LISTENER + ";)V", false);
        });
    }

    /** {@code listener.setContainerData(menu, 3, 70)}. */
    public static void number(Object listener, AbstractContainerMenu menu) throws Throwable {
        run(listener, menu, m -> {
            m.visitVarInsn(ALOAD, 0);
            m.visitVarInsn(ALOAD, 1);
            m.visitInsn(ICONST_3);
            m.visitIntInsn(BIPUSH, 70);
            m.visitMethodInsn(INVOKEINTERFACE, LISTENER, "setContainerData", "(L" + MENU + ";II)V", true);
        });
    }

    /** {@code listener.slotChanged(menu, slot, ItemStack.EMPTY)}. */
    public static void slot(Object listener, AbstractContainerMenu menu, int slot) throws Throwable {
        run(listener, menu, m -> {
            m.visitVarInsn(ALOAD, 0);
            m.visitVarInsn(ALOAD, 1);
            m.visitIntInsn(BIPUSH, slot);
            m.visitFieldInsn(GETSTATIC, STACK, "EMPTY", "L" + STACK + ";");
            m.visitMethodInsn(INVOKEINTERFACE, LISTENER, "slotChanged", "(L" + MENU + ";IL" + STACK + ";)V", true);
        });
    }

    private static Object run(Object listener, AbstractContainerMenu menu, Consumer<MethodNode> body) throws Throwable {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = "testmod/Menus" + ++made;
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(Ljava/lang/Object;L" + MENU + ";)Ljava/lang/Object;", null, null);
        body.accept(m);
        m.visitInsn(ACONST_NULL);
        m.visitInsn(ARETURN);
        m.visitMaxs(6, 2);
        node.methods.add(m);
        // the menu's class is one that knows listeners, whatever this method says
        node.methods.add(new MethodNode(ACC_PUBLIC | ACC_ABSTRACT, "addSlotListener", "(L" + LISTENER + ";)V", null, null));
        node.access |= ACC_ABSTRACT;
        PlayerListener1165Pass.apply(node);
        for (var r : OneCall1201.define("1.16.5", node).getDeclaredMethods()) {
            if (!r.getName().equals("run")) continue;
            try {
                return r.invoke(null, listener, menu);
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw e.getCause();
            }
        }
        throw new AssertionError("no run");
    }
}
