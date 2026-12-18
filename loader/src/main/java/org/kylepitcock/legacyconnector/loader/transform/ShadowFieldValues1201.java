package org.kylepitcock.legacyconnector.loader.transform;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A mixin's {@code @Shadow} field of a Minecraft class whose VALUE changed spelling in 1.21.1, while the field kept its name and type: the mixin's
 * own code compares it with the 1.20.1 value. A read of such a shadow is followed by a helper call that answers the 1.20.1 value.
 * <ul>
 *   <li>{@code TagLoader.directory}: {@code "tags/items"} in 1.20.1, {@code "tags/item"} in 1.21.1 (a mixin on {@code TagLoader.build} that acts for
 *   {@code "tags/items"} only never ran).</li>
 * </ul>
 */
final class ShadowFieldValues1201 {
    private record Rule(String target, List<String> names, String desc, String helper, String method) {}

    private static final List<Rule> RULES = List.of(
            new Rule("net/minecraft/tags/TagLoader", List.of("directory", "f_13449_"), "Ljava/lang/String;",
                    "org/kylepitcock/legacyconnector/v1_20_1/migrate/PackPaths1201", "legacyTagDirectory"));

    private ShadowFieldValues1201() {}

    static int apply(ClassNode node) {
        List<String> targets = Mixin1201.targetsOf(node);
        if (targets.isEmpty()) return 0;
        int count = 0;
        for (Rule rule : RULES) {
            if (!targets.contains(rule.target())) continue;
            for (MethodNode m : node.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                    if (in instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.owner.equals(node.name) && f.desc.equals(rule.desc())
                            && rule.names().contains(f.name)) {
                        MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, rule.helper(), rule.method(), "(" + f.desc + ")" + f.desc, false);
                        m.instructions.insert(f, call);
                        in = call;
                        count++;
                    }
                }
            }
        }
        return count;
    }
}
