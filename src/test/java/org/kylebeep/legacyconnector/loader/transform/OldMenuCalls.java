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

    /** What the two classes of {@link #menu} heard. */
    public static final java.util.List<String> HEARD = new java.util.ArrayList<>();

    public static void heard(String what) {
        HEARD.add(what);
    }

    /** A mod's menu of two classes, Upper below Lower; each says what it hears in {@code addSlotListener} and {@code removeSlotListener} and calls super. */
    public static AbstractContainerMenu menu() throws Exception {
        ClassNode lower = menuClass("testmod/Lower", MENU), upper = menuClass("testmod/Upper", "testmod/Lower");
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(lower).add(upper);
        var classes = new java.util.HashMap<String, byte[]>();
        for (ClassNode node : new ClassNode[] { lower, upper }) {
            PlayerListener1165Pass.apply(node);
            Mc1201Migration.apply(node, h, Mc1201Tables.forSource("1.16.5"));
            var w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_FRAMES | org.objectweb.asm.ClassWriter.COMPUTE_MAXS) {
                @Override
                protected String getCommonSuperClass(String a, String b) {
                    return "java/lang/Object";
                }
            };
            node.accept(w);
            classes.put(node.name.replace('/', '.'), w.toByteArray());
        }
        var loader = new ClassLoader(OldMenuCalls.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] b = classes.get(name);
                if (b == null) throw new ClassNotFoundException(name);
                return defineClass(name, b, 0, b.length);
            }
        };
        return (AbstractContainerMenu) loader.loadClass("testmod.Upper").getConstructor().newInstance();
    }

    private static ClassNode menuClass(String name, String above) {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC | ACC_SUPER;
        node.name = name;
        node.superName = above;
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(ALOAD, 0);
        if (above.equals(MENU)) {
            init.visitInsn(ACONST_NULL);
            init.visitIntInsn(BIPUSH, 9);
            init.visitMethodInsn(INVOKESPECIAL, MENU, "<init>", "(Lnet/minecraft/world/inventory/MenuType;I)V", false);
            MethodNode valid = new MethodNode(ACC_PUBLIC, "stillValid", "(Lnet/minecraft/world/entity/player/Player;)Z", null, null);
            valid.visitInsn(ICONST_1);
            valid.visitInsn(IRETURN);
            node.methods.add(valid);
            MethodNode move = new MethodNode(ACC_PUBLIC, "quickMoveStack", "(Lnet/minecraft/world/entity/player/Player;I)L" + STACK + ";", null, null);
            move.visitFieldInsn(GETSTATIC, STACK, "EMPTY", "L" + STACK + ";");
            move.visitInsn(ARETURN);
            node.methods.add(move);
        } else {
            init.visitMethodInsn(INVOKESPECIAL, above, "<init>", "()V", false);
        }
        init.visitInsn(RETURN);
        node.methods.add(init);
        for (String method : new String[] { "addSlotListener", "removeSlotListener" }) {
            MethodNode m = new MethodNode(ACC_PUBLIC, method, "(L" + LISTENER + ";)V", null, null);
            m.visitLdcInsn(name.substring(name.indexOf('/') + 1) + "." + method.substring(0, method.indexOf('S')));
            m.visitMethodInsn(INVOKESTATIC, "org/kylebeep/legacyconnector/loader/transform/OldMenuCalls", "heard", "(Ljava/lang/String;)V", false);
            m.visitVarInsn(ALOAD, 0);
            m.visitVarInsn(ALOAD, 1);
            m.visitMethodInsn(INVOKESPECIAL, above, method, "(L" + LISTENER + ";)V", false);
            m.visitInsn(RETURN);
            m.visitMaxs(2, 2);
            node.methods.add(m);
        }
        return node;
    }

    /** {@code menu.removeSlotListener(listener)}. */
    public static void remove(Object listener, AbstractContainerMenu menu) throws Throwable {
        run(listener, menu, m -> {
            m.visitVarInsn(ALOAD, 1);
            m.visitVarInsn(ALOAD, 0);
            m.visitMethodInsn(INVOKEVIRTUAL, MENU, "removeSlotListener", "(L" + LISTENER + ";)V", false);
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
