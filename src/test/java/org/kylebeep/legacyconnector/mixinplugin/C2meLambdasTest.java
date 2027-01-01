package org.kylebeep.legacyconnector.mixinplugin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The hooks into the steps with which C2ME lets go of a chunk, against the lambdas of its two versions for this game (names and descriptors as its class files
 * have them). A hook by number fits one version only, and is left out of the other without a word.
 */
class C2meLambdasTest {
    private static final String CONTEXT = "Lcom/ishland/c2me/rewrites/chunksystem/common/ChunkLoadingContext;";
    private static final String FLAG = "Ljava/util/concurrent/atomic/AtomicBoolean;";
    private static final String SOURCE = ")Lio/reactivex/rxjava3/core/CompletableSource;";
    private static final String FAILED = "(" + CONTEXT + "Ljava/lang/Throwable;)V";

    private static MethodNode lambda(int number, String desc) {
        return new MethodNode(Opcodes.ACC_PRIVATE, "lambda$downgradeFromThis$" + number, desc, null, null);
    }

    /** ReadFromDisk: the step itself, and what follows a failure. */
    private static List<MethodNode> atOnce(int step, int failed) {
        return List.of(lambda(failed, FAILED), lambda(step, "(" + CONTEXT + SOURCE));
    }

    /** ReadFromDiskAsync: before the save, after it, and what follows a failure. */
    private static List<MethodNode> later(int before, int after, int failed) {
        return List.of(lambda(failed, FAILED), lambda(after, "(" + CONTEXT + FLAG + "Lcom/ishland/flowsched/scheduler/Cancellable;)V"),
                lambda(before, "(" + CONTEXT + FLAG + SOURCE));
    }

    /** The lambda each hook of the mixin goes into, in the order of its methods. */
    private static List<String> chosen(String mixin, List<MethodNode> methods) throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = C2meLambdasTest.class.getClassLoader().getResourceAsStream("org/kylebeep/legacyconnector/mixin/compat/" + mixin + ".class")) {
            new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
        }
        List<String> out = new ArrayList<>();
        for (MethodNode m : node.methods) {
            List<AnnotationNode> all = new ArrayList<>();
            if (m.visibleAnnotations != null) all.addAll(m.visibleAnnotations);
            if (m.invisibleAnnotations != null) all.addAll(m.invisibleAnnotations);
            for (AnnotationNode a : all) {
                int at = a.values == null ? -1 : a.values.indexOf("method");
                if (at < 0) continue;
                for (Object selector : (List<?>) a.values.get(at + 1)) {
                    String s = (String) selector, start = "@legacyconnector:lambda(";
                    if (!s.startsWith(start)) out.add(methods.stream().anyMatch(t -> t.name.equals(s)) ? s : "none for " + s);
                    else out.add(String.valueOf(LambdaSelector.choose(methods, s.substring(start.length(), s.length() - 1))));
                }
            }
        }
        return out;
    }

    private static List<String> numbers(int... numbers) {
        List<String> out = new ArrayList<>();
        for (int n : numbers) out.add("lambda$downgradeFromThis$" + n);
        return out;
    }

    @Test
    void version040() throws Exception {
        assertEquals(numbers(0), chosen("C2meUnfinishedUnloadMixin", atOnce(0, 1)));
        assertEquals(numbers(0, 1), chosen("C2meUnfinishedUnloadAsyncMixin", later(0, 1, 2)));
        assertEquals(numbers(0), chosen("C2meLateWritesMixin", atOnce(0, 1)));
        assertEquals(numbers(0), chosen("C2meLateWritesAsyncMixin", later(0, 1, 2)));
    }

    @Test
    void version030() throws Exception {
        assertEquals(numbers(11), chosen("C2meUnfinishedUnloadMixin", atOnce(11, 12)));
        assertEquals(numbers(13, 14), chosen("C2meUnfinishedUnloadAsyncMixin", later(13, 14, 15)));
        assertEquals(numbers(11), chosen("C2meLateWritesMixin", atOnce(11, 12)));
        assertEquals(numbers(13), chosen("C2meLateWritesAsyncMixin", later(13, 14, 15)));
    }
}
