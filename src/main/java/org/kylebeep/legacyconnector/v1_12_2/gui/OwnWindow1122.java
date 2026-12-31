package org.kylebeep.legacyconnector.v1_12_2.gui;

import java.io.InputStream;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.world.IInteractionObject;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * An inventory whose {@code createContainer} gives a container of the mod's own: {@code displayGUIChest} and {@code displayGui} made that one the open
 * container, and only the screen came from the GUI id. The game's containers keep the modern windows.
 */
public final class OwnWindow1122 {
    /** Stands where a mod id stands in the menu's opening data. */
    public static final String ID = "minecraft:own_container";

    private static final String LAYER = "legacyconnector/";

    private OwnWindow1122() {}

    /** Per class: whether its {@code createContainer} makes a container of a mod's class. Making one to look at would open the inventory twice. */
    private static final ClassValue<Boolean> OWN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
                int found = read(c);
                if (found != 0) return found > 1;
            }
            return false;
        }
    };

    public static boolean makes(Object inventory) {
        return inventory instanceof IInteractionObject && OWN.get(inventory.getClass());
    }

    /** 0: the class has no {@code createContainer}, 1: it makes the game's, 2: a mod's. */
    private static int read(Class<?> owner) {
        int[] found = {0};
        ClassLoader loader = owner.getClassLoader();
        String resource = owner.getName().replace('.', '/') + ".class";
        try (InputStream in = loader != null ? loader.getResourceAsStream(resource) : ClassLoader.getSystemResourceAsStream(resource)) {
            if (in == null) return 0;
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    if (!name.equals("createContainer") || Type.getArgumentTypes(desc).length != 2
                            || (access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) return null;
                    found[0] = Math.max(found[0], 1);
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitTypeInsn(int opcode, String type) {
                            if (opcode == Opcodes.NEW && container(type, loader)) found[0] = 2;
                        }

                        @Override
                        public void visitMethodInsn(int opcode, String in, String called, String with, boolean itf) {
                            // a helper of the mod that gives a container: only its result says whose
                            Type result = Type.getReturnType(with);
                            if (in.startsWith(LAYER) || result.getSort() != Type.OBJECT) return;
                            if (result.getClassName().equals(Container.class.getName()) || container(result.getInternalName(), loader)) found[0] = 2;
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (java.io.IOException | RuntimeException e) {
            return 0;
        }
        return found[0];
    }

    /** Whether the named class is a mod's container. */
    private static boolean container(String type, ClassLoader loader) {
        if (type.startsWith("[") || type.startsWith("java/") || type.startsWith(LAYER)) return false;
        try {
            return Container.class.isAssignableFrom(Class.forName(type.replace('/', '.'), false, loader));
        } catch (ClassNotFoundException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** The window's menu: the container the inventory makes for this player. */
    static MenuProvider provider(EntityPlayer legacy, IInteractionObject object, Component title) {
        return new SimpleMenuProvider((windowId, inv, p) -> new LegacyMenu1122(GuiBridge1122.menuType(), windowId, inv,
                object.createContainer(EntityPlayer.mcc$get$inventory(legacy), legacy), null), title);
    }

    /** Opens it; false when the inventory's container is the game's, which has its modern window. */
    public static boolean open(ServerPlayer player, EntityPlayer legacy, IInventory inventory, String gui, Component title) {
        if (GuiBridge1122.menuType() == null || !makes(inventory)) return false;
        int slots = inventory.getSizeInventory();
        player.openMenu(provider(legacy, (IInteractionObject) inventory, title), buf -> {
            buf.writeUtf(ID);
            buf.writeVarInt(slots);
            buf.writeInt(0);
            buf.writeInt(0);
            buf.writeInt(0);
            buf.writeUtf(gui);
            ComponentSerialization.STREAM_CODEC.encode(buf, title);
        });
        return true;
    }
}
