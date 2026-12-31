package org.kylebeep.legacyconnector.loader.transform;

import java.util.HashSet;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * Up to 1.10.2 {@code InventoryPlayer.mainInventory} and {@code armorInventory} were the storage itself ({@code ItemStack[]}), and mods put stacks in
 * and took them out by assigning elements ({@code player.inventory.armorInventory[i] = stack}). The shims answer an array copied from the modern slots,
 * so such an assignment was lost: an item meant to be used up stayed, a figure dressed for a preview stayed bare.
 *
 * <p>Rule. An {@code aastore} into an array that comes (by data flow within the method, through locals too) from one of these reads becomes a call of
 * {@code mcc$storeSlot} on the class of the read, which writes the array and the inventory's slot; the read itself becomes its {@code mcc$live$} twin,
 * which remembers the inventory. Reads whose array is only looked at stay as they are. In the same way a 1.7.10 slot array that
 * {@code System.arraycopy} copies into or {@code Arrays.fill} fills becomes a call of {@code mcc$arraycopy} or {@code mcc$fill}. An array kept in a
 * field or passed to another method of the mod is not followed. Runs after {@link ShimLinker} and {@link ForwardMembers}, which turn the field reads into calls.</p>
 */
public final class SlotArrayWrites {
    private SlotArrayWrites() {}

    static final String INVENTORY_1710 = "legacyconnector/v1_7_10/net/minecraft/entity/player/InventoryPlayer";
    static final String REDIRECTS_1102 = "org/kylebeep/legacyconnector/v1_10_2/bridge/Redirects1102";
    static final String STORE = "mcc$storeSlot";
    static final String LIVE = "mcc$live$";
    static final String COPY = "mcc$arraycopy";
    static final String FILL = "mcc$fill";
    private static final String GETTER = "mcc$get$";

    /** Number of writes into slot arrays rewritten in the class. */
    public static int apply(ClassNode node) {
        int changed = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || !candidate(m)) continue;
            Frame<SourceValue>[] frames;
            try {
                frames = new Analyzer<>(new Origins()).analyze(node.name, m);
            } catch (AnalyzerException | RuntimeException e) {
                continue;
            }
            AbstractInsnNode[] insns = m.instructions.toArray();
            Set<MethodInsnNode> reads = new HashSet<>();
            for (int i = 0; i < insns.length; i++) {
                Frame<SourceValue> f = frames[i];
                if (f == null) continue;
                int below = arrayDepth(insns[i]);
                if (below == 0) continue;
                Set<AbstractInsnNode> sources = f.getStack(f.getStackSize() - below).insns;
                MethodInsnNode read = null;
                boolean only = !sources.isEmpty();
                for (AbstractInsnNode s : sources) {
                    // one kind of array only: a merge with another array would not have the type the call takes
                    if (slotRead(s) && (read == null || read.owner.equals(((MethodInsnNode) s).owner))) read = (MethodInsnNode) s;
                    else only = false;
                }
                if (!only) continue;
                String array = Type.getReturnType(read.desc).getDescriptor();
                if (insns[i] instanceof MethodInsnNode call) {
                    // only the 1.7.10 inventory has the bulk twins
                    if (!INVENTORY_1710.equals(read.owner)) continue;
                    m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, read.owner, call.name.equals("fill") ? FILL : COPY, call.desc, false));
                } else {
                    m.instructions.set(insns[i], new MethodInsnNode(Opcodes.INVOKESTATIC, read.owner, STORE, "(" + array + "I" + array.substring(1) + ")V", false));
                }
                for (AbstractInsnNode s : sources) reads.add((MethodInsnNode) s);
                changed++;
            }
            for (MethodInsnNode read : reads) read.name = LIVE + (read.name.startsWith(GETTER) ? read.name.substring(GETTER.length()) : read.name);
        }
        return changed;
    }

    private static boolean candidate(MethodNode m) {
        boolean read = false, store = false;
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            read |= slotRead(i);
            store |= arrayDepth(i) != 0;
        }
        return read && store;
    }

    /** How far below the top of the stack the array lies that {@code i} writes into, 0 when it writes into none. */
    private static int arrayDepth(AbstractInsnNode i) {
        if (i.getOpcode() == Opcodes.AASTORE) return 3;
        if (!(i instanceof MethodInsnNode c) || c.getOpcode() != Opcodes.INVOKESTATIC) return 0;
        if (c.owner.equals("java/lang/System") && c.name.equals("arraycopy")) return 3; // the destination
        if (!c.owner.equals("java/util/Arrays") || !c.name.equals("fill")) return 0;
        return switch (c.desc) {
            case "([Ljava/lang/Object;Ljava/lang/Object;)V" -> 2;
            case "([Ljava/lang/Object;IILjava/lang/Object;)V" -> 4;
            default -> 0;
        };
    }

    private static boolean slotRead(AbstractInsnNode i) {
        if (!(i instanceof MethodInsnNode c) || c.getOpcode() != Opcodes.INVOKESTATIC) return false;
        return switch (c.owner) {
            case INVENTORY_1710 -> c.name.equals("mcc$get$mainInventory") || c.name.equals("mcc$get$armorInventory");
            case REDIRECTS_1102 -> c.name.equals("mainInventory") || c.name.equals("armorInventory") || c.name.equals("offHandInventory")
                    || c.name.equals("handlerStacks") || c.name.equals("furnaceStacks");
            default -> false;
        };
    }

    /** {@link SourceInterpreter} that sees through locals, stack copies and casts to the instruction that made the value. */
    private static final class Origins extends SourceInterpreter {
        Origins() {
            super(Opcodes.ASM9);
        }

        @Override
        public SourceValue copyOperation(AbstractInsnNode insn, SourceValue value) {
            return value;
        }
    }
}
