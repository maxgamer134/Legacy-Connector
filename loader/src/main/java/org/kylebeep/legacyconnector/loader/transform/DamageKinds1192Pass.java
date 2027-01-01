package org.kylebeep.legacyconnector.loader.transform;

import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Up to 1.19.2 a damage source with an attacker was an {@code EntityDamageSource}, one with a projectile an {@code IndirectEntityDamageSource}; 1.19.4 made
 * both plain {@code DamageSource}s. The class map gives a mod stand-ins to extend and create, but the sources of the game and of other mods are none of
 * them: {@code source instanceof EntityDamageSource} was false for every real attack, the cast failed, and {@code getClass() == DamageSource.class} was
 * false for the mod's own plain source. The test, the cast and the comparison ask the runtime's {@code DamageKinds1192}, which goes by the source's entities.
 * Runs after the class map of stage 1.19.2.
 */
final class DamageKinds1192Pass {
    private DamageKinds1192Pass() {}

    static final String HELPER = "org/kylebeep/legacyconnector/v1_19_2/migrate/DamageKinds1192";
    static final String PLAIN = "net/minecraft/world/damagesource/DamageSource";
    static final String ENTITY = "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyEntityDamageSource1192";
    static final String INDIRECT = "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyIndirectEntityDamageSource1192";

    static int apply(ClassNode node) {
        int changed = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof TypeInsnNode type) || !type.desc.equals(ENTITY) && !type.desc.equals(INDIRECT)) continue;
                boolean indirect = type.desc.equals(INDIRECT);
                MethodInsnNode call = switch (type.getOpcode()) {
                    case Opcodes.INSTANCEOF -> new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, indirect ? "isIndirect" : "isEntity", "(Ljava/lang/Object;)Z", false);
                    case Opcodes.CHECKCAST -> new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, indirect ? "asIndirect" : "asEntity", "(Ljava/lang/Object;)L" + type.desc + ";", false);
                    default -> null;
                };
                if (call == null) continue;
                m.instructions.set(type, call);
                changed++;
            }
        }
        return changed + ExactClassTests.apply(node, Set.of(PLAIN, ENTITY, INDIRECT), HELPER);
    }
}
