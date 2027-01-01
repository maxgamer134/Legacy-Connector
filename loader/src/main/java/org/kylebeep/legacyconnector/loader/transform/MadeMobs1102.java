package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Up to 1.10.2 {@code new EntityHorse(world)} was a donkey as soon as it had a donkey's data, and so were the zombies, skeletons and guardians; 1.11 gave each
 * kind a class. In jars of those versions such a mob is marked, so that {@code copyDataFromOld} can tell it from one of a 1.12.2 mod, which stays a horse.
 */
final class MadeMobs1102 {
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_9_4/bridge/Redirects194";

    private MadeMobs1102() {}

    /** @return the number of mobs marked */
    static int apply(ClassNode node, Hierarchy h, LegacyVersion source) {
        if (source == null || !source.forwardTableIds().contains(LegacyVersion.V1_10_2.id())) return 0;
        Set<String> mobs = Set.of(h.relocate("net/minecraft/entity/passive/EntityHorse"), h.relocate("net/minecraft/entity/monster/EntityZombie"),
                h.relocate("net/minecraft/entity/monster/EntitySkeleton"), h.relocate("net/minecraft/entity/monster/EntityGuardian"));
        int count = 0;
        for (MethodNode m : node.methods) {
            var open = new ArrayDeque<TypeInsnNode>(); // made and not yet constructed; a constructor call without one is super(...)
            boolean marked = false;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && mobs.contains(t.desc)) {
                    open.push(t);
                } else if (insn instanceof MethodInsnNode call && call.name.equals("<init>") && !open.isEmpty() && open.peek().desc.equals(call.owner)) {
                    AbstractInsnNode next = open.pop().getNext();
                    if (next == null || next.getOpcode() != Opcodes.DUP) continue; // thrown away at once
                    var mark = new InsnList();
                    mark.add(new InsnNode(Opcodes.DUP));
                    mark.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "madeThen", "(Ljava/lang/Object;)V", false));
                    m.instructions.insert(call, mark);
                    marked = true;
                    count++;
                }
            }
            if (marked) m.maxStack++;
        }
        return count;
    }
}
