package org.kylebeep.legacyconnector.loader.transform;

import java.util.LinkedHashSet;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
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
 * Up to 1.17.1: a registry used as a codec. {@code Registry} implemented {@code Codec} (by name) from 1.16 to 1.17.1, so a mod could hold
 * one where a codec goes with no cast: {@code Codec<Block> BLOCK = Registry.BLOCK;}, a registry passed as a {@code Codec} argument or returned from a
 * method typed {@code Codec}. 1.18 dropped the interface ({@code byNameCodec()} gives the codec), so the first codec call on such a value threw
 * {@code IncompatibleClassChangeError} ("does not implement the requested interface Codec") in the mod's static initializer. Where a value whose
 * every source is a registry (a field, a call's result, a cast, or a local only ever stored from those) reaches a slot typed {@code Codec},
 * {@code Encoder} or {@code Decoder} (a field write, an argument, a codec call's receiver, a return), {@code RegistryCodecs1165.codec} turns it into
 * that codec right after it is pushed. Calls on the registry itself keep their mc-calls rows ({@code registry.fieldOf(name)}...). Names are the
 * host's (the field rows apply after this pass).
 */
final class RegistryCodec1165Pass {
    static final String HELPER = "org/kylebeep/legacyconnector/v1_16_5/migrate/RegistryCodecs1165";
    static final String HELPER_DESC = "(Lnet/minecraft/core/Registry;)Lcom/mojang/serialization/Codec;";

    /** The registry classes a 1.16 jar names, by their host names (each implemented Codec in 1.16). */
    static final Set<String> REGISTRIES = Set.of("net/minecraft/core/Registry", "net/minecraft/core/DefaultedRegistry", "net/minecraft/core/WritableRegistry",
            "net/minecraft/core/MappedRegistry", "net/minecraft/core/DefaultedMappedRegistry");

    /** The interfaces 1.16's Registry gave its values through Codec. */
    static final Set<String> CODECS = Set.of("com/mojang/serialization/Codec", "com/mojang/serialization/Encoder", "com/mojang/serialization/Decoder");

    private RegistryCodec1165Pass() {}

    /** The versions whose {@code Registry} was a {@code Codec}. */
    static boolean appliesTo(String source) {
        return ForwardStage.chainFrom(source).contains(ForwardStage.A2_1171);
    }

    private static boolean registry(Type t) {
        return t.getSort() == Type.OBJECT && REGISTRIES.contains(t.getInternalName());
    }

    private static boolean codec(Type t) {
        return t.getSort() == Type.OBJECT && CODECS.contains(t.getInternalName());
    }

    /** Whether {@code in} pushes a value whose static type is a registry. */
    static boolean pushesRegistry(AbstractInsnNode in) {
        if (in instanceof FieldInsnNode f) return (f.getOpcode() == Opcodes.GETSTATIC || f.getOpcode() == Opcodes.GETFIELD) && registry(Type.getType(f.desc));
        if (in instanceof MethodInsnNode mi) return registry(Type.getReturnType(mi.desc));
        if (in instanceof TypeInsnNode t) return t.getOpcode() == Opcodes.CHECKCAST && REGISTRIES.contains(t.desc);
        return false;
    }

    static int apply(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            boolean pushes = false;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null && !pushes; in = in.getNext()) pushes = pushesRegistry(in);
            if (!pushes) continue;
            Frame<SourceValue>[] frames;
            try {
                frames = new Analyzer<>(new SourceInterpreter()).analyze(node.name, m);
            } catch (AnalyzerException | RuntimeException e) {
                continue;
            }
            AbstractInsnNode[] insns = m.instructions.toArray();
            Set<AbstractInsnNode> convertAfter = new LinkedHashSet<>();
            boolean returnsCodec = codec(Type.getReturnType(m.desc));
            for (int i = 0; i < insns.length; i++) {
                Frame<SourceValue> f = frames[i];
                if (f == null) continue;
                AbstractInsnNode in = insns[i];
                int top = f.getStackSize() - 1;
                if (in instanceof FieldInsnNode fi && (fi.getOpcode() == Opcodes.PUTSTATIC || fi.getOpcode() == Opcodes.PUTFIELD)) {
                    if (codec(Type.getType(fi.desc))) mark(f.getStack(top), m, frames, convertAfter);
                } else if (in.getOpcode() == Opcodes.ARETURN) {
                    if (returnsCodec) mark(f.getStack(top), m, frames, convertAfter);
                } else if (in instanceof MethodInsnNode mi) {
                    Type[] args = Type.getArgumentTypes(mi.desc);
                    for (int a = 0; a < args.length; a++) {
                        if (codec(args[a])) mark(f.getStack(top - (args.length - 1 - a)), m, frames, convertAfter);
                    }
                    if (mi.getOpcode() != Opcodes.INVOKESTATIC && CODECS.contains(mi.owner)) mark(f.getStack(top - args.length), m, frames, convertAfter);
                }
            }
            for (AbstractInsnNode at : convertAfter) {
                m.instructions.insert(at, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "codec", HELPER_DESC, false));
                n++;
            }
        }
        return n;
    }

    /** Marks where to convert {@code v}, when every source of it is a registry: after each pushing instruction, or after each load of a registry local. */
    private static void mark(SourceValue v, MethodNode m, Frame<SourceValue>[] frames, Set<AbstractInsnNode> convertAfter) {
        if (v == null || v.insns.isEmpty()) return;
        Set<AbstractInsnNode> found = new LinkedHashSet<>();
        for (AbstractInsnNode src : v.insns) {
            if (pushesRegistry(src)) {
                // the value also goes elsewhere as a registry (a DUP): leave it, a cast would break that use
                AbstractInsnNode next = src.getNext();
                while (next != null && next.getOpcode() < 0) next = next.getNext();
                if (next != null && (next.getOpcode() == Opcodes.DUP || next.getOpcode() == Opcodes.DUP_X1 || next.getOpcode() == Opcodes.DUP_X2)) return;
                found.add(src);
            } else if (src instanceof VarInsnNode load && load.getOpcode() == Opcodes.ALOAD && localHoldsRegistry(load, m, frames)) {
                found.add(src);
            } else {
                return;
            }
        }
        convertAfter.addAll(found);
    }

    /** Whether every store into the local {@code load} reads was of a registry value (a parameter, never stored here, does not count). */
    private static boolean localHoldsRegistry(VarInsnNode load, MethodNode m, Frame<SourceValue>[] frames) {
        Frame<SourceValue> f = frames[m.instructions.indexOf(load)];
        if (f == null || load.var >= f.getLocals()) return false;
        SourceValue local = f.getLocal(load.var);
        if (local.insns.isEmpty()) return false;
        for (AbstractInsnNode store : local.insns) {
            if (!(store instanceof VarInsnNode s) || s.getOpcode() != Opcodes.ASTORE) return false;
            Frame<SourceValue> sf = frames[m.instructions.indexOf(store)];
            if (sf == null) return false;
            SourceValue stored = sf.getStack(sf.getStackSize() - 1);
            if (stored.insns.isEmpty() || !stored.insns.stream().allMatch(RegistryCodec1165Pass::pushesRegistry)) return false;
        }
        return true;
    }
}
