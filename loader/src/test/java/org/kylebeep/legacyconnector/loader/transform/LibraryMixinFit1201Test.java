package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A mixin into an installed native library whose hooked method changed and for which no row builds a wrapper: Mixin would fail inside the class and leave it
 * half changed ("Invalid descriptor", then a VerifyError when the class loads). The class of the mixin goes as a whole, with one line that names it.
 */
class LibraryMixinFit1201Test implements Opcodes {
    private static final String LIB = "net/caffeinemc/mods/sodium/client/";
    private static final String RENDERER = LIB + "test/Renderer";
    private static final String CHILD = LIB + "test/Child";
    private static final String SCREEN = LIB + "test/Screen", PAGES = LIB + "test/Pages";
    private static final String CONTRACT = LIB + "test/Contract";
    private static final String SP = "Lorg/spongepowered/asm/mixin/";
    private static final String CI = SP + "injection/callback/CallbackInfo;";
    private static final String CIR = SP + "injection/callback/CallbackInfoReturnable;";
    private static final String INJECT = SP + "injection/Inject;";
    private static final String EXTRAS = "Lcom/llamalad7/mixinextras/";
    private static final String OPERATION = EXTRAS + "injector/wrapoperation/Operation;";

    @TempDir
    Path dir;

    /** The library sits in a jar inside the mod's jar, as Sodium's does. */
    @BeforeEach
    void library() throws IOException {
        ByteArrayOutputStream inner = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(inner)) {
            add(z, RENDERER, ACC_PUBLIC);
            add(z, CONTRACT, ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
            add(z, CHILD, ACC_PUBLIC, RENDERER);
            add(z, LIB + "gl/device/GLRenderDevice", ACC_PUBLIC);
            add(z, LIB + "SodiumClientMod", ACC_PUBLIC);
            addScreen(z);
        }
        Path jar = dir.resolve("library.jar");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(jar))) {
            z.putNextEntry(new ZipEntry("META-INF/jarjar/inner.jar"));
            z.write(inner.toByteArray());
            z.closeEntry();
        }
        NativeClasses1201.setJars(List.of(jar));
    }

    @AfterEach
    void reset() {
        NativeClasses1201.setJars(List.of());
    }

    /** The constructor made the pages once; now {@code pages()} does and the constructor only reads the size, which {@code first} and {@code second} do too. */
    private static void addScreen(ZipOutputStream z) throws IOException {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC, SCREEN, null, "java/lang/Object", null);
        for (String[] m : new String[][] {{"<init>", "(J)V", "stay"}, {"pages", "()V", "general"}, {"first", "()V", "both"}, {"second", "()V", "both"}}) {
            var v = cw.visitMethod(m[0].equals("<init>") ? ACC_PUBLIC : ACC_PUBLIC | ACC_STATIC, m[0], m[1], null, null);
            v.visitCode();
            v.visitMethodInsn(INVOKESTATIC, PAGES, m[2], "()I", false);
            v.visitInsn(POP);
            v.visitInsn(RETURN);
            v.visitMaxs(1, 3);
            v.visitEnd();
        }
        cw.visitEnd();
        z.putNextEntry(new ZipEntry(SCREEN + ".class"));
        z.write(cw.toByteArray());
        z.closeEntry();
    }

    private static void add(ZipOutputStream z, String name, int access) throws IOException {
        add(z, name, access, "java/lang/Object");
    }

    private static void add(ZipOutputStream z, String name, int access, String superName) throws IOException {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, access, name, null, superName, null);
        if ((access & ACC_INTERFACE) == 0 && !name.equals(CHILD)) {
            cw.visitField(ACC_PRIVATE, "count", "I", null, null).visitEnd();
            cw.visitMethod(ACC_PUBLIC | ACC_NATIVE, "draw", "(IZ)V", null, null).visitEnd();
            cw.visitMethod(ACC_PUBLIC | ACC_NATIVE, "size", "(I)I", null, null).visitEnd();
            cw.visitMethod(ACC_PUBLIC | ACC_STATIC | ACC_NATIVE, "fill", "(I)V", null, null).visitEnd();
            var lambda = cw.visitMethod(ACC_PRIVATE, "lambda$new$1", "(I)V", null, null);
            lambda.visitCode();
            lambda.visitVarInsn(ALOAD, 0);
            lambda.visitFieldInsn(GETFIELD, name, "count", "I");
            lambda.visitInsn(POP);
            lambda.visitInsn(RETURN);
            lambda.visitMaxs(1, 2);
            lambda.visitEnd();
            cw.visitMethod(ACC_PUBLIC | ACC_NATIVE, "<init>", "(J)V", null, null).visitEnd();
            cw.visitMethod(ACC_PUBLIC | ACC_NATIVE, "render", "(Ljava/lang/String;)V", null, null).visitEnd();
            cw.visitMethod(ACC_PUBLIC | ACC_NATIVE, "render", "(Ljava/lang/Object;)V", null, null).visitEnd();
        }
        cw.visitEnd();
        z.putNextEntry(new ZipEntry(name + ".class"));
        z.write(cw.toByteArray());
        z.closeEntry();
    }

    /** Drippy Loading Screen registers its elements when FancyMenu starts, with a class the installed FancyMenu has no base for. */
    @Test
    void aHookThatHandsOverToTheModsOwnCodeIsGuarded() throws Exception {
        ClassNode n = mixin(RENDERER, ACC_PUBLIC);
        for (String name : List.of("register", "plain")) {
            MethodNode m = new MethodNode(ACC_PRIVATE, name, "(IZ" + CI + ")V", null, null);
            m.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(INJECT)));
            // the parameter's slot is written again with another type: the handler's frame names no locals
            m.visitLdcInsn("x");
            m.visitVarInsn(ASTORE, 1);
            if (name.equals("register")) m.visitMethodInsn(INVOKESTATIC, "m/Mod", "registerAll", "()V", false);
            m.visitInsn(RETURN);
            m.maxStack = 1;
            m.maxLocals = 4;
            n.methods.add(m);
        }
        assertEquals(1, LibraryHookGuard1201.contain(n));
        MethodNode guarded = n.methods.stream().filter(m -> m.name.equals("register")).findFirst().orElseThrow();
        assertEquals(1, guarded.tryCatchBlocks.size());
        new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier()).analyze(n.name, guarded);
        n.accept(new ClassWriter(ClassWriter.COMPUTE_MAXS));
        ClassNode game = mixin("net/minecraft/client/Minecraft", ACC_PUBLIC);
        guarded.tryCatchBlocks.clear();
        game.methods.add(guarded);
        // the hook of the game's loading overlay calls a method the mixin adds, and that one makes the mod's screen
        guarded.instructions.clear();
        guarded.visitMethodInsn(INVOKESTATIC, game.name, "makeScreen", "()V", false);
        guarded.visitInsn(RETURN);
        assertEquals(0, LibraryHookGuard1201.contain(game));
        MethodNode helper = new MethodNode(ACC_PRIVATE | ACC_STATIC, "makeScreen", "()V", null, null);
        helper.visitMethodInsn(INVOKESTATIC, "m/Mod", "screen", "()V", false);
        helper.visitInsn(RETURN);
        game.methods.add(helper);
        assertEquals(1, LibraryHookGuard1201.contain(game));
        assertEquals(1, guarded.tryCatchBlocks.size());
        assertEquals(0, helper.tryCatchBlocks.size());
    }

    /** BYG's hook of the hills layer threw, and Project: Vibrant Journeys' hook of the same pixel was never reached. */
    @Test
    void everyHookOfABiomeLayerIsGuardedAgainstEverything() throws Exception {
        ClassNode n = mixin(LibraryHookGuard1201.LAYERS + "RegionHillsLayer", ACC_PUBLIC);
        MethodNode m = new MethodNode(ACC_PRIVATE, "hills", "(" + CI + ")V", null, null);
        m.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(INJECT)));
        m.visitInsn(ACONST_NULL);
        m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Object", "hashCode", "()I", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        m.maxStack = 1;
        m.maxLocals = 2;
        n.methods.add(m);
        assertEquals(1, LibraryHookGuard1201.contain(n));
        assertEquals("layerHookFailed", java.util.Arrays.stream(m.instructions.toArray()).filter(i -> i.getOpcode() == INVOKESTATIC)
                .map(i -> ((org.objectweb.asm.tree.MethodInsnNode) i).name).findFirst().orElseThrow());
        new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier()).analyze(n.name, m);
    }

    /** Veil's shaders in place of the core shaders: one that cannot be made must not fail the game's shader reload. */
    @Test
    void aRedirectedObjectFallsBackToTheGames() throws Exception {
        String shader = "net/minecraft/client/renderer/ShaderInstance";
        String made = "(Ljava/lang/Object;J)V";
        ClassNode n = mixin("net/minecraft/client/renderer/GameRenderer", ACC_PUBLIC);
        for (String name : List.of("replace", "rewrites", "onlyOwn")) {
            MethodNode m = new MethodNode(ACC_PRIVATE, name, "(Ljava/lang/Object;JI)L" + shader + ";", null, null);
            AnnotationNode at = new AnnotationNode(SP + "injection/At;");
            at.values = new ArrayList<>(List.of("value", "NEW", "target", "(Ljava/lang/Object;J)L" + shader + ";"));
            AnnotationNode redirect = new AnnotationNode(SP + "injection/Redirect;");
            redirect.values = new ArrayList<>(List.of("at", at));
            m.visibleAnnotations = new ArrayList<>(List.of(redirect));
            if (name.equals("rewrites")) {
                m.visitInsn(ACONST_NULL);
                m.visitVarInsn(ASTORE, 1);
            }
            if (name.equals("onlyOwn")) {
                m.visitMethodInsn(INVOKESTATIC, "m/Mod", "shader", "()L" + shader + ";", false);
            } else {
                m.visitTypeInsn(NEW, shader);
                m.visitInsn(DUP);
                m.visitVarInsn(ALOAD, 1);
                m.visitVarInsn(LLOAD, 2);
                m.visitMethodInsn(INVOKESPECIAL, shader, "<init>", made, false);
            }
            m.visitInsn(ARETURN);
            m.maxStack = 5;
            m.maxLocals = 5;
            n.methods.add(m);
        }
        assertEquals(1, RedirectedNew1201.contain(n));
        MethodNode guarded = n.methods.stream().filter(m -> m.name.equals("replace")).findFirst().orElseThrow();
        assertEquals(1, guarded.tryCatchBlocks.size());
        new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier()).analyze(n.name, guarded);
        n.accept(new ClassWriter(ClassWriter.COMPUTE_MAXS));
    }

    private static ClassNode mixin(String target, int access) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = access;
        n.name = "m/mixin/HookMixin";
        n.superName = "java/lang/Object";
        AnnotationNode a = new AnnotationNode(SP + "Mixin;");
        a.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(a));
        return n;
    }

    private static MethodNode method(ClassNode n, String name, String desc, String annotation, String... values) {
        MethodNode m = new MethodNode((n.access & ACC_INTERFACE) != 0 ? ACC_PUBLIC | ACC_ABSTRACT : ACC_PRIVATE, name, desc, null, null);
        if ((n.access & ACC_INTERFACE) == 0) {
            Type r = Type.getReturnType(desc);
            m.instructions.add(new InsnNode(r.getSort() == Type.VOID ? RETURN : r.getSort() == Type.INT ? ICONST_0 : ACONST_NULL));
            if (r.getSort() == Type.INT) m.instructions.add(new InsnNode(IRETURN));
        }
        m.maxStack = 1;
        m.maxLocals = 12;
        AnnotationNode a = new AnnotationNode(annotation);
        a.values = new ArrayList<>();
        if (annotation.contains("inject")) {
            AnnotationNode at = new AnnotationNode(SP + "injection/At;");
            at.values = new ArrayList<>(List.of("value", "RETURN"));
            a.values.addAll(List.of("method", new ArrayList<Object>(List.of(values)), "at", new ArrayList<Object>(List.of(at))));
        } else if (values.length > 0) {
            a.values.addAll(List.of("value", values[0]));
        }
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(m);
        return m;
    }

    private static Mixin1201.Stats run(ClassNode n) {
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource("1.20.1"), st);
        return st;
    }

    private static boolean isMixin(ClassNode n) {
        return n.invisibleAnnotations.stream().anyMatch(a -> a.desc.equals(SP + "Mixin;"));
    }

    private static void assertGone(ClassNode n, String member) {
        Mixin1201.Stats st = run(n);
        assertTrue(st.droppedClasses.contains(n.name), "the whole mixin class goes");
        assertFalse(isMixin(n));
        assertEquals(1, st.dropped.size(), "one line: " + st.dropped);
        String line = st.droppedSummary().lines().filter(l -> l.startsWith("class ")).findFirst().orElse("");
        assertTrue(line.contains("m/mixin/HookMixin") && line.contains(member), line);
        assertFalse(Mixin1201.config("{\"package\":\"m.mixin\",\"required\":true,\"client\":[\"HookMixin\"]}", st.droppedClasses, Map.of(), null).contains("HookMixin"),
                "the mixin leaves its config");
    }

    private static void assertKept(ClassNode n) {
        Mixin1201.Stats st = run(n);
        assertTrue(st.dropped.isEmpty(), st.dropped.toString());
        assertEquals(0, st.repair.dropped, st.repair.droppedTargets.toString());
        assertTrue(isMixin(n));
    }

    private static void assertOneHookLost(ClassNode n, String member) {
        Mixin1201.Stats st = run(n);
        assertTrue(isMixin(n), st.dropped.toString());
        assertTrue(st.droppedClasses.isEmpty());
        assertEquals(1, st.repair.dropped, st.repair.droppedTargets.toString());
        assertTrue(st.droppedSummary().contains(member), st.droppedSummary());
    }

    @Test
    void aClassOfANestedJarIsRead() {
        assertNotNull(NativeClasses1201.declared(RENDERER));
        assertTrue(NativeClasses1201.declared(RENDERER).methods().contains("draw(IZ)V"));
        assertNull(NativeClasses1201.info(RENDERER), "info keeps its answer: its other callers read a null as 'not linked against'");
        assertEquals(NativeClasses1201.infoAnswer(NativeClasses1201.declared(RENDERER)), NativeClasses1201.answer("native-declared", RENDERER));
    }

    /** The other hook of the class fits, and goes too: half of a mixin is what broke the game. */
    @Test
    void aHookWithoutAWrapperTakesTheWholeMixinWithIt() {
        ClassNode n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "fine", "(I" + CIR + ")V", INJECT, "size");
        method(n, "old", "(I" + CI + ")V", INJECT, "draw");
        assertGone(n, RENDERER + ".draw");
    }

    @Test
    void theOldDescriptorInTheSelectorCostsOnlyThatHook() {
        ClassNode n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "old", "(I" + CI + ")V", INJECT, "draw(I)V");
        method(n, "fine", "(I" + CIR + ")V", INJECT, "size");
        assertOneHookLost(n, RENDERER + ".draw(I)V");
    }

    /** Mixin only warns for captured locals that changed, and says nothing when an {@code @Inject} has several target methods. */
    @Test
    void hooksMixinSkipsByItselfDoNotTakeTheMixinWithThem() {
        ClassNode n = mixin(RENDERER, ACC_PUBLIC);
        MethodNode m = method(n, "locals", "(I" + CI + "J)V", INJECT, "draw");
        m.visibleAnnotations.get(0).values.addAll(List.of("locals", new String[] {SP + "injection/callback/LocalCapture;", "CAPTURE_FAILHARD"}));
        assertOneHookLost(n, RENDERER + ".draw");
        n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "either", "(J" + CI + ")V", INJECT, "draw", "size");
        assertOneHookLost(n, RENDERER + ".draw");
    }

    /** The number of a lambda moved on to another one, which lacks the call the hook sits on: Mixin finds no place and never compares the parameters. */
    @Test
    void aHookWithoutAPlaceInTheMethodCostsOnlyItself() {
        for (String member : List.of("Lsome/Processor;process(I)V", "Lsome/Processor;state:I")) {
            ClassNode n = mixin(RENDERER, ACC_PUBLIC);
            at(method(n, "old", "(J" + CI + ")V", INJECT, "lambda$new$1"), member);
            assertOneHookLost(n, RENDERER + ".lambda$new$1");
        }
        for (String member : List.of("L" + RENDERER + ";count:I", "count")) {
            ClassNode n = mixin(RENDERER, ACC_PUBLIC);
            at(method(n, "old", "(J" + CI + ")V", INJECT, "lambda$new$1"), member);
            assertGone(n, RENDERER + ".lambda$new$1");
        }
        ClassNode refused = mixin(RENDERER, ACC_PUBLIC);
        at(method(refused, "old", "(I" + CI + ")V", INJECT, "fill"), "Lsome/Processor;process(I)V");
        assertGone(refused, RENDERER + ".fill"); // an instance handler of a static method: refused with or without a place
        String question = RENDERER + " lambda$new$1(I)V count";
        assertEquals("true", NativeClasses1201.answer("native-calls", question));
        assertEquals("false", NativeClasses1201.answer("native-calls", question + "er"));
    }

    private static void at(MethodNode m, String member) {
        List<Object> v = m.visibleAnnotations.get(0).values;
        AnnotationNode at = (AnnotationNode) ((List<?>) v.get(v.indexOf("at") + 1)).get(0);
        at.values = new ArrayList<>(List.of("value", member.contains("(") ? "INVOKE" : "FIELD", "target", member));
    }

    /** The constructor takes a hook like any method, static or not; one with other parameters is refused. */
    @Test
    void aHookOfTheConstructorIsJudgedByItsParameters() {
        ClassNode n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "none", "(" + CI + ")V", INJECT, "<init>");
        method(n, "all", "(J" + CI + ")V", INJECT, "<init>");
        assertKept(n);
        n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "old", "(I" + CI + ")V", INJECT, "<init>");
        assertGone(n, RENDERER + ".<init>");
    }

    /** Mixin takes the first declared overload of a bare name: the narrower one of a class whose type parameter changed, not the bridge the hook fits. */
    @Test
    void aBareNameGetsTheOverloadTheHookFits() {
        ClassNode n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "bridge", "(Ljava/lang/Object;" + CI + ")V", INJECT, "render");
        assertKept(n);
        AnnotationNode a = n.methods.get(0).visibleAnnotations.get(0);
        assertEquals(List.of("render(Ljava/lang/Object;)V"), a.values.get(a.values.indexOf("method") + 1));
        n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "neither", "(I" + CI + ")V", INJECT, "render");
        assertGone(n, RENDERER + ".render");
    }

    @Test
    void theCallbackAndTheStaticModifierCountToo() {
        ClassNode n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "old", "(" + CI + ")V", INJECT, "size");
        assertGone(n, RENDERER + ".size");
        n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "old", "(I" + CI + ")V", INJECT, "fill");
        assertGone(n, RENDERER + ".fill");
    }

    @Test
    void wrappersOfTheMethodAndItsReturnValueAreJudged() {
        ClassNode n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "old", "(J" + OPERATION + ")I", EXTRAS + "injector/wrapmethod/WrapMethod;", "size");
        assertGone(n, RENDERER + ".size");
        n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "ok", "(II)I", EXTRAS + "injector/ModifyReturnValue;", "size");
        method(n, "wrap", "(I" + OPERATION + ")I", EXTRAS + "injector/wrapmethod/WrapMethod;", "size");
        assertKept(n);
    }

    @Test
    void aMissingShadowOrAnInterfaceTargetTakesTheMixinToo() {
        ClassNode n = mixin(RENDERER, ACC_PUBLIC);
        FieldNode f = new FieldNode(ACC_PRIVATE, "count", "J", null, null);
        f.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(SP + "Shadow;")));
        n.fields.add(f);
        assertGone(n, RENDERER + ".count");
        n = mixin(CONTRACT, ACC_PUBLIC);
        assertGone(n, CONTRACT + " is an interface");
    }

    /** The field moved to the class above (Sodium's BlockRenderer.occlusionCache): Mixin takes a shadow from the class itself only and refuses the mixin. */
    @Test
    void aShadowOfAMemberOfTheSuperClassTakesTheMixinToo() {
        ClassNode n = mixin(CHILD, ACC_PUBLIC);
        FieldNode f = new FieldNode(ACC_PRIVATE, "count", "I", null, null);
        f.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(SP + "Shadow;")));
        n.fields.add(f);
        assertGone(n, CHILD + ".count");
    }

    @Test
    void whatFitsStays() {
        ClassNode n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "all", "(IZ" + CI + ")V", INJECT, "draw");
        method(n, "none", "(" + CI + ")V", INJECT, "draw(IZ)V");
        method(n, "result", "(I" + CIR + ")V", INJECT, "size");
        method(n, "perVersion", "(" + CI + ")V", INJECT, "draw(I)V", "draw(IZ)V");
        FieldNode f = new FieldNode(ACC_PRIVATE, "count", "I", null, null);
        f.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(SP + "Shadow;")));
        n.fields.add(f);
        assertKept(n);
    }

    /** Mixin finds nothing for a name the library dropped: harmless, so the rest of the mixin keeps working, but the report says so. */
    @Test
    void aHookOfAMethodThatIsGoneIsReportedAndCostsNothingElse() {
        ClassNode n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "gone", "(" + CI + ")V", INJECT, "flush");
        method(n, "fine", "(I" + CIR + ")V", INJECT, "size");
        Mixin1201.Stats st = run(n);
        assertTrue(isMixin(n));
        assertEquals(1, st.repair.dropped);
        assertTrue(st.droppedSummary().contains(RENDERER + ".flush"), st.droppedSummary());
    }

    /** The mod casts to its accessor interface: the interface stays, only the method without a member goes. */
    @Test
    void anAccessorInterfaceLosesOnlyTheMemberThatIsGone() {
        ClassNode n = mixin(RENDERER, ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        method(n, "getCount", "()I", SP + "gen/Accessor;");
        method(n, "getBuffers", "()I", SP + "gen/Accessor;", "buffers");
        method(n, "callSize", "(I)I", SP + "gen/Invoker;", "size");
        Mixin1201.Stats st = run(n);
        assertTrue(isMixin(n));
        assertTrue(st.droppedClasses.isEmpty());
        assertEquals(List.of("getCount", "callSize"), n.methods.stream().map(m -> m.name).toList());
        assertEquals(1, st.repair.dropped);
        assertTrue(st.droppedSummary().contains(RENDERER + ".buffers"), st.droppedSummary());
    }

    /** Sodium's old package has rows; a class of it without one has no counterpart. Mixin skips the mixin, the report names it. */
    @Test
    void aTargetTheLibraryNoLongerHasIsReported() {
        String old = "me/jellysquid/mods/sodium/client/test/Removed";
        assertNull(LibraryMixinFit1201.goneClass(List.of("some/other/mod/client/Thing"), new Mc1201Hierarchy()));
        Mixin1201.Stats st = run(mixin(old, ACC_PUBLIC));
        assertEquals(1, st.dropped.size());
        assertTrue(st.dropped.get(0).contains(old), st.dropped.toString());
    }

    @Test
    void withoutTheLibraryNothingIsJudged() {
        NativeClasses1201.setJars(List.of());
        ClassNode n = mixin(RENDERER, ACC_PUBLIC);
        method(n, "old", "(I" + CI + ")V", INJECT, "draw");
        assertKept(n);
    }

    /** A wrapper of the call {@code Pages.<call>()} in the screen's constructor. */
    private static MethodNode wrapper(ClassNode n, String injector, String desc, String call, boolean readsThis) {
        MethodNode m = method(n, "hook", desc, injector, "<init>");
        at(m, "L" + PAGES + ";" + call + "()I");
        m.instructions.clear();
        if (readsThis) {
            m.visitVarInsn(ALOAD, 0);
            m.visitInsn(POP);
        }
        m.visitVarInsn(ALOAD, 1);
        m.visitInsn(POP);
        m.visitInsn(desc.endsWith("V") ? RETURN : ICONST_0);
        if (!desc.endsWith("V")) m.visitInsn(IRETURN);
        m.maxStack = 1;
        m.maxLocals = 2;
        return m;
    }

    private static Object hooked(MethodNode m) {
        AnnotationNode a = m.visibleAnnotations.get(0);
        return a.values.get(a.values.indexOf("method") + 1);
    }

    /** Chloride's hook on the first page the settings screen made in its constructor: Embeddium 1.0 makes the pages in a static method. */
    @Test
    void aHookOnACallFollowsItToTheMethodThatMakesItNow() {
        String wrap = EXTRAS + "injector/wrapoperation/WrapOperation;";
        ClassNode n = mixin(SCREEN, ACC_PUBLIC);
        MethodNode m = wrapper(n, wrap, "(" + OPERATION + ")I", "general", false);
        assertKept(n);
        assertEquals(List.of("pages()V"), hooked(m));
        assertEquals(ACC_STATIC, m.access & ACC_STATIC, "a static method takes a static handler");
        assertEquals(0, ((org.objectweb.asm.tree.VarInsnNode) m.instructions.getFirst()).var);
        assertEquals("[pages()V]", NativeClasses1201.answer("native-callers", SCREEN + " L" + PAGES + ";general()I"));
    }

    /** The call is still there, two methods make it, the hook needs the object or is not about the call: it stays where the mod put it. */
    @Test
    void otherwiseTheHookStaysWhereItWas() {
        String wrap = EXTRAS + "injector/wrapoperation/WrapOperation;";
        for (String call : List.of("stay", "both", "nowhere")) {
            ClassNode n = mixin(SCREEN, ACC_PUBLIC);
            assertStays(n, wrapper(n, wrap, "(" + OPERATION + ")I", call, false));
        }
        ClassNode n = mixin(SCREEN, ACC_PUBLIC);
        assertStays(n, wrapper(n, wrap, "(" + OPERATION + ")I", "general", true));
        n = mixin(SCREEN, ACC_PUBLIC);
        assertStays(n, wrapper(n, INJECT, "(" + CI + ")V", "general", false));
    }

    private static void assertStays(ClassNode n, MethodNode m) {
        assertKept(n);
        assertEquals(List.of("<init>"), hooked(m));
        assertEquals(0, m.access & ACC_STATIC);
    }

    private static MethodNode overwrite(String name, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        m.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(SP + "Overwrite;")));
        return m;
    }

    private static MethodNode newForm(String name, String desc, String oldName, String oldDesc) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESTATIC, "x/SuperCalls", "forward", "()Z", false));
        m.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKESPECIAL, "mod/Mixin", oldName, oldDesc, false));
        return m;
    }

    @Test
    void anOverwriteNoClassDeclaresBecomesAnOverrideAndTheRestStays() {
        ClassNode node = new ClassNode();
        node.access = ACC_PUBLIC;
        node.name = "mod/Mixin";
        MethodNode gone = overwrite("canApply", "(I)Z");
        MethodNode old = new MethodNode(ACC_PUBLIC, "pages", "(I)V", null, null);
        MethodNode form = newForm("pages", "()V", "pages", "(I)V");
        MethodNode plain = new MethodNode(ACC_PUBLIC, "isFoil", "()Z", null, null);
        node.methods.addAll(List.of(gone, old, form, plain));
        assertEquals(3, LibraryMixinFit1201.salvageOverwrites(node, List.of(SCREEN)).size());
        assertEquals(List.of(gone, plain), node.methods);
        assertTrue(gone.visibleAnnotations.isEmpty());
        assertNull(LibraryMixinFit1201.misfit(node, List.of(SCREEN)));
    }

    @Test
    void aMixinWithAHookKeepsTheOldJudgement() {
        ClassNode node = new ClassNode();
        node.access = ACC_PUBLIC;
        node.name = "mod/Mixin";
        MethodNode hook = new MethodNode(ACC_PRIVATE, "hook", "()V", null, null);
        hook.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(INJECT)));
        node.methods.addAll(List.of(overwrite("canApply", "(I)Z"), hook));
        assertTrue(LibraryMixinFit1201.salvageOverwrites(node, List.of(SCREEN)).isEmpty());
        assertNotNull(LibraryMixinFit1201.misfit(node, List.of(SCREEN)));
    }
}
