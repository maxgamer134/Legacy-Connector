package org.kylebeep.legacyconnector.loader.transform;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.RecordComponentNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Up to 1.19.2 a damage source with an attacker was an {@code EntityDamageSource}, one with a projectile an {@code IndirectEntityDamageSource}; 1.19.4 made
 * both plain {@code DamageSource}s. The class map gives a mod stand-ins to extend and create, but the sources of the game and of other mods are none of
 * them: {@code source instanceof EntityDamageSource} was false for every real attack and the cast threw. So the two classes stay only where the mod makes
 * one or extends one. Everywhere else its code works with a {@code DamageSource}, the very object it was given: fields, parameters and results have that
 * type, calls go to {@code DamageSource} (whose rows know the old methods), and the test, the cast and {@code getClass() == ...} ask the runtime's
 * {@code DamageKinds1192}, which goes by the source's entities.
 * <p>
 * A method of a mod whose descriptor changes gets a longer name where it is declared and where it is called: {@code copy(EntityDamageSource)} beside
 * {@code copy(DamageSource)} stays another method. Runs after the class map of stage 1.19.2.
 */
final class DamageKinds1192Pass {
    private DamageKinds1192Pass() {}

    static final String HELPER = "org/kylebeep/legacyconnector/v1_19_2/migrate/DamageKinds1192";
    static final String PLAIN = "net/minecraft/world/damagesource/DamageSource";
    static final String ENTITY = "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyEntityDamageSource1192";
    static final String INDIRECT = "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyIndirectEntityDamageSource1192";
    static final String SUFFIX = "$entitySource";
    private static final String SOURCE = "(L" + PLAIN + ";)";

    static int apply(ClassNode node) {
        int changed = ExactClassTests.apply(node, Set.of(PLAIN, ENTITY, INDIRECT), HELPER);
        for (FieldNode f : node.fields) f.desc = plain(f.desc);
        if (node.recordComponents != null) for (RecordComponentNode r : node.recordComponents) r.descriptor = plain(r.descriptor);
        for (MethodNode m : node.methods) {
            if (!isSetThorns(m.name, m.desc)) {
                m.name = name(m.name, m.desc);
                m.desc = plain(m.desc);
            }
            if (m.localVariables != null) for (LocalVariableNode v : m.localVariables) v.desc = plain(v.desc);
            for (AbstractInsnNode in : m.instructions.toArray()) if (rewrite(m, in)) changed++;
        }
        return changed;
    }

    private static boolean rewrite(MethodNode m, AbstractInsnNode in) {
        switch (in) {
            case TypeInsnNode t when t.getOpcode() != Opcodes.NEW -> {
                if (isOld(t.desc) && t.getOpcode() != Opcodes.ANEWARRAY) {
                    boolean indirect = t.desc.equals(INDIRECT), test = t.getOpcode() == Opcodes.INSTANCEOF;
                    m.instructions.set(t, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, (test ? "is" : "as") + (indirect ? "Indirect" : "Entity"),
                            test ? "(Ljava/lang/Object;)Z" : "(Ljava/lang/Object;)L" + PLAIN + ";", false));
                    return true;
                }
                String type = isOld(t.desc) ? PLAIN : plain(t.desc);
                if (type.equals(t.desc)) return false;
                t.desc = type;
                return true;
            }
            case MultiANewArrayInsnNode a -> a.desc = plain(a.desc);
            case FieldInsnNode f -> {
                f.desc = plain(f.desc);
                if (isOld(f.owner)) f.owner = PLAIN;
            }
            case MethodInsnNode c -> {
                return call(m, c);
            }
            case InvokeDynamicInsnNode d -> {
                if (d.bsmArgs.length > 0 && d.bsmArgs[0] instanceof Type sam && sam.getSort() == Type.METHOD) d.name = name(d.name, sam.getDescriptor());
                d.desc = plain(d.desc);
                for (int i = 0; i < d.bsmArgs.length; i++) {
                    if (d.bsmArgs[i] instanceof Type t && t.getSort() == Type.METHOD) d.bsmArgs[i] = Type.getMethodType(plain(t.getDescriptor()));
                    else if (d.bsmArgs[i] instanceof Handle h) d.bsmArgs[i] = handle(h);
                }
            }
            case FrameNode f -> {
                plain(f.local);
                plain(f.stack);
            }
            default -> {
            }
        }
        return false;
    }

    private static boolean call(MethodNode m, MethodInsnNode c) {
        if (isOld(c.owner)) {
            if (c.getOpcode() != Opcodes.INVOKEVIRTUAL) return false; // a constructor, or super in a mod's own source
            if (isThorns(c.name, c.desc)) {
                m.instructions.set(c, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, c.name, thorns(c.desc), false));
            } else {
                c.owner = PLAIN;
                c.desc = plain(c.desc);
            }
            return true;
        }
        if (isSetThorns(c.name, c.desc)) return false; // of a mod's own source
        c.name = name(c.name, c.desc);
        c.desc = plain(c.desc);
        return false;
    }

    private static Handle handle(Handle h) {
        boolean field = h.getTag() <= Opcodes.H_PUTSTATIC;
        if (isOld(h.getOwner())) {
            if (h.getTag() != Opcodes.H_INVOKEVIRTUAL) return h;
            if (isThorns(h.getName(), h.getDesc())) return new Handle(Opcodes.H_INVOKESTATIC, HELPER, h.getName(), thorns(h.getDesc()), false);
            return new Handle(h.getTag(), PLAIN, h.getName(), plain(h.getDesc()), false);
        }
        if (isSetThorns(h.getName(), h.getDesc())) return h;
        return new Handle(h.getTag(), h.getOwner(), field ? h.getName() : name(h.getName(), h.getDesc()), plain(h.getDesc()), h.isInterface());
    }

    private static boolean isOld(String type) {
        return type.equals(ENTITY) || type.equals(INDIRECT);
    }

    private static boolean isThorns(String name, String desc) {
        return name.equals("isThorns") && desc.equals("()Z") || isSetThorns(name, desc);
    }

    /** The one method of the old class that names it; a mod's own source overrides it with that descriptor. */
    private static boolean isSetThorns(String name, String desc) {
        return name.equals("setThorns") && desc.equals("()L" + ENTITY + ";");
    }

    private static String thorns(String desc) {
        return SOURCE + plain(desc.substring(2));
    }

    private static String name(String name, String desc) {
        return name.startsWith("<") || plain(desc).equals(desc) ? name : name + SUFFIX;
    }

    private static String plain(String desc) {
        return desc.indexOf("EntityDamageSource1192;") < 0 ? desc : desc.replace("L" + ENTITY + ";", "L" + PLAIN + ";").replace("L" + INDIRECT + ";", "L" + PLAIN + ";");
    }

    private static void plain(List<Object> frame) {
        if (frame != null) frame.replaceAll(v -> v instanceof String s ? isOld(s) ? PLAIN : plain(s) : v);
    }
}
