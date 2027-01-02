package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * Sinytra Connector's adapter reads every call in a mixin handler and wants each operand made by exactly one instruction; one that has none (a caught error
 * passed straight on) or two (a merge of two ways) stops it with a NullPointerException and the whole mod is left out. This finds such handlers offline, so
 * that code the layer puts into a handler never does that.
 */
public final class HandlerSources {
    private HandlerSources() {
    }

    /** The handlers ({@code class.name}) of a mixin that have such a call, with the first call. */
    public static Map<String, String> unsourced(ClassNode node) {
        Map<String, String> found = new LinkedHashMap<>();
        for (MethodNode m : node.methods) {
            if (InjectionRepair.injectorAnnotations(m).isEmpty() || m.instructions.size() == 0) continue;
            String call = firstUnsourced(node.name, m);
            if (call != null) found.put(node.name + "." + m.name, call);
        }
        return found;
    }

    private static String firstUnsourced(String owner, MethodNode m) {
        int stack = m.maxStack, locals = m.maxLocals;
        // code the passes added may not have its sizes counted yet
        m.maxStack = stack + 32;
        m.maxLocals = locals + 32;
        try {
            Frame<SourceValue>[] frames = new Analyzer<>(new SourceInterpreter()).analyze(owner, m);
            AbstractInsnNode[] insns = m.instructions.toArray();
            for (int i = 0; i < insns.length; i++) {
                if (!(insns[i] instanceof MethodInsnNode call) || frames[i] == null) continue;
                int operands = org.objectweb.asm.Type.getArgumentTypes(call.desc).length + (call.getOpcode() == org.objectweb.asm.Opcodes.INVOKESTATIC ? 0 : 1);
                for (int o = 1; o <= operands; o++) {
                    if (frames[i].getStack(frames[i].getStackSize() - o).insns.size() != 1) return call.owner + "." + call.name + call.desc;
                }
            }
            return null;
        } catch (AnalyzerException e) {
            return "not analysable: " + e.getMessage();
        } finally {
            m.maxStack = stack;
            m.maxLocals = locals;
        }
    }

    /** The handlers of a translated jar (and the jars in it) that have such a call and did not have one in the mod's own jar. */
    public static Map<String, String> added(Path original, Path translated) throws IOException {
        Map<String, String> before = new LinkedHashMap<>(), after = new LinkedHashMap<>();
        try (InputStream in = Files.newInputStream(original)) {
            jar(in, before);
        }
        try (InputStream in = Files.newInputStream(translated)) {
            jar(in, after);
        }
        after.keySet().removeAll(before.keySet());
        return after;
    }

    private static void jar(InputStream in, Map<String, String> found) throws IOException {
        ZipInputStream zip = new ZipInputStream(in);
        for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
            if (e.getName().endsWith(".jar")) jar(new ByteArrayInputStream(zip.readAllBytes()), found);
            else if (e.getName().endsWith(".class") && !e.getName().startsWith("META-INF/versions/")) {
                ClassNode node = new ClassNode();
                new ClassReader(zip.readAllBytes()).accept(node, ClassReader.SKIP_FRAMES);
                found.putAll(unsourced(node));
            }
        }
    }
}
