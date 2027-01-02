package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The soft link on synthetic classes against a tiny made-up 1.21.1 class tree. */
class SoftLink1201Test implements Opcodes {
    private static final String BASE = "net/minecraft/world/Base";
    private static final String SUB = "net/minecraft/world/Sub";
    private static final String GONE = "net/minecraft/world/Removed";
    private static final String OTHER = "othermod/api/Thing";
    private static final String BUF = "net/minecraft/network/Buf";

    @BeforeAll
    static void index() {
        Mc1201Hierarchy.setMinecraftForTests(Map.of(
                BASE, new String[] {"java/lang/Object"},
                SUB, new String[] {BASE},
                "net/minecraft/world/Wide", new String[] {"java/lang/Object"},
                BUF, new String[] {"io/netty/buffer/ByteBuf"}));
        McMembers1201.setForTests(Map.of(
                BASE, new McMembers1201.Members(Set.of("<init>()V", "present()I", "tick()V"), Set.of("count:I")),
                SUB, new McMembers1201.Members(Set.of("<init>()V", "take(L" + BASE + ";)V"), Set.of()),
                BUF, new McMembers1201.Members(Set.of("<init>()V"), Set.of())));
    }

    @AfterAll
    static void restore() {
        McMembers1201.setForTests(null);
        Mc1201Hierarchy.setMinecraftForTests(null);   // the real tree again: later tests of the same JVM read it
    }

    private static ClassNode cls(String name, String sup) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = sup;
        return n;
    }

    private static MethodNode method(ClassNode n) {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(L" + SUB + ";)V", null, null);
        n.methods.add(m);
        return m;
    }

    private static SoftLink1201 link(ClassNode... nodes) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode n : nodes) h.add(n);
        return new SoftLink1201(List.of(nodes), h);
    }

    private static boolean has(MethodNode m, int opcode, String name) {
        for (AbstractInsnNode in : m.instructions) {
            if (in.getOpcode() == opcode && (name == null || (in instanceof MethodInsnNode mi && mi.name.equals(name)))) return true;
        }
        return false;
    }

    private static ClassNode button(String name) {
        ClassNode b = cls(name, BASE);
        MethodNode m = new MethodNode(ACC_PUBLIC, "renderButton", "()V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, name, "renderBg", "(I)V", false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 2;
        m.maxLocals = 1;
        b.methods.add(m);
        return b;
    }

    @Test
    void aMissingInheritedMethodThatTheJarOverridesIsPutOnTheJarsTopClass() {
        // JourneyMap: Button.renderButton calls this.renderBg (1.19.2 AbstractWidget's hook, gone), the slider subclass overrides it: the call stays
        // virtual and the jar's top class gets the method, whose body is the stand-in; the override's own super call links to it too
        ClassNode b = button("mod/Button");
        ClassNode slider = cls("mod/Slider", "mod/Button");
        MethodNode o = new MethodNode(ACC_PUBLIC, "renderBg", "(I)V", null, null);
        o.instructions.add(new VarInsnNode(ALOAD, 0));
        o.instructions.add(new VarInsnNode(ILOAD, 1));
        o.instructions.add(new MethodInsnNode(INVOKESPECIAL, "mod/Button", "renderBg", "(I)V", false));
        o.instructions.add(new InsnNode(RETURN));
        slider.methods.add(o);
        SoftLink1201 s = link(b, slider);
        assertTrue(s.apply(b) > 0);
        s.apply(slider);
        assertTrue(b.methods.stream().anyMatch(m -> m.name.equals("renderBg") && m.desc.equals("(I)V") && (m.access & ACC_PUBLIC) != 0), "restored on the top class");
        MethodNode rb = b.methods.stream().filter(m -> m.name.equals("renderButton")).findFirst().orElseThrow();
        assertTrue(has(rb, INVOKEVIRTUAL, "renderBg"), "the call stays virtual");
        assertTrue(has(o, INVOKESPECIAL, "renderBg"), "the override's super call stays");
        assertTrue(s.stats.missingMethods.isEmpty(), "nothing left unlinked: " + s.stats.missingMethods);

        // without an override in the jar the call site gets the stand-in, as before
        ClassNode alone = button("mod/Alone");
        SoftLink1201 s2 = link(alone);
        s2.apply(alone);
        MethodNode rb2 = alone.methods.stream().filter(m -> m.name.equals("renderButton")).findFirst().orElseThrow();
        assertFalse(has(rb2, INVOKEVIRTUAL, "renderBg"));
        assertEquals(1, alone.methods.size());

        // the jar's own interface answers it (a default or an abstract method): the call links already and nothing is put on the class, which
        // would shadow the interface's default
        ClassNode i = cls("mod/HasBg", "java/lang/Object");
        i.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        i.methods.add(new MethodNode(ACC_PUBLIC, "renderBg", "(I)V", null, null));
        ClassNode withI = button("mod/WithI");
        withI.interfaces.add("mod/HasBg");
        ClassNode sub = cls("mod/WithISub", "mod/WithI");
        MethodNode so = new MethodNode(ACC_PUBLIC, "renderBg", "(I)V", null, null);
        so.instructions.add(new InsnNode(RETURN));
        sub.methods.add(so);
        SoftLink1201 s3 = link(i, withI, sub);
        s3.apply(withI);
        assertEquals(1, withI.methods.size(), "nothing added");
        assertTrue(has(withI.methods.get(0), INVOKEVIRTUAL, "renderBg"));
    }

    @Test
    void aMethodAnotherJarsMixinAddsToAGameClassLinks() {
        // an add-on calls KubeJS's Player.kjs$getData(), which KubeJS's PlayerMixin declares (no Mixin annotation): the call stays; a member the
        // peer mixin does not add is still missing
        var mixin = new org.kylebeep.legacyconnector.loader.shim.ClassInfo("lib/mixin/BaseMixin", "java/lang/Object", List.of("lib/BaseKJS"), ACC_PUBLIC);
        mixin.mixinTargets = List.of(BASE);
        mixin.mixinMethods = Set.of("kjs$data()Ljava/lang/Object;");
        Mc1201Hierarchy h = new Mc1201Hierarchy().peers(Map.of(mixin.name, mixin));
        ClassNode c = cls("addon/User", "java/lang/Object");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(L" + BASE + ";)V", null, null);
        c.methods.add(m);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, BASE, "kjs$data", "()Ljava/lang/Object;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, BASE, "kjs$other", "()Ljava/lang/Object;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        h.add(c);
        SoftLink1201 s = new SoftLink1201(List.of(c), h);
        s.apply(c);
        assertTrue(has(m, INVOKEVIRTUAL, "kjs$data"));
        assertFalse(has(m, INVOKEVIRTUAL, "kjs$other"));
        assertEquals(Set.of(BASE + ".kjs$other()Ljava/lang/Object;"), s.stats.missingMethods);
    }

    @Test
    void membersInheritedFromAnotherLegacyJarAreNeverJudgedMissing() {
        // GTCEu: GTRegistrate extends its nested Registrate's AbstractRegistrate, which a mixin of GTCEu targets; merequester: a part reads AE2's
        // inherited static MODEL_BASE. The peer records list only the members migration tables name, so neither member is known here: both stay.
        ClassNode sub = cls("mod/GTReg", "lib/AbstractReg");
        ClassNode mixin = cls("mod/mixin/RegMixin", "java/lang/Object");
        mixin.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false).visitArray("value").visit(null, Type.getObjectType("lib/AbstractReg"));
        ClassNode part = cls("mod/Part", "lib/DisplayPart");
        ClassNode c = cls("mod/User2", "java/lang/Object");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(Lmod/GTReg;)V", null, null);
        c.methods.add(m);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode("x"));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "mod/GTReg", "entry", "(Ljava/lang/String;)Ljava/lang/Object;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(GETSTATIC, "mod/Part", "MODEL_BASE", "Ljava/lang/Object;"));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        java.util.Map<String, org.kylebeep.legacyconnector.loader.shim.ClassInfo> peers = new java.util.HashMap<>();
        peers.put("lib/AbstractReg", new org.kylebeep.legacyconnector.loader.shim.ClassInfo("lib/AbstractReg", "java/lang/Object", List.of(), ACC_PUBLIC));
        peers.put("lib/DisplayPart", new org.kylebeep.legacyconnector.loader.shim.ClassInfo("lib/DisplayPart", "java/lang/Object", List.of(), ACC_PUBLIC));
        Mc1201Hierarchy h = new Mc1201Hierarchy().peers(peers);
        for (ClassNode n : List.of(sub, mixin, part, c)) h.add(n);
        new SoftLink1201(List.of(sub, mixin, part, c), h).apply(c);
        assertTrue(has(m, INVOKEVIRTUAL, "entry"), "a mixin-targeted peer class answers unknown, not missing");
        assertTrue(has(m, GETSTATIC, null), "an inherited static field of a peer class stays");
    }

    @Test
    void methodsTheJarsOwnMixinAddsToAGameClassLink() {
        // KubeJS style: a mixin on Sub implements the mod's interface, whose default method the mod calls on a Sub receiver
        ClassNode iface = cls("mod/core/SubKJS", "java/lang/Object");
        iface.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode dflt = new MethodNode(ACC_PUBLIC, "kjs$getId", "()Ljava/lang/String;", null, null);
        dflt.visitInsn(ACONST_NULL);
        dflt.visitInsn(ARETURN);
        iface.methods.add(dflt);
        ClassNode mixin = cls("mod/mixin/SubMixin", "java/lang/Object");
        mixin.interfaces.add(iface.name);
        mixin.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false).visitArray("value").visit(null, Type.getObjectType(SUB));
        MethodNode own = new MethodNode(ACC_PUBLIC, "kjs$self", "()Ljava/lang/Object;", null, null);
        own.visitInsn(ACONST_NULL);
        own.visitInsn(ARETURN);
        mixin.methods.add(own);
        ClassNode c = cls("mod/User", "java/lang/Object");
        MethodNode m = method(c);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, SUB, "kjs$getId", "()Ljava/lang/String;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, SUB, "kjs$self", "()Ljava/lang/Object;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, SUB, "kjs$absent", "()V", false));
        m.instructions.add(new InsnNode(RETURN));
        SoftLink1201 s = link(iface, mixin, c);
        s.apply(c);
        assertTrue(has(m, INVOKEVIRTUAL, "kjs$getId"), "the interface the mixin adds has it");
        assertTrue(has(m, INVOKEVIRTUAL, "kjs$self"), "the mixin declares it");
        assertFalse(has(m, INVOKEVIRTUAL, "kjs$absent"), "nothing adds it");
    }

    @Test
    void handlerOfAMissingEventIsDropped() {
        ClassNode c = cls("mod/H", "java/lang/Object");
        MethodNode h = new MethodNode(ACC_PUBLIC | ACC_STATIC, "onColor", "(L" + GONE + ";)V", null, null);
        h.visitAnnotation("Lnet/neoforged/bus/api/SubscribeEvent;", true);
        h.visitInsn(RETURN);
        c.methods.add(h);
        SoftLink1201 s = link(c);
        assertEquals(1, s.apply(c));
        assertTrue(c.methods.isEmpty());
        assertTrue(s.stats.missingClasses.contains(GONE));
    }

    @Test
    void parameterWidenedToASupertypeStillLinks() {
        ClassNode c = cls("mod/W", "java/lang/Object");
        MethodNode m = method(c);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, SUB, "take", "(L" + SUB + ";)V", false);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        s.apply(c);
        MethodInsnNode call = null;
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode mi && mi.name.equals("take")) call = mi;
        assertEquals("(L" + BASE + ";)V", call.desc);
        assertTrue(s.stats.missingMethods.isEmpty());
    }

    @Test
    void resolvableSymbolsAreNotTouched() {
        ClassNode c = cls("mod/A", "java/lang/Object");
        MethodNode m = method(c);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, SUB, "present", "()I", false); // inherited from Base
        m.visitInsn(POP);
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, SUB, "count", "I"); // inherited field
        m.visitInsn(POP);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, SUB, "hashCode", "()I", false); // Object's
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertEquals(0, s.apply(c));
        assertEquals(0, s.stats.symbols());
        assertFalse(has(m, ATHROW, null));
    }

    @Test
    void aMissingClassOfTheLoaderIsReportedWhereTheLoaderCanBeSeen() {
        var before = SoftLink1201.platform;
        try {
            ClassNode c = cls("mod/L", "java/lang/Object");
            MethodNode m = method(c);
            m.visitMethodInsn(INVOKESTATIC, "net/neoforged/fml/Gone", "run", "()V", false);
            m.visitMethodInsn(INVOKESTATIC, "net/neoforged/fml/ModList", "get", "()V", false);
            m.visitInsn(RETURN);
            // no loader in sight: nothing is judged
            SoftLink1201.platform = n -> false;
            assertEquals(0, link(c).apply(c));
            SoftLink1201.platform = n -> !n.equals("net/neoforged/fml/Gone");
            SoftLink1201 s = link(c);
            s.apply(c);
            assertEquals(Set.of("net/neoforged/fml/Gone"), s.stats.missingClasses);
            assertTrue(has(m, INVOKESTATIC, "get"));
        } finally {
            SoftLink1201.platform = before;
        }
    }

    @Test
    void missingMethodThrowsOnlyWhenExecuted() {
        ClassNode c = cls("mod/B", "java/lang/Object");
        MethodNode m = method(c);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, SUB, "removed", "(I)V", false);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertEquals(1, s.apply(c)); // frames are kept: the stand-in leaves the stack as the call did
        assertEquals(Set.of(SUB + ".removed(I)V"), s.stats.missingMethods);
        assertFalse(has(m, INVOKEVIRTUAL, "removed"));
        assertTrue(has(m, INVOKESTATIC, "noop")); // a void member answers nothing
        assertTrue(has(m, POP, null));
        assertTrue(s.stats.lines().get(0).contains("Soft link: method"));
    }

    @Test
    void fluentMissingMethodReturnsTheReceiver() {
        ClassNode c = cls("mod/F", SUB);
        MethodNode m = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        c.methods.add(m);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESPECIAL, SUB, "<init>", "()V", false);
        m.visitVarInsn(ALOAD, 0);
        m.visitInsn(ICONST_1);
        m.visitMethodInsn(INVOKEVIRTUAL, "mod/F", "addThing", "(I)L" + BASE + ";", false); // builder style, answers a supertype of the receiver
        m.visitInsn(POP);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, SUB, "setFlag", "(Z)V", false); // void, called during construction
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertEquals(1, s.apply(c));
        assertEquals(2, s.stats.missingMethods.size());
        assertFalse(has(m, INVOKESTATIC, "fail"));
        assertTrue(has(m, INVOKESTATIC, "note"));
        assertFalse(has(m, ATHROW, null));
    }

    @Test
    void missingQueryAnswersAnEmptyMapAndIsOnTheLoadPath() {
        ClassNode c = cls("mod/Q", "java/lang/Object");
        c.visibleAnnotations = new java.util.ArrayList<>();
        c.visibleAnnotations.add(new org.objectweb.asm.tree.AnnotationNode("Lnet/neoforged/fml/common/Mod;"));
        MethodNode m = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        c.methods.add(m);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, SUB, "getValues", "()Ljava/util/Map;", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        s.apply(c);
        assertTrue(has(m, INVOKESTATIC, "defaulted"));
        assertTrue(has(m, INVOKESTATIC, "emptyMap"));
        assertFalse(has(m, INVOKESTATIC, "fail"));
        assertEquals(Set.of(SUB + ".getValues()Ljava/util/Map;"), LoadPath1201.onLoadPath(java.util.List.of(c), s.holders).stream().collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void missingFactoryOutsideConstructionStillThrows() {
        ClassNode c = cls("mod/G", "java/lang/Object");
        MethodNode m = method(c);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, SUB, "createThing", "(Z)Lmod/G;", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        // the argument is missing on purpose: only the policy is checked
        SoftLink1201 s = link(c);
        s.apply(c);
        assertTrue(has(m, INVOKESTATIC, "fail"));
    }

    @Test
    void missingFieldReadsTheDefault() {
        ClassNode c = cls("mod/C", "java/lang/Object");
        MethodNode m = method(c);
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, SUB, "gone", "J");
        m.visitInsn(POP2);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertEquals(1, s.apply(c));
        assertEquals(Set.of(SUB + ".gone:J"), s.stats.missingFields);
        assertTrue(has(m, INVOKESTATIC, "fieldDefaulted"), "counted and named in the log");
        boolean lconst = false;
        for (AbstractInsnNode in : m.instructions) {
            assertFalse(in instanceof FieldInsnNode);
            if (in.getOpcode() == LCONST_0) lconst = true;
        }
        assertTrue(lconst);
        assertFalse(has(m, ATHROW, null));
        assertFalse(has(m, INVOKESTATIC, "fieldGetJ"), "a field the mod never writes reads the plain default");
    }

    @Test
    void missingFieldTheModWritesKeepsItsValueInTheSideStore() {
        // a screen's layout field 1.21.1 dropped (TitleScreen.copyrightX): set in init(), read in render(); the read gave 0 before
        ClassNode c = cls("mod/W", "java/lang/Object");
        MethodNode m = method(c);
        m.visitVarInsn(ALOAD, 0);
        m.visitInsn(LCONST_1);
        m.visitFieldInsn(PUTFIELD, SUB, "gone", "J");
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, SUB, "gone", "J");
        m.visitInsn(POP2);
        m.visitLdcInsn("x");
        m.visitFieldInsn(PUTSTATIC, SUB, "label", "Ljava/lang/String;");
        m.visitFieldInsn(GETSTATIC, SUB, "label", "Ljava/lang/String;");
        m.visitInsn(POP);
        m.visitInsn(DCONST_1);
        m.visitFieldInsn(PUTSTATIC, SUB, "scale", "D");
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertTrue(s.apply(c) > 0);
        assertEquals(Set.of(SUB + ".gone:J", SUB + ".label:Ljava/lang/String;", SUB + ".scale:D"), s.stats.missingFields);
        for (AbstractInsnNode in : m.instructions) assertFalse(in instanceof FieldInsnNode);
        for (String call : new String[] {"fieldSetJ", "fieldGetJ", "fieldSetL", "fieldGetL", "fieldSetD"}) assertTrue(has(m, INVOKESTATIC, call), call);
        assertTrue(s.stats.lines().stream().anyMatch(l -> l.contains("gone") && l.contains("side store")), String.valueOf(s.stats.lines()));
        // the operand stack still adds up (wide values, the static slot's receiver under the value)
        m.maxStack = 8;
        m.maxLocals = Math.max(m.maxLocals, 1);
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                .analyze(c.name, m));
    }

    @Test
    void missingArrayFieldReadsAnEmptyArray() {
        // 1.18.2's ToastComponent.visible (an array, a List since 1.20): the mod's clear() ran Arrays.fill(visible, null) and threw on null
        ClassNode c = cls("mod/A", "java/lang/Object");
        MethodNode m = method(c);
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, SUB, "visible", "[Lnet/minecraft/world/Base;");
        m.visitInsn(POP);
        m.visitFieldInsn(GETSTATIC, SUB, "counts", "[I");
        m.visitInsn(POP);
        m.visitFieldInsn(GETSTATIC, SUB, "grid", "[[Ljava/lang/String;");
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertTrue(s.apply(c) > 0);
        java.util.List<String> made = new java.util.ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            assertFalse(in instanceof FieldInsnNode);
            assertFalse(in.getOpcode() == ACONST_NULL);
            if (in instanceof org.objectweb.asm.tree.TypeInsnNode t && t.getOpcode() == ANEWARRAY) made.add(t.desc);
            if (in instanceof org.objectweb.asm.tree.IntInsnNode i && i.getOpcode() == NEWARRAY) made.add("T" + i.operand);
        }
        assertEquals(java.util.List.of(BASE, "T" + T_INT, "[Ljava/lang/String;"), made);
    }

    @Test
    void tagConstantOfAMissingClassIsAKeyNotNull() {
        // a library's tag holder class its native build renamed: ItemStack.is(null) threw in the mod's right-click handler
        String tag = "Lnet/minecraft/tags/TagKey;";
        ClassNode c = cls("mod/T", "java/lang/Object");
        MethodNode m = method(c);
        m.visitFieldInsn(GETSTATIC, GONE, "TOOLS_KNIVES", tag);
        m.visitInsn(POP);
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, SUB, "goneTag", tag);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertTrue(s.apply(c) > 0);
        int calls = 0;
        for (AbstractInsnNode in : m.instructions) {
            assertFalse(in instanceof FieldInsnNode);
            assertFalse(in.getOpcode() == ACONST_NULL);
            if (in instanceof MethodInsnNode mi && mi.name.equals("missingTag")) {
                assertEquals("(Ljava/lang/String;Ljava/lang/String;)" + tag, mi.desc);
                calls++;
            }
        }
        assertEquals(2, calls);
    }

    @Test
    void missingClassIsStubbed() {
        ClassNode c = cls("mod/D", "java/lang/Object");
        c.interfaces.add("net/minecraft/world/RemovedIface");
        MethodNode m = method(c);
        m.visitTypeInsn(NEW, GONE);
        m.visitInsn(DUP);
        m.visitMethodInsn(INVOKESPECIAL, GONE, "<init>", "()V", false);
        m.visitInsn(POP);
        m.visitVarInsn(ALOAD, 0);
        m.visitTypeInsn(INSTANCEOF, GONE);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertTrue(s.apply(c) > 0);
        assertTrue(c.interfaces.isEmpty());
        assertTrue(s.stats.missingClasses.containsAll(Set.of(GONE, "net/minecraft/world/RemovedIface")));
        for (AbstractInsnNode in : m.instructions) assertFalse(in instanceof TypeInsnNode t && (t.getOpcode() == INSTANCEOF || t.getOpcode() == NEW));
        assertFalse(has(m, INVOKESPECIAL, "<init>"));
    }

    @Test
    void missingSuperclassIsReportedNotReplaced() {
        ClassNode c = cls("mod/S", GONE);
        MethodNode ctor = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        c.methods.add(ctor);
        ctor.visitVarInsn(ALOAD, 0);
        ctor.visitMethodInsn(INVOKESPECIAL, GONE, "<init>", "()V", false);
        ctor.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertEquals(2, s.apply(c)); // the constructor call on this cannot be skipped: it throws, the class needs its frames computed again
        assertEquals(GONE, c.superName);
        assertEquals(1, s.unfixable.size());
        assertTrue(has(ctor, ATHROW, null));
    }

    @Test
    void superConstructorWithAnotherSignatureThrows() {
        ClassNode c = cls("mod/T", BASE);
        MethodNode ctor = new MethodNode(ACC_PUBLIC, "<init>", "(I)V", null, null);
        c.methods.add(ctor);
        ctor.visitVarInsn(ALOAD, 0);
        ctor.visitVarInsn(ILOAD, 1);
        ctor.visitMethodInsn(INVOKESPECIAL, BASE, "<init>", "(I)V", false);
        ctor.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertEquals(2, s.apply(c));
        assertEquals(Set.of(BASE + ".<init>(I)V"), s.stats.missingMethods);
        assertTrue(has(ctor, ATHROW, null));
    }

    @Test
    void referencesOutsideTheHostAreLeftAlone() {
        ClassNode c = cls("mod/E", "java/lang/Object");
        MethodNode m = method(c);
        m.visitTypeInsn(NEW, OTHER); // another mod: maybe present, never ours to judge
        m.visitInsn(DUP);
        m.visitMethodInsn(INVOKESPECIAL, OTHER, "<init>", "()V", false);
        m.visitInsn(POP);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, "java/util/List", "size", "()I", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertEquals(0, s.apply(c));
    }

    @Test
    void modClassWithForeignSuperIsNotJudged() {
        ClassNode c = cls("mod/F", OTHER);
        MethodNode m = method(c);
        m.access = ACC_PUBLIC;
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, "mod/F", "fromOtherMod", "()V", false);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertEquals(0, s.apply(c));
    }

    @Test
    void catchOfMissingClassIsDropped() {
        ClassNode c = cls("mod/G", "java/lang/Object");
        MethodNode m = method(c);
        var start = new org.objectweb.asm.Label();
        var end = new org.objectweb.asm.Label();
        var handler = new org.objectweb.asm.Label();
        m.visitTryCatchBlock(start, end, handler, GONE);
        m.visitLabel(start);
        m.visitInsn(NOP);
        m.visitLabel(end);
        m.visitInsn(RETURN);
        m.visitLabel(handler);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertEquals(1, s.apply(c));
        assertTrue(m.tryCatchBlocks.isEmpty());
    }

    /**
     * ATM9 (Ars Elemental): {@code EFFECTS.register("venom", VenomEffect::new)} in a registry class's static initialiser, VenomEffect unloadable. The method
     * reference is still made (the class initialiser runs); only calling the supplier fails.
     */
    @Test
    void methodReferenceToAMissingClassFailsOnlyWhenCalled() throws Exception {
        ClassNode c = cls("mod/Lazy", "java/lang/Object");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "make", "()Ljava/util/function/Supplier;", null, null);
        c.methods.add(m);
        Handle bsm = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
                        + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        m.visitInvokeDynamicInsn("get", "()Ljava/util/function/Supplier;", bsm, Type.getType("()Ljava/lang/Object;"),
                new Handle(H_NEWINVOKESPECIAL, GONE, "<init>", "()V", false), Type.getType("()L" + GONE + ";"));
        m.visitInsn(ARETURN);
        SoftLink1201 s = link(c);
        assertEquals(1, s.apply(c));
        assertTrue(s.stats.missingClasses.contains(GONE));
        InvokeDynamicInsnNode indy = null;
        for (AbstractInsnNode in : m.instructions) if (in instanceof InvokeDynamicInsnNode i) indy = i;
        assertTrue(indy != null, "the lambda is still made");
        Handle target = (Handle) indy.bsmArgs[1];
        assertEquals("mod/Lazy", target.getOwner());
        assertEquals(Type.getType("()Ljava/lang/Object;"), indy.bsmArgs[2]);
        assertTrue(c.methods.stream().anyMatch(x -> x.name.equals(target.getName()) && x.desc.equals(target.getDesc())));

        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_FRAMES);
        c.accept(w);
        byte[] bytes = w.toByteArray();
        Class<?> k = new ClassLoader(getClass().getClassLoader()) {
            Class<?> define() {
                return defineClass("mod.Lazy", bytes, 0, bytes.length);
            }
        }.define();
        java.util.function.Supplier<?> supplier = (java.util.function.Supplier<?>) k.getMethod("make").invoke(null);
        // the stand-in body calls the runtime's fail(), which only the game has: reaching it proves the call, not the creation, fails
        assertThrows(NoClassDefFoundError.class, supplier::get);
    }

    @Test
    void ldcOfMissingClassThrows() {
        ClassNode c = cls("mod/H", "java/lang/Object");
        MethodNode m = method(c);
        m.visitLdcInsn(Type.getObjectType(GONE));
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertEquals(1, s.apply(c));
        for (AbstractInsnNode in : m.instructions) assertFalse(in instanceof LdcInsnNode l && l.cst instanceof Type);
    }

    /** Issue 302: a mixin handler's call that does not link (a changed return type) used to be skipped by the soft link and threw NoSuchMethodError on every use. */
    @Test
    void mixinHandlerBodiesAreSoftLinkedAndReported() {
        ClassNode c = cls("mod/mixin/HandlerMixin", "java/lang/Object");
        c.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        MethodNode m = method(c);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, SUB, "gone", "()I", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertEquals(1, s.apply(c), "the class is no longer skipped");
        assertFalse(has(m, INVOKEVIRTUAL, "gone"), "the call became a stand-in");
        assertTrue(s.stats.missingMethods.contains(SUB + ".gone()I"));
        assertTrue(s.stats.mixinSymbols.contains("method " + SUB + ".gone()I"), "kept apart for the report");
    }

    /**
     * A game class extending a library class the index does not hold ({@code FriendlyByteBuf extends ByteBuf}): a member whose signature names a game
     * type cannot be the library's, so it is judged missing; one that names none may be the library's and is left alone.
     */
    @Test
    void gameTypedMemberPastALibrarySuperIsMissing() {
        ClassNode c = cls("mod/N", "java/lang/Object");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(L" + BUF + ";)V", null, null);
        c.methods.add(m);
        m.visitVarInsn(ALOAD, 0);
        m.visitInsn(ACONST_NULL);
        m.visitMethodInsn(INVOKEVIRTUAL, BUF, "readOld", "(L" + BASE + ";)V", false);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, BUF, "readInt", "()I", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        s.apply(c);
        assertTrue(s.stats.missingMethods.stream().anyMatch(x -> x.contains("readOld")), String.valueOf(s.stats.missingMethods));
        assertTrue(s.stats.missingMethods.stream().noneMatch(x -> x.contains("readInt")), String.valueOf(s.stats.missingMethods));
        assertTrue(has(m, INVOKEVIRTUAL, "readInt"));
    }

    @Test
    void mixinInjectorWithThrowingStandInIsDropped() {
        ClassNode c = cls("mod/mixin/BrokenInjectorMixin", "java/lang/Object");
        c.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        MethodNode m = method(c);
        m.visitAnnotation("Lorg/spongepowered/asm/mixin/injection/Inject;", false);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, SUB, "gone", "()I", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertEquals(1, s.apply(c));
        assertFalse(c.methods.contains(m), "injector with throwing SoftLink stand-in should be dropped");
        assertTrue(s.stats.mixinSymbols.contains("method " + SUB + ".gone()I"), "missing symbol still reported");
    }

    @Test
    void aShimFacadeAboveAModClassDoesNotHideAMissingInheritedMethod() {
        // a 1.19.2 boss implements the shim's INBTSerializable facade and calls the removed createLootContext on itself: the facade is known
        // (its own method links), so the inherited call is missing and is stubbed, instead of staying and failing with NoSuchMethodError
        String facade = "legacyconnector/v1_20_1/net/minecraftforge/common/util/INBTSerializable";
        ClassNode boss = cls("mod/Boss", BASE);
        boss.interfaces.add(facade);
        MethodNode m = new MethodNode(ACC_PUBLIC, "die", "()V", null, null);
        boss.methods.add(m);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "mod/Boss", "createLootContext", "()Ljava/lang/Object;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "mod/Boss", "serializeNBT", "()Ljava/lang/Object;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        var info = new org.kylebeep.legacyconnector.loader.shim.ClassInfo(facade, "java/lang/Object", List.of(), ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        info.methods.put("serializeNBT()Ljava/lang/Object;", ACC_PUBLIC | ACC_ABSTRACT);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(boss);
        SoftLink1201 s = new SoftLink1201(List.of(boss), h).shim(new org.kylebeep.legacyconnector.loader.shim.ShimIndex(Map.of(facade, info)));
        s.apply(boss);
        assertFalse(has(m, INVOKEVIRTUAL, "createLootContext"), "the missing inherited method is stubbed");
        assertTrue(has(m, INVOKEVIRTUAL, "serializeNBT"), "the facade's own method links");
        assertTrue(s.stats.missingMethods.contains("mod/Boss.createLootContext()Ljava/lang/Object;"));
    }

    /** The same for an interface the translation itself adds to a class (1.17's Goals1171$EveryTick on every older task): the shim index holds those too. */
    @Test
    void aMarkerOfTheLayerDoesNotHideAMissingInheritedMethod() {
        String marker = "org/kylebeep/legacyconnector/v1_17_1/migrate/Goals1171$EveryTick";
        assertTrue(Mc1201Tables.markerInterfaces().contains(marker), "the index generator is given this one");
        ClassNode task = cls("mod/Task", BASE);
        task.interfaces.add(marker);
        MethodNode m = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        task.methods.add(m);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, BASE, "<init>", "()V", false));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "mod/Task", "removedSetter", "(I)V", false));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "mod/Task", "tick", "()V", false));
        m.instructions.add(new InsnNode(RETURN));
        var info = new org.kylebeep.legacyconnector.loader.shim.ClassInfo(marker, "java/lang/Object", List.of(), ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(task);
        SoftLink1201 s = new SoftLink1201(List.of(task), h).shim(new org.kylebeep.legacyconnector.loader.shim.ShimIndex(Map.of(marker, info)));
        s.apply(task);
        assertFalse(has(m, INVOKEVIRTUAL, "removedSetter"), "the missing inherited method is stubbed");
        assertTrue(has(m, INVOKEVIRTUAL, "tick"), "the game's own method links");
        assertTrue(s.stats.missingMethods.contains("mod/Task.removedSetter(I)V"));
    }

    /** Each stubbed symbol keeps the methods that refer to it (and the class, for an interface it drops): the gap report judges them; the sets stay whole. */
    @Test
    void theSitesOfEveryStandInAreRecorded() {
        ClassNode n = cls("mod/Gen", "java/lang/Object");
        n.interfaces.add(GONE);
        for (String name : List.of("build", "tick")) {
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, name, "(L" + BASE + ";)V", null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, BASE, "absent", "()V", false));
            m.instructions.add(new InsnNode(RETURN));
            m.maxStack = 1;
            m.maxLocals = 1;
            n.methods.add(m);
        }
        ClassNode other = cls("mod/Other", "java/lang/Object");
        MethodNode o = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(L" + BASE + ";)V", null, null);
        o.instructions.add(new VarInsnNode(ALOAD, 0));
        o.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, BASE, "alsoAbsent", "()V", false));
        o.instructions.add(new InsnNode(RETURN));
        o.maxStack = 1;
        o.maxLocals = 1;
        other.methods.add(o);
        SoftLink1201 s = link(n, other);
        s.apply(other);
        s.apply(n);
        assertEquals(Set.of("mod/Gen.build(L" + BASE + ";)V", "mod/Gen.tick(L" + BASE + ";)V"), s.stats.symbolSites.get("method " + BASE + ".absent()V"));
        assertEquals(Set.of("mod/Other.run(L" + BASE + ";)V"), s.stats.symbolSites.get("method " + BASE + ".alsoAbsent()V"));
        assertEquals(Set.of("mod/Gen.<class>"), s.stats.symbolSites.get("class " + GONE));
        assertEquals(Set.of(BASE + ".absent()V", BASE + ".alsoAbsent()V"), s.stats.missingMethods);
        assertTrue(s.stats.missingClasses.contains(GONE));
    }

    @Test
    void aMissingMethodWhoseSuperCallsATableRowAnswersGetsThatBodyQuietly() {
        // JEI's GuiIconButton calls this.renderBg (1.19.2 AbstractWidget's empty hook) without overriding it: the @special row's helper is the body
        Mc1201Tables t = new Mc1201Tables();
        t.calls.put(BASE + ".renderBg(I)V@special", new Mc1201Tables.Call(BASE, "renderBg", "(I)V@special", "helpers/Hooks", "renderBg", null));
        ClassNode alone = button("mod/QuietButton");
        SoftLink1201 s = link(alone).tables(t);
        s.apply(alone);
        MethodNode rb = alone.methods.stream().filter(m -> m.name.equals("renderButton")).findFirst().orElseThrow();
        MethodInsnNode hook = null;
        for (AbstractInsnNode in : rb.instructions) if (in instanceof MethodInsnNode mi && mi.owner.equals("helpers/Hooks")) hook = mi;
        assertTrue(hook != null && hook.getOpcode() == INVOKESTATIC, "the call is the row's body");
        assertEquals("(L" + BASE + ";I)V", hook.desc);
        assertTrue(s.stats.missingMethods.isEmpty(), "not reported as a gap: " + s.stats.missingMethods);
        for (AbstractInsnNode in : rb.instructions) {
            assertFalse(in instanceof MethodInsnNode mi && mi.owner.equals(SoftLink1201.RUNTIME), "no reporting stand-in");
        }
        // with an override in the jar the dispatch is restored and its body is the row's helper as well
        ClassNode b = button("mod/Button2");
        ClassNode slider = cls("mod/Slider2", "mod/Button2");
        MethodNode o = new MethodNode(ACC_PUBLIC, "renderBg", "(I)V", null, null);
        o.instructions.add(new InsnNode(RETURN));
        slider.methods.add(o);
        SoftLink1201 s2 = link(b, slider).tables(t);
        s2.apply(b);
        MethodNode restored = b.methods.stream().filter(m -> m.name.equals("renderBg")).findFirst().orElseThrow();
        boolean viaHook = false;
        for (AbstractInsnNode in : restored.instructions) if (in instanceof MethodInsnNode mi && mi.owner.equals("helpers/Hooks")) viaHook = true;
        assertTrue(viaHook, "the restored method's body is the row's helper");
        MethodNode rb2 = b.methods.stream().filter(m -> m.name.equals("renderButton")).findFirst().orElseThrow();
        assertTrue(has(rb2, INVOKEVIRTUAL, "renderBg"), "the call stays virtual");
    }

    /** A field kept in the side store has its sites recorded too: the write in one method, the read in another (the gap report judges both). */
    @Test
    void theSitesOfAStoredFieldAreRecorded() {
        ClassNode c = cls("mod/Screen", "java/lang/Object");
        MethodNode init = new MethodNode(ACC_PUBLIC | ACC_STATIC, "init", "(L" + SUB + ";)V", null, null);
        init.visitVarInsn(ALOAD, 0);
        init.visitInsn(ICONST_1);
        init.visitFieldInsn(PUTFIELD, SUB, "layoutX", "I");
        init.visitInsn(RETURN);
        c.methods.add(init);
        MethodNode render = new MethodNode(ACC_PUBLIC | ACC_STATIC, "render", "(L" + SUB + ";)I", null, null);
        render.visitVarInsn(ALOAD, 0);
        render.visitFieldInsn(GETFIELD, SUB, "layoutX", "I");
        render.visitInsn(IRETURN);
        c.methods.add(render);
        SoftLink1201 s = link(c);
        s.apply(c);
        assertTrue(has(init, INVOKESTATIC, "fieldSetI") && has(render, INVOKESTATIC, "fieldGetI"), "both sites go through the side store");
        assertEquals(Set.of("mod/Screen.init(L" + SUB + ";)V", "mod/Screen.render(L" + SUB + ";)I"), s.stats.symbolSites.get("field " + SUB + ".layoutX:I"));
        assertEquals(Set.of(SUB + ".layoutX:I"), s.stats.missingFields);
    }

    @Test
    void aFailingStatementOfAMixinsStaticInitializerIsLeftOutAlone() throws Exception {
        // Copycats' CatMixin: puts a texture into a map 1.21.1 no longer has (read as null), then makes a value of its own
        ClassNode c = cls("mod/mixin/StaticMixin", "java/lang/Object");
        c.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        c.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE | ACC_STATIC | ACC_FINAL, "OWN", "Ljava/lang/Object;", null, null));
        c.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE | ACC_STATIC | ACC_FINAL, "SCREEN", "Ljava/lang/Object;", null, null));
        c.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PUBLIC | ACC_STATIC | ACC_FINAL, "LAST", "Ljava/lang/String;", null, null));
        MethodNode init = new MethodNode(ACC_STATIC, "<clinit>", "()V", null, null);
        c.methods.add(init);
        init.visitInsn(ACONST_NULL);
        init.visitLdcInsn("key");
        init.visitLdcInsn("texture");
        init.visitMethodInsn(INVOKEINTERFACE, "java/util/Map", "put", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", true);
        init.visitInsn(POP);
        // Drippy's MixinLoadingOverlay: an object whose class cannot be made here
        init.visitTypeInsn(NEW, GONE);
        init.visitInsn(DUP);
        init.visitMethodInsn(INVOKESPECIAL, GONE, "<init>", "()V", false);
        init.visitFieldInsn(PUTSTATIC, c.name, "SCREEN", "Ljava/lang/Object;");
        init.visitLdcInsn("made");
        init.visitFieldInsn(PUTSTATIC, c.name, "LAST", "Ljava/lang/String;");
        init.visitInsn(RETURN);
        init.maxStack = 3;
        link(c).apply(c);
        assertEquals(4, c.methods.size(), "the put, the object that cannot be made, and the null it leaves");
        assertTrue((c.fields.get(0).access & ACC_FINAL) != 0 && (c.fields.get(2).access & ACC_FINAL) != 0, "only a field written from a guard is no longer final");
        assertTrue((c.fields.get(1).access & ACC_FINAL) == 0);

        // it runs: the class loads, the failures are reported (the object fails twice: at its new and at its constructor), the last value is there
        ClassNode runtime = cls(SoftLink1201.RUNTIME, "java/lang/Object");
        MethodNode failed = new MethodNode(ACC_PUBLIC | ACC_STATIC, "initFailed", "(Ljava/lang/Throwable;Ljava/lang/String;)V", null, null);
        failed.visitLdcInsn("lc.test.initFailed");
        failed.visitLdcInsn("lc.test.initFailed");
        failed.visitLdcInsn("");
        failed.visitMethodInsn(INVOKESTATIC, "java/lang/System", "getProperty", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false);
        failed.visitLdcInsn("x");
        failed.visitMethodInsn(INVOKEVIRTUAL, "java/lang/String", "concat", "(Ljava/lang/String;)Ljava/lang/String;", false);
        failed.visitMethodInsn(INVOKESTATIC, "java/lang/System", "setProperty", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false);
        failed.visitInsn(POP);
        failed.visitInsn(RETURN);
        runtime.methods.add(failed);
        MethodNode fail = new MethodNode(ACC_PUBLIC | ACC_STATIC, "fail", "(Ljava/lang/String;)V", null, null);
        fail.visitTypeInsn(NEW, "java/lang/IllegalStateException");
        fail.visitInsn(DUP);
        fail.visitMethodInsn(INVOKESPECIAL, "java/lang/IllegalStateException", "<init>", "()V", false);
        fail.visitInsn(ATHROW);
        runtime.methods.add(fail);
        ClassLoader loader = new ClassLoader(null) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                for (ClassNode n : List.of(c, runtime)) if (n.name.replace('/', '.').equals(name)) {
                    org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
                    n.accept(w);
                    return defineClass(name, w.toByteArray(), 0, w.toByteArray().length);
                }
                throw new ClassNotFoundException(name);
            }
        };
        try {
            assertEquals("made", Class.forName("mod.mixin.StaticMixin", true, loader).getField("LAST").get(null));
            assertEquals("xxx", System.getProperty("lc.test.initFailed"));
        } finally {
            System.clearProperty("lc.test.initFailed");
        }
    }
}
