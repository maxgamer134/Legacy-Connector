package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * A library that reads the files of every mod, each in a task of its own, and then collects them in one loop: {@code for (entry : tasks.entrySet())
 * map.accept(entry.getKey(), entry.getValue().join())}. One file it cannot read ends the loop and the reload, and none of the files of any mod are there.
 * In the old game all of them were written for that library. Here it runs beside its own successor, whose files lie in the same folders in a newer format
 * (the animated model library of 1.15.2 to 1.19.2 and its version for 1.20 and later), and no model of the older one was drawn.
 *
 * <p>The loop hands the task to {@code v1_20_1.migrate.JoinedFiles}, which leaves out a file that cannot be read and names it. Found by these
 * instructions, not by the library's name: the value of a map's entry, joined as a {@code CompletableFuture} and handed to a {@code BiConsumer} at once. A
 * loop that catches the failure itself, as the newer libraries do, stays as it is.</p>
 */
final class JoinedFiles1201 {
    static final String OWNER = "org/kylebeep/legacyconnector/v1_20_1/migrate/JoinedFiles";
    static final String DESC = "(Ljava/util/function/BiConsumer;Ljava/lang/Object;Ljava/util/concurrent/CompletableFuture;)V";
    private static final String FUTURE = "java/util/concurrent/CompletableFuture";

    private JoinedFiles1201() {}

    /** The number of loops changed. */
    static int apply(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (!calls(in, Opcodes.INVOKEVIRTUAL, FUTURE, "join", "()Ljava/lang/Object;")) continue;
                AbstractInsnNode cast = previous(in);
                AbstractInsnNode accept = next(in);
                if (!(cast instanceof TypeInsnNode t) || t.getOpcode() != Opcodes.CHECKCAST || !t.desc.equals(FUTURE)
                        || !calls(previous(cast), Opcodes.INVOKEINTERFACE, "java/util/Map$Entry", "getValue", "()Ljava/lang/Object;")
                        || !calls(accept, Opcodes.INVOKEINTERFACE, "java/util/function/BiConsumer", "accept", "(Ljava/lang/Object;Ljava/lang/Object;)V") || caught(m, in)) continue;
                m.instructions.set(accept, new MethodInsnNode(Opcodes.INVOKESTATIC, OWNER, "accept", DESC, false));
                m.instructions.remove(in);
                n++;
            }
        }
        return n;
    }

    /** Whether a failure at {@code in} is caught in the method itself. */
    private static boolean caught(MethodNode m, AbstractInsnNode in) {
        int at = m.instructions.indexOf(in);
        for (TryCatchBlockNode t : m.tryCatchBlocks) {
            if (t.type != null && m.instructions.indexOf(t.start) < at && at < m.instructions.indexOf(t.end)) return true;
        }
        return false;
    }

    private static boolean calls(AbstractInsnNode in, int opcode, String owner, String name, String desc) {
        return in instanceof MethodInsnNode c && c.getOpcode() == opcode && c.owner.equals(owner) && c.name.equals(name) && c.desc.equals(desc);
    }

    private static AbstractInsnNode previous(AbstractInsnNode in) {
        AbstractInsnNode p = in.getPrevious();
        while (p != null && p.getOpcode() < 0) p = p.getPrevious();
        return p;
    }

    private static AbstractInsnNode next(AbstractInsnNode in) {
        AbstractInsnNode p = in.getNext();
        while (p != null && p.getOpcode() < 0) p = p.getNext();
        return p;
    }
}
