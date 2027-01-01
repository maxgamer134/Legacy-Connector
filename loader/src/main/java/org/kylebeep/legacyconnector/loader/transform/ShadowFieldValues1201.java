package org.kylebeep.legacyconnector.loader.transform;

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
 *   <li>{@code EntityRenderDispatcher.renderers} for a mod of 1.16.5 or older: a mutable map then, where a hook in the constructor added renderers; an empty
 *   immutable one until the first resource reload since 1.17. The read goes to the view the mods' other classes get (a row of 1.16.5's mc-calls.tsv).</li>
 * </ul>
 */
final class ShadowFieldValues1201 {
    /** {@code owner}: the helper takes the instance instead of the field's value, for sources before 1.17 only. */
    private record Rule(String target, List<String> names, String desc, String helper, String method, boolean owner) {}

    private static final List<Rule> RULES = List.of(
            new Rule("net/minecraft/tags/TagLoader", List.of("directory", "f_13449_"), "Ljava/lang/String;",
                    "org/kylebeep/legacyconnector/v1_20_1/migrate/PackPaths1201", "legacyTagDirectory", false),
            new Rule("net/minecraft/client/renderer/entity/EntityRenderDispatcher", List.of("renderers", "field_78729_o"), "Ljava/util/Map;",
                    "org/kylebeep/legacyconnector/v1_16_5/client/EntityRenderers1165", "ofDispatcher", true));

    private static final java.util.Set<String> BEFORE_1_17 = java.util.Set.of("1.13.2", "1.14.4", "1.15.2", "1.16.1", "1.16.5");

    private ShadowFieldValues1201() {}

    static int apply(ClassNode node, String source) {
        List<String> targets = Mixin1201.targetsOf(node);
        if (targets.isEmpty()) return 0;
        int count = 0;
        for (Rule rule : RULES) {
            if (!targets.contains(rule.target()) || rule.owner() && !BEFORE_1_17.contains(source)) continue;
            for (MethodNode m : node.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                    if (in instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.owner.equals(node.name) && f.desc.equals(rule.desc())
                            && rule.names().contains(f.name)) {
                        MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, rule.helper(), rule.method(), "(" + (rule.owner() ? "Ljava/lang/Object;" : f.desc) + ")" + f.desc, false);
                        if (rule.owner()) m.instructions.set(f, call);
                        else m.instructions.insert(f, call);
                        in = call;
                        count++;
                    }
                }
            }
        }
        return count;
    }
}
