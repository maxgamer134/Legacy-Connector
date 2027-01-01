package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** What an old mod writes or asks directly and 1.21.1 answers otherwise goes to the layer: the open menu and an entity by its id (1.16.5), the chat's place (1.19.2). */
class CursorPartAndChatRowsTest implements Opcodes {
    private static final String MENU = "Lnet/minecraft/world/inventory/AbstractContainerMenu;";
    private static final String ENTITY = "Lnet/minecraft/world/entity/Entity;";
    private static final String MISC = "org/kylebeep/legacyconnector/v1_16_5/migrate/Misc1165.";
    private static final String CHAT = "net/neoforged/neoforge/client/event/CustomizeGuiOverlayEvent$Chat";

    /** The calls and fields left of one use of a receiver with one argument (or none), by a mod of that version. */
    private static List<String> migrated(String source, String receiver, String arg, AbstractInsnNode use, String result) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = "test/Util";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "use", "(L" + receiver + ";" + arg + ")" + result, null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        if (!arg.isEmpty()) m.instructions.add(new VarInsnNode(Type.getType(arg).getOpcode(ILOAD), 1));
        m.instructions.add(use);
        m.instructions.add(new InsnNode(Type.getType(result).getOpcode(IRETURN)));
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource(source));
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof MethodInsnNode c) out.add(c.owner + "." + c.name + c.desc);
            if (i instanceof FieldInsnNode f) out.add(f.owner + "." + f.name);
        }
        return out;
    }

    @Test
    void theOpenMenuIsPutByTheLayer() {
        for (String player : List.of("net/minecraft/world/entity/player/Player", "net/minecraft/server/level/ServerPlayer")) {
            assertEquals(List.of(MISC + "putMenu(Lnet/minecraft/world/entity/player/Player;" + MENU + ")V"),
                    migrated("1.16.5", player, MENU, new FieldInsnNode(PUTFIELD, player, "containerMenu", MENU), "V"));
            assertEquals(List.of(player + ".containerMenu"), migrated("1.17.1", player, MENU, new FieldInsnNode(PUTFIELD, player, "containerMenu", MENU), "V"));
        }
    }

    @Test
    void anEntityIsSoughtWithItsParts() {
        for (String level : List.of("net/minecraft/world/level/Level", "net/minecraft/server/level/ServerLevel")) {
            assertEquals(List.of(MISC + "entityOrPart(Lnet/minecraft/world/level/Level;I)" + ENTITY),
                    migrated("1.16.5", level, "I", new MethodInsnNode(INVOKEVIRTUAL, level, "getEntity", "(I)" + ENTITY, false), ENTITY));
        }
    }

    @Test
    void theChatsPlaceIsThatOf1192() {
        String gui = "org/kylebeep/legacyconnector/v1_19_2/migrate/Gui1192.";
        assertEquals(List.of(gui + "chatPosY(L" + CHAT + ";)I"), migrated("1.19.2", CHAT, "", new MethodInsnNode(INVOKEVIRTUAL, CHAT, "getPosY", "()I", false), "I"));
        assertEquals(List.of(gui + "setChatPosY(L" + CHAT + ";I)V"), migrated("1.19.2", CHAT, "I", new MethodInsnNode(INVOKEVIRTUAL, CHAT, "setPosY", "(I)V", false), "V"));
        assertEquals(List.of(CHAT + ".getPosY()I"), migrated("1.20.1", CHAT, "", new MethodInsnNode(INVOKEVIRTUAL, CHAT, "getPosY", "()I", false), "I"));
    }
}
