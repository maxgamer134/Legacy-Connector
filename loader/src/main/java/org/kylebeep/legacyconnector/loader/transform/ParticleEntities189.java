package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

/**
 * In 1.8.9 a particle ({@code EntityFX}) was an {@code Entity}; since 1.9 it is not. A 1.8.9 mod that hands a particle to a method taking an entity
 * ({@code new BlockPos(this)} in a particle, a helper of its own that sets an entity's motion) gave the JVM a class it refuses to load
 * (VerifyError: Bad type on operand stack), and with it everything that uses the class.
 *
 * <p>Such an argument becomes an entity that stands for the particle during the call ({@code ParticleEntity189.of}); what the callee changed of it goes
 * back to the particle behind the call ({@code back}).
 */
public final class ParticleEntities189 {
    private ParticleEntities189() {}

    static final String HELPER = "org/kylebeep/legacyconnector/v1_8_9/bridge/ParticleEntity189";

    /** @return the number of calls changed */
    public static int apply(ClassNode node, Hierarchy h, LegacyVersion source) {
        if (source != LegacyVersion.V1_8_9) return 0;
        String entity = "L" + h.relocate("net/minecraft/entity/Entity") + ";";
        Types types = new Types(h, h.relocate("net/minecraft/client/particle/Particle"));
        int count = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0 || !takesEntity(m, entity)) continue;
            Frame<BasicValue>[] frames;
            try {
                frames = new Analyzer<>(types).analyze(node.name, m);
            } catch (AnalyzerException | RuntimeException e) {
                continue; // the offline bytecode check reports what is wrong with it
            }
            record Site(MethodInsnNode call, List<Integer> particles) {}
            List<Site> sites = new ArrayList<>();
            AbstractInsnNode[] code = m.instructions.toArray();
            for (int i = 0; i < code.length; i++) {
                if (!(code[i] instanceof MethodInsnNode call) || frames[i] == null || !call.desc.contains(entity)) continue;
                Type[] args = Type.getArgumentTypes(call.desc);
                int first = frames[i].getStackSize() - args.length;
                List<Integer> particles = new ArrayList<>();
                for (int a = 0; a < args.length; a++) {
                    if (args[a].getDescriptor().equals(entity) && types.isParticle(frames[i].getStack(first + a).getType())) particles.add(a);
                }
                if (!particles.isEmpty()) sites.add(new Site(call, particles));
            }
            if (sites.isEmpty()) continue;
            SpillSlots spill = new SpillSlots(m);
            for (Site site : sites) {
                spill.next();
                convert(m, site.call(), site.particles(), entity, types.particle);
                count++;
            }
            spill.close();
        }
        return count;
    }

    private static boolean takesEntity(MethodNode m, String entity) {
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (in instanceof MethodInsnNode call && call.desc.indexOf(entity) > 0 && call.desc.indexOf(entity) < call.desc.indexOf(')')) return true;
        }
        return false;
    }

    private static void convert(MethodNode m, MethodInsnNode call, List<Integer> particles, String entity, String particle) {
        Type[] args = Type.getArgumentTypes(call.desc);
        int[] slots = new int[args.length];
        int slot = m.maxLocals, pushed = 0;
        for (int i = 0; i < args.length; i++) {
            slots[i] = slot;
            slot += args[i].getSize();
        }
        InsnList before = new InsnList(), after = new InsnList();
        for (int i = args.length - 1; i >= 0; i--) {
            if (particles.contains(i)) before.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "of", "(L" + particle + ";)" + entity, false));
            before.add(new VarInsnNode(args[i].getOpcode(Opcodes.ISTORE), slots[i]));
        }
        for (int i = 0; i < args.length; i++) {
            before.add(new VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), slots[i]));
            pushed += args[i].getSize();
            if (particles.contains(i)) {
                after.add(new VarInsnNode(Opcodes.ALOAD, slots[i]));
                after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "back", "(" + entity + ")V", false));
            }
        }
        m.maxLocals = slot;
        m.maxStack += pushed + 1;
        m.instructions.insertBefore(call, before);
        m.instructions.insert(call, after);
    }

    /** Follows the types of references, as far as telling a particle from anything else needs it. */
    private static final class Types extends BasicInterpreter {
        private final Hierarchy hierarchy;
        final String particle;
        private final Map<String, Boolean> known = new HashMap<>();

        Types(Hierarchy hierarchy, String particle) {
            super(Opcodes.ASM9);
            this.hierarchy = hierarchy;
            this.particle = particle;
        }

        boolean isParticle(Type type) {
            return type != null && type.getSort() == Type.OBJECT && known.computeIfAbsent(type.getInternalName(), n -> !n.equals("null") && hierarchy.isSubclassOf(n, particle));
        }

        @Override
        public BasicValue newValue(Type type) {
            return type != null && (type.getSort() == Type.OBJECT || type.getSort() == Type.ARRAY) ? new BasicValue(type) : super.newValue(type);
        }

        @Override
        public BasicValue binaryOperation(AbstractInsnNode insn, BasicValue a, BasicValue b) throws AnalyzerException {
            if (insn.getOpcode() == Opcodes.AALOAD) {
                Type t = a.getType();
                return t != null && t.getSort() == Type.ARRAY ? newValue(Type.getType(t.getDescriptor().substring(1))) : a; // an element of null
            }
            return super.binaryOperation(insn, a, b);
        }

        @Override
        public BasicValue merge(BasicValue a, BasicValue b) {
            if (a.equals(b)) return a;
            if (!a.isReference() || !b.isReference()) return BasicValue.UNINITIALIZED_VALUE;
            if (a.getType().equals(NULL_TYPE)) return b;
            if (b.getType().equals(NULL_TYPE)) return a;
            return isParticle(a.getType()) && isParticle(b.getType()) ? new BasicValue(Type.getObjectType(particle)) : BasicValue.REFERENCE_VALUE;
        }
    }
}
