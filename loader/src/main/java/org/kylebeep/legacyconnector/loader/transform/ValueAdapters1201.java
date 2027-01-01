package org.kylebeep.legacyconnector.loader.transform;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * Values whose 1.20.1 type implemented an interface its 1.21.1 type no longer does, wherever they reach a slot of that interface:
 * <ul>
 * <li>Forge's {@code Holder} was a {@code Supplier} ({@code get()} answered {@code value()}): {@code SoundEvents.UI_BUTTON_CLICK} (a
 * {@code Holder.Reference}) stored in a {@code Supplier<SoundEvent>} field, passed to a method taking one, returned as one;</li>
 * <li>{@code FriendlyByteBuf.Reader} extended {@code Function<FriendlyByteBuf, T>} and {@code Writer} extended {@code BiConsumer<FriendlyByteBuf, T>};
 * the translator names them {@code StreamDecoder} and {@code StreamEncoder}, which extend neither: a network layer that keeps a message's reader in a
 * {@code Function} field and calls {@code apply} on it;</li>
 * <li>a text was an {@code Iterable} of its parts until 1.15.2;</li>
 * <li>a command's {@code ItemInput} was a {@code Predicate<ItemStack>}: a stream of stacks filtered by it;</li>
 * <li>Forge's {@code PortalForcer} implemented its {@code ITeleporter}: a level's portal forcer returned where a teleporter is expected.</li>
 * </ul>
 * The verifier lets an interface-typed slot take any object, so the class loads; the later interface call then throws IncompatibleClassChangeError.
 * Where such a value goes straight from what produced it (a field read, a call, a lambda, a cast, a parameter or a local of that declared type) into a
 * slot of the old interface (an argument, a field, the method's result), it is converted right after it is produced by the row's helper: an object that
 * already is one stays itself, anything else is adapted. A value copied on the way ({@code dup}) is left alone, so another use of the same value keeps
 * its type. The stack type between the two changes, so the class's frames are computed again (counted as a migration).
 */
final class ValueAdapters1201 {
    private ValueAdapters1201() {}

    /** A 1.21.1 type, the 1.20.1 interface it was, and the helper that turns one into the other ({@code (Ljava/lang/Object;)L<interface>;}). */
    record Row(String type, String iface, String helperOwner, String helperName) {
        String slot() {
            return "L" + iface + ";";
        }

        String helperDesc() {
            return "(Ljava/lang/Object;)" + slot();
        }
    }

    private static final String HOLDER_COMPAT = "org/kylebeep/legacyconnector/v1_20_1/migrate/HolderCompat";
    private static final String MISC = "org/kylebeep/legacyconnector/v1_20_1/migrate/MiscCompat";

    static final List<Row> ROWS = List.of(
            new Row("net/minecraft/commands/arguments/item/ItemInput", "java/util/function/Predicate", "org/kylebeep/legacyconnector/v1_20_1/migrate/Round13Compat", "itemInputPredicate"),
            new Row("net/minecraft/network/chat/Component", "java/lang/Iterable", "org/kylebeep/legacyconnector/v1_15_2/migrate/Text1152", "iterable"),
            new Row("net/minecraft/core/Holder", "java/util/function/Supplier", HOLDER_COMPAT, "supplier"),
            new Row("net/minecraft/core/Holder$Reference", "java/util/function/Supplier", HOLDER_COMPAT, "supplier"),
            new Row("net/minecraft/core/Holder$Direct", "java/util/function/Supplier", HOLDER_COMPAT, "supplier"),
            new Row("net/minecraft/network/codec/StreamDecoder", "java/util/function/Function", MISC, "readerAsFunction"),
            new Row("net/minecraft/network/codec/StreamEncoder", "java/util/function/BiConsumer", MISC, "writerAsBiConsumer"),
            new Row("net/minecraft/world/level/portal/PortalForcer", "legacyconnector/v1_20_1/net/minecraftforge/common/util/ITeleporter", MISC, "teleporterOf"));

    /** Converts the qualifying values of every method of {@code node}; returns how many. */
    static int apply(ClassNode node) {
        int changed = 0;
        for (MethodNode m : node.methods) changed += apply(node.name, m);
        return changed;
    }

    static int apply(String owner, MethodNode m) {
        if (m.instructions == null || m.instructions.size() == 0) return 0;
        if (!mentionsType(m) || !mentionsSlot(m)) return 0;
        Frame<SourceValue>[] frames;
        try {
            frames = new Analyzer<>(new SourceInterpreter()).analyze(owner, m);
        } catch (AnalyzerException | RuntimeException e) {
            return 0;
        }
        String result = Type.getReturnType(m.desc).getDescriptor();
        Map<AbstractInsnNode, Row> marked = new LinkedHashMap<>();
        AbstractInsnNode[] insns = m.instructions.toArray();
        for (int k = 0; k < insns.length; k++) {
            Frame<SourceValue> f = frames[k];
            if (f == null) continue;
            AbstractInsnNode i = insns[k];
            int top = f.getStackSize();
            if (i instanceof MethodInsnNode call) {
                Type[] args = Type.getArgumentTypes(call.desc);
                for (int a = 0; a < args.length; a++) mark(m, f.getStack(top - args.length + a), args[a].getDescriptor(), marked);
            } else if (i instanceof FieldInsnNode put && (put.getOpcode() == Opcodes.PUTFIELD || put.getOpcode() == Opcodes.PUTSTATIC)) {
                mark(m, f.getStack(top - 1), put.desc, marked);
            } else if (i.getOpcode() == Opcodes.ARETURN) {
                mark(m, f.getStack(top - 1), result, marked);
            }
        }
        for (Map.Entry<AbstractInsnNode, Row> e : marked.entrySet()) {
            Row r = e.getValue();
            m.instructions.insert(e.getKey(), new MethodInsnNode(Opcodes.INVOKESTATIC, r.helperOwner(), r.helperName(), r.helperDesc(), false));
        }
        return marked.size();
    }

    /** One of the rows' types appears in the method: its descriptor, its locals, or what an instruction produces. */
    private static boolean mentionsType(MethodNode m) {
        StringBuilder seen = new StringBuilder(m.desc);
        if (m.localVariables != null) for (LocalVariableNode lv : m.localVariables) seen.append(lv.desc);
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof FieldInsnNode f) seen.append(f.desc);
            else if (i instanceof MethodInsnNode c) seen.append(c.desc);
            else if (i instanceof InvokeDynamicInsnNode d) seen.append(d.desc);
            else if (i instanceof TypeInsnNode t) seen.append('L').append(t.desc).append(';');
        }
        String all = seen.toString();
        for (Row r : ROWS) if (all.contains("L" + r.type() + ";")) return true;
        return false;
    }

    /** Some slot of the method (an argument, a field written, the result) has one of the rows' interface types. */
    private static boolean mentionsSlot(MethodNode m) {
        for (Row r : ROWS) {
            String slot = r.slot();
            if (Type.getReturnType(m.desc).getDescriptor().equals(slot)) return true;
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof MethodInsnNode c && c.desc.indexOf(slot) >= 0 && c.desc.indexOf(slot) < c.desc.indexOf(')')) return true;
                if (i instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.PUTFIELD || f.getOpcode() == Opcodes.PUTSTATIC) && f.desc.equals(slot)) return true;
            }
        }
        return false;
    }

    /** The value reaching a slot of type {@code slot}: every source of it produces one row's type for that slot's interface, and they are marked. */
    private static void mark(MethodNode m, SourceValue value, String slot, Map<AbstractInsnNode, Row> marked) {
        if (value == null || value.insns.isEmpty()) return;
        Row row = null;
        for (AbstractInsnNode v : value.insns) {
            Row r = rowFor(m, v, slot);
            if (r == null) return;
            row = r;
        }
        for (AbstractInsnNode v : value.insns) marked.putIfAbsent(v, rowFor(m, v, slot));
    }

    private static Row rowFor(MethodNode m, AbstractInsnNode producer, String slot) {
        String type = producedType(m, producer);
        if (type == null) return null;
        for (Row r : ROWS) if (r.type().equals(type) && r.slot().equals(slot)) return r;
        return null;
    }

    /** The declared type (internal name) of the value an instruction produces, or null when it is not known or not an object. */
    static String producedType(MethodNode m, AbstractInsnNode i) {
        String desc = null;
        if (i instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.GETSTATIC || f.getOpcode() == Opcodes.GETFIELD)) desc = f.desc;
        else if (i instanceof MethodInsnNode c) desc = Type.getReturnType(c.desc).getDescriptor();
        else if (i instanceof InvokeDynamicInsnNode d) desc = Type.getReturnType(d.desc).getDescriptor();
        else if (i instanceof TypeInsnNode t && t.getOpcode() == Opcodes.CHECKCAST) desc = Type.getObjectType(t.desc).getDescriptor();
        else if (i instanceof VarInsnNode v && v.getOpcode() == Opcodes.ALOAD) desc = localType(m, v);
        if (desc == null || !desc.startsWith("L") || !desc.endsWith(";")) return null;
        return desc.substring(1, desc.length() - 1);
    }

    /** A parameter never written in the method: its declared type; otherwise the local variable table's entry covering the load, if there is one. */
    private static String localType(MethodNode m, VarInsnNode load) {
        int slot = 0;
        boolean isStatic = (m.access & Opcodes.ACC_STATIC) != 0;
        if (!isStatic) slot = 1;
        if (!isStatic && load.var == 0) return null; // this
        for (Type a : Type.getArgumentTypes(m.desc)) {
            if (slot == load.var) return writes(m, load.var) ? fromTable(m, load) : a.getDescriptor();
            slot += a.getSize();
        }
        return fromTable(m, load);
    }

    private static boolean writes(MethodNode m, int var) {
        for (AbstractInsnNode i : m.instructions) if (i instanceof VarInsnNode v && v.getOpcode() == Opcodes.ASTORE && v.var == var) return true;
        return false;
    }

    private static String fromTable(MethodNode m, VarInsnNode load) {
        if (m.localVariables == null) return null;
        int at = m.instructions.indexOf(load);
        String found = null;
        for (LocalVariableNode lv : m.localVariables) {
            if (lv.index != load.var) continue;
            int start = m.instructions.indexOf(lv.start), end = m.instructions.indexOf(lv.end);
            if (at >= start && at < end) {
                if (found != null && !found.equals(lv.desc)) return null;
                found = lv.desc;
            }
        }
        return found;
    }
}
