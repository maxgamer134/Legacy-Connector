package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/** {@link MixinsInPlace1710}: what of a 1.7.10 mixin on a game class is applied to the layer's class, and that everything else is named. */
public class MixinsInPlace1710Test implements Opcodes {
    private static final String M = "Lorg/spongepowered/asm/mixin/", X = "Lcom/llamalad7/mixinextras/injector/";
    private static final String CI = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";
    private static final String COW = "legacyconnector/v1_7_10/net/minecraft/entity/passive/EntityCow", MIXIN = "mod/mixins/CowMixin", CONFIG = "mixins.mod.json";

    private static final String NBT = "Llegacyconnector/v1_7_10/net/minecraft/nbt/NBTTagCompound;";

    private final ClassNode mixin = new ClassNode();
    private final LegacyJar jar = new LegacyJar(Path.of("mod.jar"));
    private final MixinsInPlace1710.Result result = new MixinsInPlace1710.Result();
    private MixinQueue.Decisions own;
    private LostMixins told;
    private String extra = "";
    private boolean secondConstructor;
    /** The mod's classes beside the mixin. */
    private final Map<String, ClassNode> others = new HashMap<>();

    {
        jar.version = LegacyVersion.V1_7_10;
        jar.mixinConfigsAlways.add(CONFIG);
        mixin.version = V1_8;
        mixin.access = ACC_PUBLIC;
        mixin.name = MIXIN;
        mixin.superName = "java/lang/Object";
        mixin.invisibleAnnotations = new ArrayList<>(List.of(annotation(M + "Mixin;", "value", new ArrayList<>(List.of(Type.getObjectType(COW))))));
    }

    private static AnnotationNode annotation(String desc, Object... values) {
        AnnotationNode a = new AnnotationNode(desc);
        a.values = new ArrayList<>(List.of(values));
        return a;
    }

    private static AnnotationNode at(String point, Object... more) {
        AnnotationNode a = annotation(M + "injection/At;", "value", point);
        a.values.addAll(List.of(more));
        return a;
    }

    private static AnnotationNode on(String desc, String method, Object at) {
        return annotation(desc, "method", new ArrayList<>(List.of(method)), "at", at);
    }

    private MethodNode method(int access, String name, String desc, AnnotationNode a) {
        MethodNode m = new MethodNode(access, name, desc, null, null);
        if (a != null) m.visibleAnnotations = new ArrayList<>(List.of(a));
        mixin.methods.add(m);
        return m;
    }

    /** A handler that gives back its first parameter, or nothing. */
    private MethodNode handler(String name, String desc, AnnotationNode a) {
        MethodNode m = method(ACC_PRIVATE, name, desc, a);
        Type result = Type.getReturnType(desc);
        if (result.getSort() != Type.VOID) m.visitVarInsn(result.getOpcode(ILOAD), 1);
        m.visitInsn(result.getOpcode(IRETURN));
        m.visitMaxs(2, 1 + (Type.getArgumentsAndReturnSizes(desc) >> 2));
        return m;
    }

    private List<String> apply() {
        ClassInfo object = new ClassInfo("java/lang/Object", null, List.of(), ACC_PUBLIC), cow = new ClassInfo(COW, "java/lang/Object", List.of(), ACC_PUBLIC);
        for (String m : List.of("<init>()V", "getLivingSound()Ljava/lang/String;", "getMaxSafePointTries()I", "heal(F)V", "interact(I)Z", "interact(J)Z", "<clinit>()V")) cow.methods.put(m, ACC_PUBLIC);
        cow.methods.put("count()I", ACC_PUBLIC | ACC_STATIC);
        cow.fields.put("udder:Ljava/lang/Object;", ACC_PUBLIC);
        cow.methods.put("readFromNBT(" + NBT + ")V", ACC_PUBLIC);
        cow.methods.put("writeToNBT(" + NBT + ")V", ACC_PUBLIC);
        if (secondConstructor) cow.methods.put("<init>(I)V", ACC_PUBLIC);
        cow.methods.put("feed()V", ACC_PUBLIC | ACC_ABSTRACT);
        cow.fields.put("milk:I", ACC_PUBLIC);
        Hierarchy h = new Hierarchy(new ShimIndex(new HashMap<>(Map.of("java/lang/Object", object, COW, cow))), null, Map.of(), LegacyVersion.V1_7_10);
        h.addLocal(ClassInfo.of(mixin));
        h.addLocal(new ClassInfo("mod/Hook", "java/lang/Object", List.of(), ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT));
        for (ClassNode c : others.values()) h.addLocal(ClassInfo.of(c));
        Map<String, byte[]> files = new HashMap<>();
        files.put(CONFIG, ("{" + extra + "\"package\":\"mod.mixins\",\"mixins\":[\"CowMixin\"]}").getBytes(StandardCharsets.UTF_8));
        Set<String> reduced = new HashSet<>();
        Map<String, ClassNode> nodes = new HashMap<>(others);
        nodes.put(MIXIN, mixin);
        told = new LostMixins("cows (cows.jar)", nodes.values());
        LegacyMixinConfigs.apply(jar, files, nodes, h, new HashSet<>(), UnaryOperator.identity(), LegacyModSet.of(id -> false, List.of(), "1.7.10"), own, reduced, result);
        // (a class whose changes were all taken back at the end stays in the config and changes nothing)
        if (!result.applied.isEmpty()) assertTrue(reduced.contains(MIXIN), "a changed mixin class is written anew");
        assertEquals(reduced.contains(MIXIN), !jar.mixinConfigResources.isEmpty());
        return VanillaMixinHooks.finish(List.of(), new HashMap<>(), Set.of(), UnaryOperator.identity(), new LinkReport(), Set.of("net/minecraft/A.a()V#head"), result, Map.of(), told, c -> false);
    }

    private void assertApplied(String... names) {
        Set<String> expected = new TreeSet<>();
        for (String n : names) expected.add(MIXIN + "." + n);
        assertEquals(expected, result.applied, result.lost.toString());
    }

    @Test
    void wholeMethodsStartsReturnsAndArgumentsAreApplied() {
        MethodNode sound = method(ACC_PROTECTED, "getLivingSound", "()Ljava/lang/String;", annotation(M + "Overwrite;"));
        sound.visitLdcInsn("moo");
        sound.visitInsn(ARETURN);
        sound.visitMaxs(1, 1);
        AnnotationNode tail = on(M + "injection/Inject;", "heal", new ArrayList<>(List.of(at("TAIL"))));
        tail.values.addAll(List.of("require", 1));
        handler("healed", "(FL" + CI + ";)V", tail);
        handler("tries", "(I)I", on(X + "ModifyReturnValue;", "getMaxSafePointTries", new ArrayList<>(List.of(at("RETURN")))));
        AnnotationNode variable = on(M + "injection/ModifyVariable;", "heal(F)V", at("HEAD"));
        variable.values.addAll(List.of("argsOnly", true));
        handler("amount", "(F)F", variable);
        handler("wrapped", "(ILcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)Z", annotation(X + "wrapmethod/WrapMethod;", "method", new ArrayList<>(List.of("interact(I)Z"))));
        List<String> notes = apply();
        assertApplied("getLivingSound", "healed", "tries", "amount", "wrapped");
        assertEquals(Map.of(), result.lost);
        assertEquals(ACC_PUBLIC, sound.access & (ACC_PUBLIC | ACC_PROTECTED | ACC_PRIVATE), "the layer's method is public, and Mixin refuses a replacement that is less");
        assertEquals("RETURN", VanillaMixinHooks.value((AnnotationNode) VanillaMixinHooks.list(VanillaMixinHooks.value(tail, "at")).get(0), "value"));
        assertEquals(List.of("heal(F)V"), VanillaMixinHooks.value(tail, "method"));
        assertNull(VanillaMixinHooks.value(tail, "require"));
        assertEquals(1, notes.size(), notes.toString());
        assertTrue(notes.get(0).startsWith("5 mixin handler(s) on Minecraft's own classes are applied to the layer's classes"), notes.get(0));
    }

    @Test
    void whatDependsOnTheMethodsCodeIsNamed() {
        String inject = M + "injection/Inject;";
        handler("atCall", "(L" + CI + ";)V", on(inject, "heal", new ArrayList<>(List.of(at("INVOKE", "target", "La;b()V")))));
        handler("second", "(L" + CI + ";)V", on(inject, "heal", new ArrayList<>(List.of(at("RETURN", "ordinal", 1)))));
        handler("absent", "(L" + CI + ";)V", on(inject, "graze", new ArrayList<>(List.of(at("HEAD")))));
        handler("either", "(L" + CI + ";)V", on(inject, "interact", new ArrayList<>(List.of(at("HEAD")))));
        handler("local", "(L" + CI + ";I)V", on(inject, "heal", new ArrayList<>(List.of(at("HEAD")))));
        handler("noCode", "(L" + CI + ";)V", on(inject, "feed", new ArrayList<>(List.of(at("HEAD")))));
        handler("statics", "(L" + CI + ";)V", on(inject, "count", new ArrayList<>(List.of(at("HEAD")))));
        handler("born", "(L" + CI + ";)V", on(inject, "<init>", new ArrayList<>(List.of(at("HEAD")))));
        handler("variable", "(F)F", on(M + "injection/ModifyVariable;", "heal", at("HEAD")));
        handler("constant", "(I)I", annotation(M + "injection/ModifyConstant;", "method", new ArrayList<>(List.of("heal"))));
        List<String> notes = apply();
        assertApplied();
        assertEquals(1, notes.size(), notes.toString());
        assertTrue(notes.get(0).startsWith("10 mixin handler(s) on Minecraft's own classes are not carried over: "), notes.get(0));
        for (MethodNode m : mixin.methods) assertTrue(notes.get(0).contains("CowMixin." + m.name + " ("), m.name + " in " + notes.get(0));
    }

    /** Every change that does nothing is told at each start, those the mod allows to fail more quietly; what is applied is not. */
    @Test
    void whatDoesNothingIsToldAtEveryStart(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        String inject = M + "injection/Inject;";
        handler("applied", "(L" + CI + ";)V", on(inject, "heal", new ArrayList<>(List.of(at("HEAD")))));
        handler("atCall", "(L" + CI + ";)V", on(inject, "heal(F)V", new ArrayList<>(List.of(at("INVOKE", "target", "La/B;graze(I)V")))));
        AnnotationNode maybe = on(M + "injection/Redirect;", "heal", at("INVOKE", "target", "La/B;moo()V"));
        maybe.values.addAll(List.of("require", 0));
        handler("maybe", "()V", maybe);
        AnnotationNode expecting = annotation(M + "injection/ModifyConstant;", "method", new ArrayList<>(List.of("heal")), "expect", 2);
        handler("expecting", "(I)I", expecting);
        AnnotationNode needed = annotation(M + "injection/ModifyConstant;", "method", new ArrayList<>(List.of("heal")), "expect", 2, "require", 1);
        handler("needed", "(I)I", needed);
        apply();
        assertApplied("applied");
        Map<String, byte[]> files = new HashMap<>();
        told.write(files);
        Path jar = dir.resolve("cows.jar");
        try (var zip = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(jar))) {
            zip.putNextEntry(new java.util.zip.ZipEntry(LostMixins.RESOURCE));
            zip.write(files.get(LostMixins.RESOURCE));
        }
        List<LostMixins.Lost> lost = LostMixins.read(jar);
        assertEquals(told.all(), lost);
        assertEquals(List.of("atCall false", "expecting false", "maybe true", "needed false"), lost.stream().map(l -> l.handler() + " " + l.optional()).toList());
        assertEquals("cows (cows.jar): mixin mod.mixins.CowMixin does not change EntityCow.heal (@Inject at INVOKE graze, handler atCall): a place at INVOKE", lost.get(0).text());
    }

    /** One method the class does not have keeps the whole mixin out: each of its changes names that method, but for those the run time calls and those the mod refuses. */
    @Test
    void aMixinLeftOutAsAWholeNamesTheMethodItFellFor() {
        handler("colour", "(L" + CI + ";)V", on(M + "injection/Inject;", "heal", new ArrayList<>(List.of(at("HEAD")))));
        handler("pass", "(L" + CI + ";)V", on(M + "injection/Inject;", "renderPass", new ArrayList<>(List.of(at("HEAD")))));
        handler("placed", "(L" + CI + ";)V", on(M + "injection/Inject;", "heal", new ArrayList<>(List.of(at("TAIL")))));
        ClassInfo cow = new ClassInfo(COW, "java/lang/Object", List.of(), ACC_PUBLIC);
        cow.methods.put("heal(F)V", ACC_PUBLIC);
        Hierarchy h = new Hierarchy(new ShimIndex(new HashMap<>(Map.of(COW, cow))), null, Map.of(), LegacyVersion.V1_12_2);
        Map<String, ClassNode> nodes = Map.of(MIXIN, mixin);
        LostMixins all = new LostMixins("cows", nodes.values());
        all.runs(MIXIN, "placed");
        all.lost(MIXIN, "pass", "no such place");
        all.leftOut(nodes, Set.of("mod.mixins.CowMixin"), h, true, m -> false);
        String why = "the whole mixin is left out: EntityCow has no method renderPass (handler pass)";
        assertEquals(List.of("colour: " + why, "pass: no such place; " + why), all.all().stream().map(l -> l.handler() + ": " + l.reason()).toList());
        LostMixins refused = new LostMixins("cows", nodes.values());
        refused.leftOut(nodes, Set.of("mod.mixins.CowMixin"), h, true, m -> true);
        refused.leftOut(nodes, Set.of("mod.mixins.CowMixin"), h, false, m -> false);
        assertEquals(List.of(), refused.all());
    }

    /** The layer keeps the entity's state in the modern entity: a replacement over the game's own field would undo that. */
    @Test
    void aReplacementOnTheClassesOwnFieldIsNotApplied() {
        FieldNode milk = new FieldNode(ACC_PRIVATE, "milk", "I", null, null);
        milk.visibleAnnotations = new ArrayList<>(List.of(annotation(M + "Shadow;")));
        mixin.fields.add(milk);
        MethodNode tries = method(ACC_PUBLIC, "getMaxSafePointTries", "()I", annotation(M + "Overwrite;"));
        tries.visitVarInsn(ALOAD, 0);
        tries.visitMethodInsn(INVOKESPECIAL, MIXIN, "own", "()I", false);
        tries.visitInsn(IRETURN);
        MethodNode helper = method(ACC_PRIVATE, "own", "()I", null);
        helper.visitVarInsn(ALOAD, 0);
        helper.visitFieldInsn(GETFIELD, MIXIN, "milk", "I");
        helper.visitInsn(IRETURN);
        apply();
        assertApplied();
        assertEquals(Set.of("CowMixin.getMaxSafePointTries"), result.lost.keySet());
        assertTrue(result.lost.toString().contains("the field milk"), result.lost.toString());
    }

    private String verdict(String name) {
        return result.table().stream().filter(l -> l.startsWith(MIXIN + "." + name + "(")).map(l -> l.substring(l.lastIndexOf('\t') + 1)).findFirst().orElse("");
    }

    /** The mod moved the state elsewhere and stops whoever asks the old way: here the layer's own code would be stopped. */
    @Test
    void aHandlerThatOnlyThrowsIsNotApplied() {
        MethodNode stop = method(ACC_PRIVATE, "stop", "()V", null);
        stop.visitTypeInsn(NEW, "java/lang/UnsupportedOperationException");
        stop.visitInsn(DUP);
        stop.visitMethodInsn(INVOKESPECIAL, "java/lang/UnsupportedOperationException", "<init>", "()V", false);
        stop.visitInsn(ATHROW);
        MethodNode guard = method(ACC_PRIVATE, "guard", "(L" + CI + ";)V", on(M + "injection/Inject;", "heal", new ArrayList<>(List.of(at("HEAD")))));
        guard.visitVarInsn(ALOAD, 0);
        guard.visitMethodInsn(INVOKESPECIAL, MIXIN, "stop", "()V", false);
        guard.visitInsn(RETURN);
        // a handler that throws on one way only is the mod's own check
        MethodNode check = method(ACC_PRIVATE, "check", "(FL" + CI + ";)V", on(M + "injection/Inject;", "heal", new ArrayList<>(List.of(at("HEAD")))));
        var fine = new org.objectweb.asm.Label();
        check.visitVarInsn(FLOAD, 1);
        check.visitInsn(FCONST_0);
        check.visitInsn(FCMPL);
        check.visitJumpInsn(IFEQ, fine);
        check.visitVarInsn(ALOAD, 0);
        check.visitMethodInsn(INVOKESPECIAL, MIXIN, "stop", "()V", false);
        check.visitLabel(fine);
        check.visitInsn(RETURN);
        apply();
        assertApplied("check");
        assertEquals(Set.of("CowMixin.guard"), result.lost.keySet());
        assertEquals("applied", verdict("check"));
        assertTrue(verdict("guard").startsWith("it only throws"), verdict("guard"));
    }

    private MethodNode using(String name, int opcode, String field, AnnotationNode a) {
        MethodNode m = method(ACC_PRIVATE, name, "(L" + CI + ";)V", a);
        m.visitVarInsn(ALOAD, 0);
        if (opcode == PUTFIELD) m.visitInsn(ICONST_1);
        m.visitFieldInsn(opcode, MIXIN, field, "I");
        if (opcode == GETFIELD) m.visitInsn(POP);
        m.visitInsn(RETURN);
        return m;
    }

    /** One handler counts what another one reads: a part of that is worse than none. What stands on its own stays. */
    @Test
    void handlersThatShareAFieldAreAppliedTogetherOrNotAtAll() {
        mixin.fields.add(new FieldNode(ACC_PRIVATE, "count", "I", null, null));
        mixin.fields.add(new FieldNode(ACC_PRIVATE, "seen", "I", null, null));
        String inject = M + "injection/Inject;";
        using("filled", PUTFIELD, "count", on(inject, "heal", new ArrayList<>(List.of(at("INVOKE", "target", "La;b()V")))));
        using("read", GETFIELD, "count", on(inject, "heal", new ArrayList<>(List.of(at("HEAD")))));
        using("marks", PUTFIELD, "seen", on(inject, "heal", new ArrayList<>(List.of(at("HEAD")))));
        using("asks", GETFIELD, "seen", on(inject, "getMaxSafePointTries", new ArrayList<>(List.of(at("RETURN")))));
        apply();
        assertApplied("marks", "asks");
        assertEquals(Set.of("CowMixin.filled", "CowMixin.read"), result.lost.keySet());
        assertTrue(result.lost.get("CowMixin.read").contains("the field count"), result.lost.toString());
        assertTrue(mixin.methods.stream().noneMatch(m -> m.name.equals("read")), "it is taken out of the class as well");
    }

    /** What the end of one constructor fills is empty in objects the layer makes through another one. */
    @Test
    void aFieldOnlySomeConstructorsFillIsNotRead() {
        for (boolean every : new boolean[] {true, false}) {
            MixinsInPlace1710Test t = new MixinsInPlace1710Test();
            t.secondConstructor = !every;
            t.mixin.fields.add(new FieldNode(ACC_PRIVATE, "count", "I", null, null));
            t.using("born", PUTFIELD, "count", on(M + "injection/Inject;", "<init>()V", new ArrayList<>(List.of(at("RETURN")))));
            t.using("read", GETFIELD, "count", on(M + "injection/Inject;", "heal", new ArrayList<>(List.of(at("HEAD")))));
            // another handler that fills it too does not make up for the constructor
            t.using("again", PUTFIELD, "count", on(M + "injection/Inject;", "getMaxSafePointTries", new ArrayList<>(List.of(at("RETURN")))));
            t.apply();
            if (every) t.assertApplied("born", "read", "again");
            else t.assertApplied();
            assertEquals(every ? "applied" : "the field count is not filled by every constructor of the layer's class", t.verdict("read"));
        }
    }

    /** The layer's class goes on with its own field; a mod that empties it keeps the content in a place the layer does not know. */
    @Test
    void aHandlerThatEmptiesTheClassesFieldIsNotApplied() {
        FieldNode milk = new FieldNode(ACC_PRIVATE, "udder", "Ljava/lang/Object;", null, null);
        milk.visibleAnnotations = new ArrayList<>(List.of(annotation(M + "Shadow;")));
        mixin.fields.add(milk);
        MethodNode m = method(ACC_PRIVATE, "born", "(L" + CI + ";)V", on(M + "injection/Inject;", "<init>", new ArrayList<>(List.of(at("RETURN")))));
        m.visitVarInsn(ALOAD, 0);
        m.visitInsn(ACONST_NULL);
        m.visitFieldInsn(PUTFIELD, MIXIN, "udder", "Ljava/lang/Object;");
        m.visitInsn(RETURN);
        apply();
        assertApplied();
        assertTrue(verdict("born").contains("empties the field udder"), verdict("born"));
    }

    /** A cast to an interface that the mixin adding it did not get onto the class would fail in the middle of the game's method. */
    @Test
    void aHandlerThatNeedsWhatAnotherMixinWouldAddIsNotApplied() {
        ClassNode adds = new ClassNode();
        adds.name = "mod/mixins/Adds";
        adds.superName = "java/lang/Object";
        adds.interfaces = new ArrayList<>(List.of("mod/Hook"));
        Hierarchy h = new Hierarchy(new ShimIndex(Map.of()), null, Map.of(), LegacyVersion.V1_7_10);
        for (boolean kept : new boolean[] {true, false}) {
            MixinsInPlace1710Test t = new MixinsInPlace1710Test();
            MethodNode m = t.method(ACC_PRIVATE, "calls", "(L" + CI + ";)V", on(M + "injection/Inject;", "heal", new ArrayList<>(List.of(at("HEAD")))));
            m.visitVarInsn(ALOAD, 0);
            m.visitTypeInsn(CHECKCAST, "mod/Hook");
            m.visitMethodInsn(INVOKEINTERFACE, "mod/Hook", "run", "()V", true);
            m.visitInsn(RETURN);
            t.result.state.read(adds, h, false);
            t.result.state.kept(adds.name, kept);
            t.apply();
            if (kept) t.assertApplied("calls");
            else t.assertApplied();
            assertEquals(kept ? "applied" : "it needs Hook, which the layer's class does not get", t.verdict("calls"));
        }
    }

    /** The mod's code fills the lists at launch; until then they are missing or empty, which is the same: the mod still casts the class to the interface. */
    @Test
    void anInterfaceOfAMixinTheConfigDoesNotListStays() {
        for (String lists : List.of("", ",\"mixins\":[],\"client\":[],\"server\":[]")) {
            MixinsInPlace1710Test t = new MixinsInPlace1710Test();
            t.jar.mixinConfigsAlways.clear();
            t.mixin.interfaces = new ArrayList<>(List.of("mod/Milked"));
            MethodNode m = t.method(ACC_PUBLIC, "mod$milk", "()I", null);
            m.visitInsn(ICONST_1);
            m.visitInsn(IRETURN);
            ClassInfo object = new ClassInfo("java/lang/Object", null, List.of(), ACC_PUBLIC), cow = new ClassInfo(COW, "java/lang/Object", List.of(), ACC_PUBLIC);
            ClassInfo milked = new ClassInfo("mod/Milked", "java/lang/Object", List.of(), ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
            milked.methods.put("mod$milk()I", ACC_PUBLIC | ACC_ABSTRACT);
            Hierarchy h = new Hierarchy(new ShimIndex(new HashMap<>(Map.of("java/lang/Object", object, COW, cow))), null, Map.of(), LegacyVersion.V1_7_10);
            h.addLocal(ClassInfo.of(t.mixin));
            h.addLocal(milked);
            Map<String, byte[]> files = new HashMap<>(Map.of(CONFIG, ("{\"package\":\"mod.mixins\"" + lists + "}").getBytes(StandardCharsets.UTF_8)));
            Set<String> reduced = new HashSet<>();
            LegacyMixinConfigs.apply(t.jar, files, new HashMap<>(Map.of(MIXIN, t.mixin)), h, new HashSet<>(), UnaryOperator.identity(), LegacyModSet.of(id -> false, List.of(), "1.7.10"), null, reduced, t.result);
            assertEquals(Set.of(MIXIN), reduced, lists);
            assertEquals(List.of("mod/Milked"), t.mixin.interfaces, lists);
            assertEquals(1, t.jar.mixinConfigResources.size(), lists);
            String written = new String(files.get(t.jar.mixinConfigResources.iterator().next()), StandardCharsets.UTF_8);
            assertTrue(written.contains("\"CowMixin\""), written);
        }
    }

    /** A class of the mod with one static method; its code comes from {@code next}: another such method, or the one behind it. */
    private MethodNode helper(String name, String desc) {
        ClassNode c = new ClassNode();
        c.version = V1_8;
        c.name = name;
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "help", desc, null, null);
        c.methods.add(m);
        others.put(name, c);
        return m;
    }

    private MethodNode calling(String name, String helper) {
        MethodNode m = method(ACC_PRIVATE, name, "(L" + CI + ";)V", on(M + "injection/Inject;", "heal", new ArrayList<>(List.of(at("HEAD")))));
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESTATIC, helper, "help", "(Ljava/lang/Object;)V", false);
        m.visitInsn(RETURN);
        return m;
    }

    /** The helpers call each other in a circle, and only the second one reaches the field through the interface the mixin adds. */
    @Test
    void aFieldReachedThroughTheModsHelperClassesIsSharedToo() {
        for (boolean filled : new boolean[] {true, false}) {
            MixinsInPlace1710Test t = new MixinsInPlace1710Test();
            t.mixin.fields.add(new FieldNode(ACC_PRIVATE, "slot", "I", null, null));
            t.mixin.interfaces = new ArrayList<>(List.of("mod/Hook"));
            MethodNode slot = t.method(ACC_PUBLIC, "mod$slot", "()I", null);
            slot.visitVarInsn(ALOAD, 0);
            slot.visitFieldInsn(GETFIELD, MIXIN, "slot", "I");
            slot.visitInsn(IRETURN);
            t.using("fills", PUTFIELD, "slot", on(M + "injection/Inject;", "heal", new ArrayList<>(List.of(filled ? at("HEAD") : at("INVOKE", "target", "La;b()V")))));
            t.calling("asks", "mod/First");
            MethodNode first = t.helper("mod/First", "(Ljava/lang/Object;)V"), second = t.helper("mod/Second", "(Ljava/lang/Object;)V");
            first.visitVarInsn(ALOAD, 0);
            first.visitMethodInsn(INVOKESTATIC, "mod/Second", "help", "(Ljava/lang/Object;)V", false);
            first.visitInsn(RETURN);
            second.visitVarInsn(ALOAD, 0);
            second.visitMethodInsn(INVOKESTATIC, "mod/First", "help", "(Ljava/lang/Object;)V", false);
            second.visitVarInsn(ALOAD, 0);
            second.visitTypeInsn(CHECKCAST, "mod/Hook");
            second.visitMethodInsn(INVOKEINTERFACE, "mod/Hook", "mod$slot", "()I", true);
            second.visitInsn(POP);
            second.visitInsn(RETURN);
            t.apply();
            if (filled) t.assertApplied("fills", "asks");
            else t.assertApplied();
            assertEquals(filled ? "applied" : "it shares the field slot with a change that is not applied", t.verdict("asks"));
        }
    }

    @Test
    void throwingAndEmptyingInAHelperClassCountsToo() {
        MethodNode stop = helper("mod/Stop", "(Ljava/lang/Object;)V");
        stop.visitInsn(ACONST_NULL);
        stop.visitInsn(ATHROW);
        calling("guard", "mod/Stop");
        MethodNode empty = helper("mod/Empty", "(Ljava/lang/Object;)V");
        empty.visitVarInsn(ALOAD, 0);
        empty.visitTypeInsn(CHECKCAST, COW);
        empty.visitInsn(ACONST_NULL);
        empty.visitFieldInsn(PUTFIELD, COW, "udder", "Ljava/lang/Object;");
        empty.visitInsn(RETURN);
        MethodNode born = calling("born", "mod/Empty");
        born.visibleAnnotations = new ArrayList<>(List.of(on(M + "injection/Inject;", "<init>", new ArrayList<>(List.of(at("RETURN"))))));
        apply();
        assertApplied();
        assertTrue(verdict("guard").startsWith("it only throws"), verdict("guard"));
        assertTrue(verdict("born").contains("empties the field udder"), verdict("born"));
    }

    /** What is written in a form that nothing reads, or the other way round, is lost at the next start. */
    @Test
    void savingAndLoadingAreAppliedTogetherOrNotAtAll() {
        for (boolean both : new boolean[] {true, false}) {
            MixinsInPlace1710Test t = new MixinsInPlace1710Test();
            String inject = M + "injection/Inject;", desc = "(" + NBT + "L" + CI + ";)V";
            t.handler("saves", desc, on(inject, "writeToNBT(" + NBT + ")V", new ArrayList<>(List.of(at("RETURN")))));
            t.handler("loads", desc, on(inject, "readFromNBT(" + NBT + ")V", new ArrayList<>(List.of(both ? at("RETURN") : at("RETURN", "ordinal", 1)))));
            t.apply();
            if (both) t.assertApplied("saves", "loads");
            else t.assertApplied();
            assertEquals(both ? "applied" : "it saves or loads in a form whose other half is not applied", t.verdict("saves"));
        }
    }

    private void onHeal() {
        handler("healed", "(L" + CI + ";)V", on(M + "injection/Inject;", "heal", new ArrayList<>(List.of(at("HEAD")))));
    }

    @Test
    void aConfigWhoseChoiceIsNotKnownChangesNothing() {
        onHeal();
        extra = "\"plugin\":\"mod.Plugin\",";
        jar.mixinConfigsAlways.clear();
        apply();
        assertApplied();
        assertEquals(Map.of("CowMixin.healed", "its config has a plugin that decides"), result.lost);
    }

    private void pluginAnswers(Set<String> mixins, Set<String> registered) {
        onHeal();
        extra = "\"plugin\":\"mod.Plugin\",";
        jar.mixinConfigsAlways.clear();
        own = new MixinQueue.Decisions(Set.of(), Map.of(), List.of(), Map.of(CONFIG, mixins), registered);
    }

    @Test
    void aMixinTheConfigsPluginLetsThroughApplies() {
        pluginAnswers(Set.of("CowMixin"), Set.of(CONFIG));
        apply();
        assertApplied("healed");
    }

    @Test
    void oneThePluginLeavesOutChangesNothing() {
        pluginAnswers(Set.of("Another"), Set.of(CONFIG));
        apply();
        assertApplied();
        assertEquals(Map.of(), result.lost);
    }

    @Test
    void aPluginsAnswerDoesNotRegisterTheConfig() {
        pluginAnswers(Set.of("CowMixin"), Set.of());
        apply();
        assertApplied();
        assertEquals(Map.of("CowMixin.healed", "it is not known whether the mod registers its config"), result.lost);
    }

    @Test
    void theModsOwnListDecides() {
        onHeal();
        jar.mixinConfigsAlways.clear();
        own = new MixinQueue.Decisions(Set.of(), Map.of(), List.of(), Map.of(CONFIG, Set.of("CowMixin")), Set.of());
        apply();
        assertApplied("healed");
    }

    @Test
    void aMixinTheModLeavesOutIsNeitherAppliedNorReported() {
        onHeal();
        own = new MixinQueue.Decisions(Set.of(), Map.of(), List.of(), Map.of(CONFIG, Set.of("Another")), Set.of());
        assertEquals(List.of(), apply());
        assertApplied();
    }

    /** The run time calls it at its place: applied here too it would run twice. */
    @Test
    void aHandlerWithAPlaceIsNotAppliedAsWell() {
        onHeal();
        MethodNode m = mixin.methods.get(0);
        Hierarchy h = new Hierarchy(new ShimIndex(Map.of()), null, Map.of(), LegacyVersion.V1_7_10);
        assertEquals(Set.of(), MixinsInPlace1710.changes(mixin, h, m.name::equals, null, true, result));
        String site = "net/minecraft/entity/passive/EntityCow.func_70691_i(F)V#head-cancel";
        var row = new VanillaMixinHooks.Row(MIXIN, site, "copy", "at$healed", "()Z", null, "", false);
        assertEquals(Set.of(MIXIN + ".healed"), VanillaMixinHooks.placed(List.of(row), Set.of(site), UnaryOperator.identity()));
        assertEquals(Set.of(), VanillaMixinHooks.placed(List.of(row), Set.of("another"), UnaryOperator.identity()));
        Map<String, byte[]> out = new HashMap<>();
        VanillaMixinHooks.finish(List.of(row), out, Set.of(MIXIN), UnaryOperator.identity(), new LinkReport(), Set.of(site), result, Map.of());
        assertTrue(out.containsKey(VanillaMixinHooks.RESOURCE));
        out.clear();
        result.applied.add(MIXIN + ".healed");
        VanillaMixinHooks.finish(List.of(row), out, Set.of(MIXIN), UnaryOperator.identity(), new LinkReport(), Set.of(), result, Map.of());
        assertFalse(out.containsKey(VanillaMixinHooks.RESOURCE), "applied in place: not called at a place as well");
    }

    public static final List<String> TOLD = new ArrayList<>();

    /** The class as the JVM verifies it: a handler that fails on what the layer's object lacks ends, one that throws on purpose still throws. */
    @Test
    void aFailingHandlerEndsAndIsNamed() throws Exception {
        MethodNode init = method(ACC_PUBLIC, "<init>", "()V", null);
        init.visitVarInsn(ALOAD, 0);
        init.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(RETURN);
        init.visitMaxs(1, 1);
        MethodNode m = method(ACC_PUBLIC, "healed", "(FL" + CI + ";)V", on(M + "injection/Inject;", "heal", new ArrayList<>(List.of(at("HEAD")))));
        var gentle = new org.objectweb.asm.Label();
        m.visitVarInsn(FLOAD, 1);
        m.visitInsn(FCONST_0);
        m.visitInsn(FCMPL);
        m.visitJumpInsn(IFEQ, gentle);
        m.visitTypeInsn(NEW, "java/lang/IllegalStateException");
        m.visitInsn(DUP);
        m.visitMethodInsn(INVOKESPECIAL, "java/lang/IllegalStateException", "<init>", "()V", false);
        m.visitInsn(ATHROW);
        m.visitLabel(gentle);
        m.visitFrame(F_SAME, 0, null, 0, null);
        m.visitInsn(ACONST_NULL);
        m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Object", "hashCode", "()I", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        m.visitMaxs(2, 3);
        apply();
        assertApplied("healed");
        Map<String, byte[]> made = new HashMap<>();
        ClassWriter w = new ClassWriter(0);
        mixin.accept(w);
        made.put(MIXIN, w.toByteArray());
        ClassWriter info = new ClassWriter(0);
        info.visit(V1_8, ACC_PUBLIC, CI, null, "java/lang/Object", null);
        made.put(CI, info.toByteArray());
        ClassWriter faults = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        faults.visit(V1_8, ACC_PUBLIC, MixinsInPlace1710.FAULTS, null, "java/lang/Object", null);
        var told = faults.visitMethod(ACC_PUBLIC | ACC_STATIC, "told", "(Ljava/lang/Throwable;Ljava/lang/String;)V", null, null);
        told.visitFieldInsn(GETSTATIC, Type.getInternalName(MixinsInPlace1710Test.class), "TOLD", "Ljava/util/List;");
        told.visitVarInsn(ALOAD, 1);
        told.visitMethodInsn(INVOKEINTERFACE, "java/util/List", "add", "(Ljava/lang/Object;)Z", true);
        told.visitInsn(POP);
        told.visitInsn(RETURN);
        told.visitMaxs(0, 0);
        made.put(MixinsInPlace1710.FAULTS, faults.toByteArray());
        Class<?> type = new ClassLoader(getClass().getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                byte[] b = made.get(name.replace('.', '/'));
                Class<?> known = b == null ? super.loadClass(name, resolve) : findLoadedClass(name);
                return known != null ? known : defineClass(name, b, 0, b.length);
            }
        }.loadClass(MIXIN.replace('/', '.'));
        Object object = type.getConstructor().newInstance();
        var healed = java.util.Arrays.stream(type.getMethods()).filter(x -> x.getName().equals("healed")).findFirst().orElseThrow();
        TOLD.clear();
        healed.invoke(object, 0F, null);
        assertEquals(List.of("CowMixin.healed"), TOLD);
        var thrown = assertThrows(java.lang.reflect.InvocationTargetException.class, () -> healed.invoke(object, 1F, null));
        assertEquals(IllegalStateException.class, thrown.getCause().getClass());
    }
}
