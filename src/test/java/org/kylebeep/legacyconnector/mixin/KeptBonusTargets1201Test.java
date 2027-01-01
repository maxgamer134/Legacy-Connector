package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The two mixins that give a kept Fortune bonus this world's enchantment are optional, so a wrong place would be silent: what they name is in the game, in both reads of the method. */
class KeptBonusTargets1201Test {
    private static ClassNode read(String name) throws IOException {
        try (var in = KeptBonusTargets1201Test.class.getClassLoader().getResourceAsStream(name + ".class")) {
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG);
            return node;
        }
    }

    private static List<AnnotationNode> annotations(List<AnnotationNode> visible, List<AnnotationNode> invisible) {
        List<AnnotationNode> all = new ArrayList<>();
        if (visible != null) all.addAll(visible);
        if (invisible != null) all.addAll(invisible);
        return all;
    }

    private static Object value(AnnotationNode a, String key) {
        for (int i = 0; i < a.values.size(); i += 2) if (a.values.get(i).equals(key)) return a.values.get(i + 1);
        throw new AssertionError(key);
    }

    /** How often the read of a field that the mixin's one handler changes is in the method the handler names. */
    private static int reads(String mixin) throws IOException {
        ClassNode m = read("org/kylebeep/legacyconnector/mixin/mixinextras/" + mixin);
        AnnotationNode on = annotations(m.visibleAnnotations, m.invisibleAnnotations).stream().filter(a -> a.desc.endsWith("/Mixin;")).findFirst().orElseThrow();
        ClassNode game = read(((Type) ((List<?>) value(on, "value")).get(0)).getInternalName());
        AnnotationNode handler = m.methods.stream().flatMap(x -> annotations(x.visibleAnnotations, x.invisibleAnnotations).stream())
                .filter(a -> a.desc.endsWith("/ModifyExpressionValue;")).findFirst().orElseThrow();
        String method = (String) ((List<?>) value(handler, "method")).get(0);
        AnnotationNode at = (AnnotationNode) ((List<?>) value(handler, "at")).get(0);
        assertEquals("FIELD", value(at, "value"));
        MethodNode code = game.methods.stream().filter(x -> (x.name + x.desc).equals(method)).findFirst().orElseThrow(() -> new AssertionError("no " + method));
        int found = 0;
        for (AbstractInsnNode i : code.instructions) if (i instanceof FieldInsnNode f && ("L" + f.owner + ";" + f.name + ":" + f.desc).equals(value(at, "target"))) found++;
        return found;
    }

    @Test
    void aBonusCountReadsItsEnchantmentTwice() throws IOException {
        assertEquals(2, reads("KeptBonusCount1201Mixin"));
    }

    @Test
    void aChanceByLevelReadsItsEnchantmentTwice() throws IOException {
        assertEquals(2, reads("KeptBonusLevel1201Mixin"));
    }
}
