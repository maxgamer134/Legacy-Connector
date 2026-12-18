package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SimpleVerifier;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Every C row of mixin-targets.tsv (a mixin method moved to another class) against the 1.21.1 bytecode: the new method exists once and stores the row's
 * local type exactly once, so a retargeted {@code @ModifyVariable} of that type cannot hook another local.
 */
class MovedMixinTargets1201Test {
    @Test
    void eachMovedMethodStoresItsLocalTypeOnce() throws Exception {
        List<String[]> rows = new ArrayList<>();
        for (String l : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/mixin-targets.tsv"))) {
            if (l.startsWith("C\t")) rows.add(l.split("\t"));
        }
        assertFalse(rows.isEmpty());
        for (String[] row : rows) {
            String owner = row[3], type = row[4], name = row.length > 5 && !row[5].isBlank() ? row[5] : row[2];
            ClassNode node = new ClassNode();
            try (InputStream in = MovedMixinTargets1201Test.class.getClassLoader().getResourceAsStream(owner + ".class")) {
                assertNotNull(in, owner);
                new ClassReader(in).accept(node, 0);
            }
            List<MethodNode> methods = node.methods.stream().filter(m -> m.name.equals(name)).toList();
            assertEquals(1, methods.size(), owner + "." + name + " methods");
            MethodNode m = methods.get(0);
            if (type.equals("-")) continue;   // no local a @ModifyVariable may reach: such mixins are left out, not retargeted
            Frame<BasicValue>[] frames = new Analyzer<>(new SimpleVerifier()).analyze(owner, m);
            int stores = 0;
            for (int i = 0; i < m.instructions.size(); i++) {
                AbstractInsnNode insn = m.instructions.get(i);
                if (!(insn instanceof VarInsnNode v) || v.getOpcode() != Opcodes.ASTORE || frames[i] == null) continue;
                Type stored = frames[i].getStack(frames[i].getStackSize() - 1).getType();
                if (stored != null && stored.getDescriptor().equals(type)) stores++;
            }
            assertEquals(1, stores, owner + "." + name + " stores of " + type);
        }
    }
}
