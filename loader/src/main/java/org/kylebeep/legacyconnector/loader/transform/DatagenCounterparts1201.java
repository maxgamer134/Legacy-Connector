package org.kylebeep.legacyconnector.loader.transform;

import java.util.List;
import java.util.function.Function;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Whether a use of one of the game's data generation classes still works in 1.21.1: a table row translates it, or the class has that very member. Run-time
 * code uses those classes too (a loot helper building the drops of every ore, a recipe builder filling a pack in memory), and such a use is no reason to take
 * the method's code away ({@link Datagen1201}).
 */
final class DatagenCounterparts1201 {
    private final Mc1201Tables tables;
    /** A class and the game classes above it, nearest first. */
    private final Function<String, List<String>> ancestors;

    DatagenCounterparts1201(Mc1201Tables tables, Function<String, List<String>> ancestors) {
        this.tables = tables;
        this.ancestors = ancestors;
    }

    boolean has(AbstractInsnNode in) {
        if (in instanceof MethodInsnNode call) return ofTheGame(call.owner) && method(call);
        if (in instanceof FieldInsnNode field) return ofTheGame(field.owner) && field(field);
        if (in instanceof TypeInsnNode type) {
            String name = type.desc.startsWith("[") ? org.objectweb.asm.Type.getType(type.desc).getElementType().getInternalName() : type.desc;
            return ofTheGame(name) && McMembers1201.get(name) != null;
        }
        return false;
    }

    private static boolean ofTheGame(String owner) {
        return owner.startsWith("net/minecraft/") || owner.startsWith("net/neoforged/");
    }

    private boolean method(MethodInsnNode call) {
        String key = call.name + call.desc;
        if (call.name.equals("<init>")) {
            if (tables.calls.containsKey(call.owner + "." + key)) return true;
            McMembers1201.Members m = McMembers1201.get(call.owner);
            return m != null && m.methods().contains(key);
        }
        boolean ofClass = call.getOpcode() == Opcodes.INVOKESTATIC;
        for (String owner : ancestors.apply(call.owner)) {
            if (tables.calls.containsKey(owner + "." + key) || !ofClass && tables.calls.containsKey(owner + "." + key + "@virtual")) return true;
            String now = tables.renamedMember(owner, call.name, call.desc) + call.desc;
            McMembers1201.Members m = McMembers1201.get(owner);
            if (m == null || !m.methods().contains(now)) continue;
            // one that belongs to an object now cannot be called on the class, nor the other way round
            Boolean isStatic = McMembers1201.isStatic(owner, now);
            return isStatic == null || isStatic == ofClass;
        }
        return false;
    }

    private boolean field(FieldInsnNode field) {
        boolean read = field.getOpcode() == Opcodes.GETSTATIC;
        for (String owner : ancestors.apply(field.owner)) {
            if (read && tables.fields.containsKey(owner + "." + field.name + ":" + field.desc)) return true;
            McMembers1201.Members m = McMembers1201.get(owner);
            if (m != null && m.fields().contains(tables.renamedMember(owner, field.name, ":" + field.desc) + ":" + field.desc)) return true;
        }
        return false;
    }
}
