package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Calls that read or write data and have no counterpart of the same shape: each goes to one, and none is left to end in nothing. */
class DataCalls1201Test implements Opcodes {
    private static final String NBT = "Lnet/minecraft/nbt/CompoundTag;";

    /** The one call left of a mod's method that hands its arguments on. */
    private static MethodInsnNode translated(String superName, int opcode, String owner, String name, String desc) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "mod/Own";
        n.superName = superName;
        MethodNode m = new MethodNode(ACC_PUBLIC, "run", desc, null, null);
        int slot = 1;
        if (opcode != INVOKESTATIC) m.instructions.add(new VarInsnNode(ALOAD, 0));
        for (Type type : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(type.getOpcode(ILOAD), slot));
            slot += type.getSize();
        }
        m.instructions.add(new MethodInsnNode(opcode, owner, name, desc, false));
        m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(IRETURN)));
        m.maxStack = m.maxLocals = slot + 1;
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
        MethodInsnNode call = null;
        for (var in : m.instructions) if (in instanceof MethodInsnNode c) call = c;
        return call;
    }

    @Test
    void aValueOfAnyKindIsReadFromAPacket() {
        var call = translated("java/lang/Object", INVOKESTATIC, "net/minecraft/nbt/NbtIo", "readUnnamedTag",
                "(Ljava/io/DataInput;ILnet/minecraft/nbt/NbtAccounter;)Lnet/minecraft/nbt/Tag;");
        assertEquals("net/minecraft/nbt/NbtIo.readUnnamedTag(Ljava/io/DataInput;Lnet/minecraft/nbt/NbtAccounter;)Lnet/minecraft/nbt/Tag;",
                call.owner + "." + call.name + call.desc);
    }

    @Test
    void attachedDataIsReadAndWrittenByTheObjectItself() {
        for (String base : new String[] {"net/minecraft/world/entity/Entity", "net/minecraft/world/level/block/entity/BlockEntity"}) {
            assertEquals("legacyconnector/v1_20_1/Caps1201", translated(base, INVOKEVIRTUAL, "mod/Own", "serializeCaps", "()" + NBT).owner, base);
            assertEquals("legacyconnector/v1_20_1/Caps1201", translated(base, INVOKEVIRTUAL, "mod/Own", "deserializeCaps", "(" + NBT + ")V").owner, base);
        }
    }
}
