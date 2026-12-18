package org.kylepitcock.legacyconnector.loader.transform;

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
        java.util.Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> peers = new java.util.HashMap<>();
        peers.put("lib/AbstractReg", new org.kylepitcock.legacyconnector.loader.shim.ClassInfo("lib/AbstractReg", "java/lang/Object", List.of(), ACC_PUBLIC));
        peers.put("lib/DisplayPart", new org.kylepitcock.legacyconnector.loader.shim.ClassInfo("lib/DisplayPart", "java/lang/Object", List.of(), ACC_PUBLIC));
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
        m.visitVarInsn(ALOAD, 0);
        m.visitInsn(LCONST_1);
        m.visitFieldInsn(PUTFIELD, SUB, "gone", "J");
        m.visitInsn(RETURN);
        SoftLink1201 s = link(c);
        assertEquals(1, s.apply(c));
        assertEquals(Set.of(SUB + ".gone:J"), s.stats.missingFields);
        boolean lconst = false;
        for (AbstractInsnNode in : m.instructions) {
            assertFalse(in instanceof FieldInsnNode);
            if (in.getOpcode() == LCONST_0) lconst = true;
        }
        assertTrue(lconst);
        assertFalse(has(m, ATHROW, null));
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
}
