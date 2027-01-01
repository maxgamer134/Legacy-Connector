package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** What is left of a method runs: each case is compiled, cut, loaded again and called. {@link Gone} stands for what 1.21.1 has no counterpart for. */
public class DatagenStatements1201Test {
    public static class Gone {
        public static Object make(Object of) {
            return LOG.add("gone") ? of : null;
        }

        public Gone with(Object o) {
            return this;
        }

        public boolean ready() {
            return LOG.add("gone");
        }
    }

    public static final List<String> LOG = new ArrayList<>();

    public static Object say(Object o) {
        LOG.add(String.valueOf(o));
        return o;
    }

    public static class Cases {
        /** The long {@code init} of a recipe loader: one entry of many cannot be made. */
        public static void oneOfMany() {
            say("first");
            say(new Gone().with("lost").with(Gone.make("lost")));
            say("last");
        }

        /** What the lost value was kept for goes with it. */
        public static void aLocal(boolean flag) {
            Object kept = "kept";
            Object lost = Gone.make("x");
            say(kept);
            say(lost);
            if (flag) say(kept);
        }

        /** The choice stands in the middle of the lost statement, first on its stack or not. */
        public static void aChoice(boolean flag) {
            say("before");
            Gone.make(flag ? "a" : "b");
            new Gone().with(flag ? "a" : "b");
            say("after");
        }

        public static void aBranch(boolean flag) {
            if (flag) Gone.make("x");
            else say("else");
            for (String s : List.of("1", "2")) {
                Gone.make(s);
                say(s);
            }
        }

        public static int whatItAnswers() {
            say("x");
            return Gone.make("x") == null ? 1 : 2;
        }

        public static void whereItGoesOn() {
            if (new Gone().ready()) say("ready");
            say("x");
        }

        public static void oneValueOrAnother(boolean flag) {
            Object o = "mine";
            if (flag) o = Gone.make("x");
            say(o);
        }

        public static void aParameterOrAnother(Object p, boolean flag) {
            say("first");
            if (flag) p = Gone.make("x");
            say(p);
        }

        /** Set anew on every path, a parameter is a local like any other. */
        public static void aParameterSetAnew(Object p) {
            say("first");
            p = Gone.make("x");
            say(p);
        }

        static Object field;
        static Object unread;

        public static void aFieldReadAgain() {
            field = Gone.make("x");
            say(field.toString());
        }

        public static void aFieldReadByAHelper() {
            field = Gone.make("x");
            helper();
        }

        private static void helper() {
            say(field.toString());
        }

        public static void aFieldNothingHereReads() {
            unread = Gone.make("x");
            say("x");
        }

        public static void aReference() {
            say("first");
            say(List.of("lost").stream().map(Gone::make).count());
            say("last");
        }

        /** Without the lost statement this loop would never end. */
        public static void whatMovesTheLoop(Iterator<String> it) {
            while (it.hasNext()) Gone.make(it.next());
            say("x");
        }

        public static void inATry() {
            try {
                Gone.make("x");
            } catch (RuntimeException e) {
                say(e);
            }
            say("x");
        }

        public static void nothingElse() {
            Gone.make(new Object());
        }
    }

    private static final String GONE = Type.getInternalName(Gone.class);

    private static boolean lacking(AbstractInsnNode in) {
        return in instanceof MethodInsnNode c && c.owner.equals(GONE) || in instanceof FieldInsnNode f && f.owner.equals(GONE)
                || in instanceof TypeInsnNode t && t.desc.equals(GONE)
                || in instanceof InvokeDynamicInsnNode d && java.util.Arrays.stream(d.bsmArgs).anyMatch(a -> a instanceof Handle h && h.getOwner().equals(GONE));
    }

    /** What the case still says, or null when the pass leaves it alone. */
    private static List<String> said(String name, Object... args) throws Exception {
        ClassNode n = new ClassNode();
        try (var in = Cases.class.getResourceAsStream("DatagenStatements1201Test$Cases.class")) {
            new ClassReader(in.readAllBytes()).accept(n, 0);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        MethodNode m = n.methods.stream().filter(x -> x.name.equals(name)).findFirst().orElseThrow();
        int before = m.instructions.size();
        Set<String> gone = DatagenStatements1201.drop(n, m, DatagenStatements1201Test::lacking);
        if (gone == null) {
            assertEquals(before, m.instructions.size(), "left as it was");
            return null;
        }
        for (AbstractInsnNode in : m.instructions) assertEquals(false, lacking(in));
        assertEquals(true, gone.stream().anyMatch(g -> g.startsWith("DatagenStatements1201Test$Gone")), gone.toString());
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        n.accept(w);
        Class<?> c = new ClassLoader(Cases.class.getClassLoader()) {
            Class<?> define(byte[] b) {
                return defineClass(null, b, 0, b.length);
            }
        }.define(w.toByteArray());
        LOG.clear();
        for (var method : c.getMethods()) if (method.getName().equals(name)) method.invoke(null, args);
        return List.copyOf(LOG);
    }

    @Test
    void theRestOfALongMethodStays() throws Exception {
        assertEquals(List.of("first", "last"), said("oneOfMany"));
    }

    @Test
    void whatReadsALostLocalGoesToo() throws Exception {
        assertEquals(List.of("kept", "kept"), said("aLocal", true));
        assertEquals(List.of("kept"), said("aLocal", false));
    }

    @Test
    void aChoiceInsideTheStatementGoesWithIt() throws Exception {
        for (boolean flag : new boolean[] {true, false}) assertEquals(List.of("before", "after"), said("aChoice", flag));
    }

    @Test
    void branchesAndLoopsKeepTheirOtherStatements() throws Exception {
        assertEquals(List.of("1", "2"), said("aBranch", true));
        assertEquals(List.of("else", "1", "2"), said("aBranch", false));
    }

    @Test
    void aMethodThatNeedsItIsLeftForTheCaller() throws Exception {
        assertNull(said("whatItAnswers"));
        assertNull(said("whereItGoesOn"));
        assertNull(said("oneValueOrAnother", true));
        assertNull(said("whatMovesTheLoop", List.of("a").iterator()));
        assertNull(said("inATry"));
        assertNull(said("nothingElse"));
    }

    @Test
    void aParameterMayHoldWhatTheCallerGave() throws Exception {
        assertNull(said("aParameterOrAnother", "mine", false));
        assertEquals(List.of("first"), said("aParameterSetAnew", "mine"));
    }

    @Test
    void aLostFieldTheRestReadsLeavesTheMethodForTheCaller() throws Exception {
        assertNull(said("aFieldReadAgain"));
        assertNull(said("aFieldReadByAHelper"));
        assertEquals(List.of("x"), said("aFieldNothingHereReads"));
    }

    @Test
    void aReferenceGoesWithItsStatement() throws Exception {
        assertEquals(List.of("first", "last"), said("aReference"));
    }

    @Test
    void theNoteNamesTheCallThatWentWithIt() throws Exception {
        ClassNode n = new ClassNode();
        try (var in = Cases.class.getResourceAsStream("DatagenStatements1201Test$Cases.class")) {
            new ClassReader(in.readAllBytes()).accept(n, 0);
        }
        MethodNode m = n.methods.stream().filter(x -> x.name.equals("oneOfMany")).findFirst().orElseThrow();
        Set<String> gone = DatagenStatements1201.drop(n, m, DatagenStatements1201Test::lacking);
        assertNotNull(gone);
        assertEquals(true, gone.contains("with DatagenStatements1201Test.say"), gone.toString());
    }
}
