package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * An injector with {@code require = 0} (its own, or its config's default) that finds nothing says nothing: the feature behind it is simply gone. This test looks up what each of them
 * targets in the classes on the test class path (Minecraft and NeoForge; a target of another mod that is not there is skipped): the method, and the
 * call, field access or {@code new} its {@code @At} names. A miss is an injector to correct or to delete.
 */
class OptionalInjectorTargetsTest {
    /** Injectors into a method another mod adds to the game's class, which is there only with that mod. */
    private static final Set<String> KNOWN = Set.of(
            "AstralCollision1165Mixin.legacyconnector$astralEntityCollisionLithium", // Lithium's own collision method
            "AstralCollision1165Mixin.legacyconnector$astralKeepMovementLithium",
            "EmbeddiumReplacedPolygonsMixin.legacyconnector$drawsItself", // Embeddium's own mixin adds the method to the cube
            "DataComponentHolderGuardMixin.legacyconnector$quietlyResolveItemStack", // Galacticraft's addition to the interface
            // the call as NeoForge 21.1.127 to 21.1.172 have it; the class hooks this build's beside it
            "LootPoolProvenanceMixin.legacyconnector$captureLootSourceOldBuild",
            "ClientPayloadHandlerIdMapping1201Mixin.legacyconnector$idsChangedOldBuild",
            // the shapes of the hosted KubeJS 1802, 1902 and 2001; the class path has the native KubeJS 7, which these leave alone
            "KubeJSLegacyScriptSourceMixin.legacyconnector$translateForgeTags",
            "KubeJSLegacyScriptTagsMixin.legacyconnector$translateForgeTags1902",
            "KubeJSLegacyScriptTagsMixin.legacyconnector$translateForgeTags");

    @Test
    void everyOptionalInjectorFindsItsTarget() throws IOException {
        Set<String> misses = new TreeSet<>();
        int checked = 0;
        for (var entry : InjectorTargetsKeepThisTest.mixinConfigs().entrySet()) {
            String mixin = entry.getKey();
            ClassNode node = InjectorTargetsKeepThisTest.read(InjectorTargetsKeepThisTest.classBytes(mixin));
            if (node == null) continue;
            List<ClassNode> targets = new ArrayList<>();
            for (String t : InjectorTargetsKeepThisTest.targets(node)) {
                ClassNode found = InjectorTargetsKeepThisTest.read(InjectorTargetsKeepThisTest.classBytes(t));
                if (found != null) targets.add(found);
            }
            if (targets.isEmpty()) continue;
            for (MethodNode handler : node.methods) {
                for (AnnotationNode a : InjectorTargetsKeepThisTest.annotations(handler)) {
                    if (!InjectorTargetsKeepThisTest.INJECTORS.contains(a.desc)) continue;
                    Object require = InjectorTargetsKeepThisTest.value(a, "require");
                    if (require == null ? !entry.getValue() : !Integer.valueOf(0).equals(require)) continue;
                    checked++;
                    String miss = miss(a, targets);
                    if (miss != null) misses.add(mixin.substring(mixin.lastIndexOf('/') + 1) + "." + handler.name + ": " + miss);
                }
            }
        }
        assertTrue(checked > 900, "only " + checked + " optional injectors were read");
        misses.removeIf(m -> KNOWN.contains(m.substring(0, m.indexOf(':'))));
        assertEquals(Set.of(), misses, () -> misses.size() + " optional injectors do nothing:\n" + String.join("\n", misses));
    }

    /** What the injector does not find; null when it applies somewhere. */
    private static String miss(AnnotationNode injector, List<ClassNode> targets) {
        List<String> selectors = InjectorTargetsKeepThisTest.strings(InjectorTargetsKeepThisTest.value(injector, "method"));
        List<MethodNode> methods = new ArrayList<>();
        for (String selector : selectors) for (ClassNode t : targets) methods.addAll(InjectorTargetsKeepThisTest.matching(t, selector));
        if (methods.isEmpty()) return "no method " + selectors;
        List<String> points = new ArrayList<>();
        for (AnnotationNode at : ats(InjectorTargetsKeepThisTest.value(injector, "at"))) {
            String kind = String.valueOf(InjectorTargetsKeepThisTest.value(at, "value")), target = (String) InjectorTargetsKeepThisTest.value(at, "target");
            if (target == null || !Set.of("INVOKE", "INVOKE_ASSIGN", "FIELD", "NEW").contains(kind)) return null;
            if (methods.stream().anyMatch(m -> has(m, kind, target.replace(" ", "")))) return null;
            points.add(kind + " " + target);
        }
        return points.isEmpty() ? null : "no " + points + " in " + selectors;
    }

    private static List<AnnotationNode> ats(Object value) {
        List<AnnotationNode> out = new ArrayList<>();
        if (value instanceof AnnotationNode a) out.add(a);
        else if (value instanceof List<?> l) for (Object o : l) if (o instanceof AnnotationNode a) out.add(a);
        return out;
    }

    private static boolean has(MethodNode m, String kind, String target) {
        for (AbstractInsnNode insn : m.instructions) {
            if (kind.equals("NEW")) {
                if (!(insn instanceof TypeInsnNode n) || n.getOpcode() != Opcodes.NEW) continue;
                String type = target.startsWith("(") ? target.substring(target.indexOf(')') + 1) : target;
                if (type.startsWith("L") && type.endsWith(";")) type = type.substring(1, type.length() - 1);
                if (type.replace('.', '/').equals(n.desc)) return true;
            } else if (kind.equals("FIELD")) {
                if (insn instanceof FieldInsnNode f && member(target, f.owner, f.name, ":" + f.desc)) return true;
            } else if (insn instanceof MethodInsnNode c && member(target, c.owner, c.name, c.desc)) {
                return true;
            }
        }
        return false;
    }

    /** {@code Lowner;name(desc)}, {@code Lowner;name:desc}; the owner and the descriptor may be left out. */
    private static boolean member(String target, String owner, String name, String desc) {
        String t = target;
        if (t.startsWith("L") && t.indexOf(';') > 0 && t.indexOf(';') < end(t)) {
            if (!t.substring(1, t.indexOf(';')).equals(owner)) return false;
            t = t.substring(t.indexOf(';') + 1);
        }
        int end = end(t);
        return t.substring(0, end).equals(name) && (end == t.length() || t.substring(end).equals(desc));
    }

    private static int end(String t) {
        int paren = t.indexOf('('), colon = t.indexOf(':');
        return paren >= 0 ? paren : colon >= 0 ? colon : t.length();
    }
}
