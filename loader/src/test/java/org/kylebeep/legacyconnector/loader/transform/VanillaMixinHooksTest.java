package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** {@link VanillaMixinHooks}: handlers of mixins on Minecraft's own classes become hooks at the same place (a mod's own snow storm drawn after the rain). */
class VanillaMixinHooksTest implements Opcodes {
    private static final String M = "Lorg/spongepowered/asm/mixin/";
    private static final String CI = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";
    private static final String ER = "net/minecraft/client/renderer/EntityRenderer", MIXIN = "mod/mixins/RainMixin", BIOME = "net/minecraft/world/biome/Biome";

    private final Map<String, byte[]> classes = new HashMap<>(), other = new HashMap<>();
    private final ClassNode mixin = new ClassNode();
    private final LegacyJar jar = new LegacyJar(Path.of("storm.jar"));

    {
        jar.version = LegacyVersion.V1_12_2;
        mixin.version = V1_8;
        mixin.access = ACC_PUBLIC | ACC_ABSTRACT;
        mixin.name = MIXIN;
        mixin.superName = "java/lang/Object";
        mixin.invisibleAnnotations = new ArrayList<>(List.of(annotation(M + "Mixin;", "value", List.of(Type.getObjectType(ER)))));
        config("");
        registration(false);
        other.put("storm.refmap.json", ("{\"mappings\":{\"" + MIXIN + "\":{\"renderRainSnow(F)V\":\"L" + ER + ";func_78474_d(F)V\","
                + "\"L" + BIOME + ";canRain()Z\":\"L" + BIOME + ";func_76738_d()Z\"}}}").getBytes(StandardCharsets.UTF_8));
    }

    private void config(String extra) {
        other.put("storm.json", ("{" + extra + "\"package\":\"mod.mixins\",\"client\":[\"RainMixin\"]}").getBytes(StandardCharsets.UTF_8));
    }

    /** The coremod's constructor that registers the config, under a condition or not. */
    private void registration(boolean condition) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.name = "mod/Core";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_STATIC, "register", "(Z)V", null, null);
        var end = new org.objectweb.asm.Label();
        if (condition) {
            m.visitVarInsn(ILOAD, 0);
            m.visitJumpInsn(IFEQ, end);
        }
        m.visitLdcInsn("storm.json");
        m.visitInsn(POP);
        m.visitLabel(end);
        if (condition) m.visitFrame(F_SAME, 0, null, 0, null);
        m.visitInsn(RETURN);
        m.visitMaxs(1, 1);
        n.methods.add(m);
        classes.put(n.name, bytes(n));
    }

    private static byte[] bytes(ClassNode n) {
        ClassWriter w = new ClassWriter(0);
        n.accept(w);
        return w.toByteArray();
    }

    private static AnnotationNode annotation(String desc, Object... values) {
        AnnotationNode a = new AnnotationNode(desc);
        a.values = new ArrayList<>(Arrays.asList(values));
        return a;
    }

    private static AnnotationNode inject(String at) {
        return annotation(M + "injection/Inject;", "method", List.of("renderRainSnow(F)V"), "at", List.of(annotation(M + "injection/At;", "value", at)));
    }

    private MethodNode handler(String name, String desc, AnnotationNode a) {
        MethodNode m = new MethodNode(ACC_PRIVATE, name, desc, null, null);
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        mixin.methods.add(m);
        return m;
    }

    private List<VanillaMixinHooks.Row> extract() {
        classes.put(MIXIN, bytes(mixin));
        return VanillaMixinHooks.extract(jar, classes, other);
    }

    private String list(List<VanillaMixinHooks.Row> rows, Set<String> notApplied) {
        Map<String, byte[]> out = new HashMap<>();
        VanillaMixinHooks.finish(rows, out, notApplied, UnaryOperator.identity());
        byte[] list = out.get(VanillaMixinHooks.RESOURCE);
        return list == null ? "" : new String(list, StandardCharsets.UTF_8);
    }

    /** The class with the copied handlers, every method verified. */
    private ClassNode copied() throws Exception {
        String name = classes.keySet().stream().filter(n -> n.startsWith(VanillaMixinHooks.PACKAGE) && !n.endsWith("__fields")).findFirst().orElseThrow();
        ClassNode n = new ClassNode();
        new ClassReader(classes.get(name)).accept(n, 0);
        for (MethodNode m : n.methods) {
            assertTrue((m.access & ACC_STATIC) != 0, m.name);
            new Analyzer<>(new BasicVerifier()).analyze(n.name, m);
        }
        return n;
    }

    /** {@code if (intensity(partial) > 0) draw(partial)}: a branch, a second local and a static helper of the mixin. */
    private void drawing(String at) {
        MethodNode h = handler("storm$draw", "(FL" + CI + ";)V", inject(at));
        var end = new org.objectweb.asm.Label();
        h.visitVarInsn(FLOAD, 1);
        h.visitMethodInsn(INVOKESTATIC, MIXIN, "intensity", "(F)F", false);
        h.visitVarInsn(FSTORE, 3);
        h.visitVarInsn(FLOAD, 3);
        h.visitInsn(FCONST_0);
        h.visitInsn(FCMPL);
        h.visitJumpInsn(IFLE, end);
        h.visitVarInsn(FLOAD, 3);
        h.visitMethodInsn(INVOKESTATIC, "mod/Storm", "draw", "(F)V", false);
        h.visitLabel(end);
        h.visitFrame(F_FULL, 4, new Object[] {MIXIN, FLOAT, CI, FLOAT}, 0, new Object[0]);
        h.visitInsn(RETURN);
        h.visitMaxs(2, 4);
        MethodNode helper = new MethodNode(ACC_PRIVATE | ACC_STATIC, "intensity", "(F)F", null, null);
        helper.visitVarInsn(FLOAD, 0);
        helper.visitInsn(FRETURN);
        helper.visitMaxs(1, 1);
        mixin.methods.add(helper);
    }

    @Test
    void theEndOfAMethodBecomesATailHook() throws Exception {
        drawing("RETURN");
        var rows = extract();
        ClassNode n = copied();
        assertEquals(ER + ".func_78474_d(F)V#tail\t" + n.name + "\tat$storm$draw\t(F)V\t\n", list(rows, Set.of("mod.mixins.RainMixin")));
        assertTrue(n.methods.stream().anyMatch(m -> m.name.equals("intensity")), "the mixin's own static helper goes along");
    }

    @Test
    void theStartAnswersWhetherTheHandlerCancelled() throws Exception {
        drawing("HEAD");
        var rows = extract();
        assertEquals(ER + ".func_78474_d(F)V#head-cancel\t" + copied().name + "\tat$storm$draw\t(F)Z\t\n", list(rows, Set.of(MIXIN)));
    }

    @Test
    void aRedirectedCallBecomesItsReplacement() throws Exception {
        MethodNode h = handler("storm$dry", "(L" + BIOME + ";)Z", annotation(M + "injection/Redirect;", "method", List.of("renderRainSnow(F)V"),
                "at", annotation(M + "injection/At;", "value", "INVOKE", "target", "L" + BIOME + ";canRain()Z")));
        h.visitVarInsn(ALOAD, 1);
        h.visitMethodInsn(INVOKEVIRTUAL, BIOME, "func_76738_d", "()Z", false);
        h.visitInsn(IRETURN);
        h.visitMaxs(1, 2);
        var rows = extract();
        assertEquals(ER + ".func_78474_d(F)V#replace:func_76738_d()Z\t" + copied().name + "\tstorm$dry\t(L" + BIOME + ";)Z\t\n", list(rows, Set.of(MIXIN)));
        // the shim class takes the mixin, but its method need not make the call: the modern place is offered it all the same
        assertEquals(list(rows, Set.of(MIXIN)), list(rows, Set.of()));
    }

    /** A handler that answers another value than it is given; {@code self}: it also looks at the patched object. */
    private void changing(String name, String desc, AnnotationNode a, boolean self) {
        MethodNode h = handler(name, desc, a);
        if (self) {
            h.visitVarInsn(ALOAD, 0);
            h.visitMethodInsn(INVOKESTATIC, "mod/Storm", "keep", "(Ljava/lang/Object;)V", false);
        }
        Type t = Type.getReturnType(desc);
        h.visitVarInsn(t.getOpcode(ILOAD), 1);
        h.visitInsn(t.getOpcode(IRETURN));
        h.visitMaxs(2, 1 + t.getSize());
    }

    @Test
    void aChangedResultConstantOrParameterIsAHook() throws Exception {
        jar.version = LegacyVersion.V1_7_10;
        AnnotationNode head = annotation(M + "injection/At;", "value", "HEAD"), end = annotation(M + "injection/At;", "value", "RETURN");
        changing("result", "(I)I", annotation("Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;", "method", List.of("func_1_()I"), "at", List.of(end)), true);
        changing("far", "(F)F", annotation(M + "injection/ModifyConstant;", "method", List.of("renderRainSnow(F)V"), "constant",
                List.of(annotation(M + "injection/Constant;", "floatValue", 0.5F))), true);
        changing("partial", "(F)F", annotation(M + "injection/ModifyVariable;", "method", List.of("renderRainSnow(F)V"), "at", head, "argsOnly", true), false);
        var rows = extract();
        for (var r : rows) assertEquals(null, r.reason(), r.name());
        assertEquals(List.of(ER + ".func_1_()I#tail (IL" + ER + ";)I result", ER + ".func_78474_d(F)V#const:0.5 (L" + ER + ";)F ", ER + ".func_78474_d(F)V#head-variable (F)F "),
                rows.stream().map(r -> r.site() + " " + r.desc() + " " + r.op()).toList());
        for (String c : classes.keySet()) {
            if (!c.startsWith(VanillaMixinHooks.PACKAGE)) continue;
            ClassNode n = new ClassNode();
            new ClassReader(classes.get(c)).accept(n, 0);
            for (MethodNode m : n.methods) new Analyzer<>(new BasicVerifier()).analyze(n.name, m);
        }
    }

    /** What a call answered, changed before the method goes on with it: the modern place need not be in the layer's class. */
    @Test
    void theChangedAnswerOfACallIsAHook() throws Exception {
        jar.version = LegacyVersion.V1_7_10;
        String value = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";
        AnnotationNode call = annotation(M + "injection/At;", "value", "INVOKE", "target", "L" + BIOME + ";func_4_(I)F");
        changing("softer", "(FI)F", annotation(value, "method", List.of("func_2_(I)V"), "at", List.of(call)), true);
        var rows = extract();
        String site = ER + ".func_2_(I)V#value:func_4_(I)F";
        assertEquals(List.of("null " + site + " (FIL" + ER + ";)F "), rows.stream().map(r -> r.reason() + " " + r.site() + " " + r.desc() + " " + r.op()).toList());
        Map<String, byte[]> out = new HashMap<>();
        VanillaMixinHooks.finish(rows, out, Set.of(), UnaryOperator.identity(), new LinkReport(), Set.of(site), null, Map.of());
        assertTrue(out.containsKey(VanillaMixinHooks.RESOURCE), "offered although the layer's class takes the mixin");
    }

    @Test
    void aChangedFieldIsAHook() {
        jar.version = LegacyVersion.V1_7_10;
        String value = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";
        changing("field", "(F)F", annotation(value, "method", List.of("func_2_(I)V"), "at", List.of(annotation(M + "injection/At;", "value", "FIELD", "target", "L" + BIOME + ";f:F"))), false);
        assertEquals(List.of(ER + ".func_2_(I)V#after:getfield " + BIOME + ".f F (F)F"), rows());
    }

    @Test
    void aChangedFieldOfAnotherTypeIsReported() {
        jar.version = LegacyVersion.V1_7_10;
        changing("field", "(F)F", annotation("Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", "method", List.of("func_2_(I)V"), "at",
                List.of(annotation(M + "injection/At;", "value", "FIELD", "target", "L" + BIOME + ";f:I"))), false);
        refused(extract(), "another type than the field's");
    }

    private List<String> rows() {
        return extract().stream().map(r -> r.reason() == null ? r.site() + " " + r.desc() : r.reason()).toList();
    }

    /** One handler for several constants, each wherever the method uses it. */
    @Test
    void aHandlerOfSeveralConstantsIsAHookAtEach() {
        jar.version = LegacyVersion.V1_7_10;
        changing("dark", "(F)F", annotation("Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", "method", List.of("func_2_(I)V"), "at",
                List.of(annotation(M + "injection/At;", "value", "CONSTANT", "args", List.of("floatValue=0.03")),
                        annotation(M + "injection/At;", "value", "CONSTANT", "args", List.of("floatValue=0.05")))), false);
        assertEquals(List.of(ER + ".func_2_(I)V#const:0.03 (F)F", ER + ".func_2_(I)V#const:0.05 (F)F"), rows());
    }

    /** Variables of the light map: by their number, or by their order among those of the type. */
    @Test
    void aKnownLocalVariableIsAHook() {
        jar.version = LegacyVersion.V1_7_10;
        on(ER);
        changing("red", "(F)F", annotation(M + "injection/ModifyVariable;", "method", List.of("func_78472_g(F)V"), "ordinal", 8, "at",
                annotation(M + "injection/At;", "value", "CONSTANT", "args", List.of("intValue=255"), "shift", new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", "BEFORE"})), false);
        changing("green", "(I)I", annotation(M + "injection/ModifyVariable;", "method", List.of("func_78472_g(F)V"), "ordinal", 2, "index", 20, "at",
                annotation(M + "injection/At;", "value", "STORE")), false);
        changing("other", "(I)I", annotation(M + "injection/ModifyVariable;", "method", List.of("func_78472_g(F)V"), "index", 7, "at",
                annotation(M + "injection/At;", "value", "STORE")), false);
        assertEquals(List.of(ER + ".func_78472_g(F)V#local:11 (F)F", ER + ".func_78472_g(F)V#local:20 (I)I", "a place at STORE"), rows());
    }

    /** The second of two equal calls has the number a coremod's hook there has. */
    @Test
    void aChosenCallIsCounted() {
        jar.version = LegacyVersion.V1_7_10;
        for (int n = 0; n < 2; n++) {
            changing("call" + n, "(F)F", annotation("Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", "method", List.of("func_2_(I)V"), "at",
                    List.of(annotation(M + "injection/At;", "value", "INVOKE", "target", "L" + BIOME + ";func_4_(I)F", "ordinal", n))), false);
        }
        assertEquals(List.of(ER + ".func_2_(I)V#value:func_4_(I)F (F)F", ER + ".func_2_(I)V#value:func_4_(I)F@2 (F)F"), rows());
    }

    @Test
    void theOtherVersionsReportSuchAHandler() {
        changing("far", "(F)F", annotation(M + "injection/ModifyConstant;", "method", List.of("renderRainSnow(F)V")), false);
        refused(extract(), "@ModifyConstant");
    }

    @Test
    void whichParameterIsMeantMustBeCertain() {
        jar.version = LegacyVersion.V1_7_10;
        changing("partial", "(F)F", annotation(M + "injection/ModifyVariable;", "method", List.of("func_2_(FF)V"), "at", annotation(M + "injection/At;", "value", "HEAD"), "argsOnly", true), false);
        refused(extract(), "one of several parameters");
    }

    /** A hook nobody would call is named instead of being listed, however many there are. */
    @Test
    void aHandlerWithoutAPlaceIsNamed() {
        drawing("RETURN");
        var rows = extract();
        Map<String, byte[]> out = new HashMap<>();
        var notes = VanillaMixinHooks.finish(rows, out, Set.of(MIXIN), UnaryOperator.identity(), new LinkReport(), Set.of("net/minecraft/A.a()V#head"), null, Map.of());
        assertEquals(List.of("1 mixin handler(s) on Minecraft's own classes are not carried over: RainMixin.storm$draw (no such place in the modern game)"), notes);
        assertEquals(Map.of(), out);
        VanillaMixinHooks.finish(rows, out, Set.of(MIXIN), UnaryOperator.identity(), new LinkReport(), Set.of(rows.get(0).site()), null, Map.of());
        assertTrue(out.containsKey(VanillaMixinHooks.RESOURCE));
    }

    /** A mod that writes the game's names itself often names the method alone: the one place of that method and call is meant. */
    @Test
    void aMethodNamedWithoutItsDescriptorIsFoundByItsPlace() {
        jar.version = LegacyVersion.V1_7_10;
        changing("partial", "(F)F", annotation(M + "injection/ModifyVariable;", "method", List.of("func_2_"), "at", annotation(M + "injection/At;", "value", "HEAD"), "argsOnly", true, "ordinal", 0), false);
        changing("dry", "(I)I", annotation(M + "injection/Redirect;", "method", List.of("func_3_"),
                "at", annotation(M + "injection/At;", "value", "INVOKE", "target", "L" + BIOME + ";func_4_(I)I")), false);
        var rows = extract();
        String variable = ER + ".func_2_(F)V#head-variable", call = ER + ".func_3_(II)V#replace:func_4_(I)I";
        Map<String, byte[]> out = new HashMap<>();
        VanillaMixinHooks.finish(rows, out, Set.of(MIXIN), UnaryOperator.identity(), new LinkReport(), Set.of(variable, call, ER + ".func_3_(II)V#head"), null, Map.of());
        String list = new String(out.get(VanillaMixinHooks.RESOURCE), StandardCharsets.UTF_8);
        assertEquals(List.of(variable, call), list.lines().map(l -> l.split("\t")[0]).toList());
        assertEquals(Set.of(MIXIN + ".partial", MIXIN + ".dry"), VanillaMixinHooks.placed(rows, Set.of(variable, call), UnaryOperator.identity()));
        assertEquals(Set.of(), VanillaMixinHooks.placed(rows, Set.of(call, ER + ".func_3_(I)V#replace:func_4_(I)I"), UnaryOperator.identity()), "two methods with that call");
        out.clear();
        VanillaMixinHooks.finish(rows, out, Set.of(MIXIN), UnaryOperator.identity());
        assertEquals(Map.of(), out, "without the list of places no method is guessed");
    }

    /** The coremod ran and registered it: whatever the condition was, it held. */
    @Test
    void aConfigRegisteredUnderAConditionThatHeldIsKnown() {
        drawing("RETURN");
        registration(true);
        assertEquals("its config is registered under a condition", extract().get(0).reason());
        jar.mixinConfigsRegistered = Set.of("storm.json");
        assertEquals(null, extract().get(0).reason());
        assertEquals(Set.of("storm.json"), jar.mixinConfigsAlways);
    }

    @Test
    void aConfigRegisteredWithoutConditionIsKnown() {
        extract();
        assertEquals(Set.of("storm.json"), jar.mixinConfigsAlways);
        jar.mixinConfigsAlways.clear();
        registration(true);
        extract();
        assertEquals(Set.of(), jar.mixinConfigsAlways);
    }

    @Test
    void anAppliedMixinIsNotListedTwice() {
        drawing("RETURN");
        assertEquals("", list(extract(), Set.of()));
    }

    @Test
    void aHandlerThatNeedsThePatchedObjectGetsItFirst() throws Exception {
        MethodNode h = handler("storm$self", "(FL" + CI + ";)V", inject("TAIL"));
        h.visitVarInsn(ALOAD, 0);
        h.visitMethodInsn(INVOKESTATIC, "mod/Storm", "keep", "(Ljava/lang/Object;)V", false);
        h.visitInsn(RETURN);
        h.visitMaxs(1, 3);
        var rows = extract();
        assertEquals(ER + ".func_78474_d(F)V#tail\t" + copied().name + "\tat$storm$self\t(L" + ER + ";F)V\t\n", list(rows, Set.of(MIXIN)));
        assertEquals("(L" + ER + ";FL" + CI + ";)V", method("storm$self").desc);
        assertEquals("", list(rows, Set.of()));
    }

    /** The object of which of the two classes? The place would have to say. */
    @Test
    void theObjectOfAMixinOnSeveralClassesIsReported() {
        mixin.invisibleAnnotations = new ArrayList<>(List.of(annotation(M + "Mixin;", "value", List.of(Type.getObjectType(ER), Type.getObjectType(BIOME)))));
        MethodNode h = handler("storm$self", "(FL" + CI + ";)V", inject("TAIL"));
        h.visitVarInsn(ALOAD, 0);
        h.visitInsn(POP);
        h.visitInsn(RETURN);
        h.visitMaxs(1, 3);
        refused(extract(), "the patched object, of one of several classes");
    }

    private MethodNode method(String name) throws Exception {
        return copied().methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
    }

    private MethodNode shadowed(String name, String desc) {
        MethodNode m = new MethodNode(ACC_PROTECTED | ACC_ABSTRACT, name, desc, null, null);
        m.visibleAnnotations = new ArrayList<>(List.of(annotation(M + "Shadow;")));
        mixin.methods.add(m);
        return m;
    }

    /** {@code if (this.func_1_()) { this.count++ (inherited); this.helper(partial); run(() -> this.helper(1)); }}: members of the class, of the mixin, a lambda. */
    private void working(MethodNode h) {
        shadowed("func_1_", "()Z");
        var end = new org.objectweb.asm.Label();
        h.visitVarInsn(ALOAD, 0);
        h.visitMethodInsn(INVOKEVIRTUAL, MIXIN, "func_1_", "()Z", false);
        h.visitJumpInsn(IFEQ, end);
        h.visitVarInsn(ALOAD, 0);
        h.visitInsn(DUP);
        h.visitFieldInsn(GETFIELD, MIXIN, "field_2_", "I");
        h.visitInsn(ICONST_1);
        h.visitInsn(IADD);
        h.visitFieldInsn(PUTFIELD, MIXIN, "field_2_", "I");
        h.visitVarInsn(ALOAD, 0);
        h.visitVarInsn(FLOAD, 1);
        h.visitMethodInsn(INVOKESPECIAL, MIXIN, "helper", "(F)V", false);
        h.visitVarInsn(ALOAD, 0);
        h.visitInvokeDynamicInsn("run", "(L" + MIXIN + ";)Ljava/lang/Runnable;", new org.objectweb.asm.Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                        + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false),
                Type.getMethodType("()V"), new org.objectweb.asm.Handle(H_INVOKESPECIAL, MIXIN, "lambda$0", "()V", false), Type.getMethodType("()V"));
        h.visitMethodInsn(INVOKEINTERFACE, "java/lang/Runnable", "run", "()V", true);
        h.visitLabel(end);
        h.visitFrame(F_FULL, 3, new Object[] {MIXIN, FLOAT, CI}, 0, new Object[0]);
        h.visitInsn(RETURN);
        h.visitMaxs(3, 3);
        MethodNode helper = new MethodNode(ACC_PRIVATE, "helper", "(F)V", null, null);
        helper.visitVarInsn(ALOAD, 0);
        helper.visitTypeInsn(CHECKCAST, ER);
        helper.visitMethodInsn(INVOKESTATIC, "mod/Storm", "keep", "(L" + ER + ";)V", false);
        helper.visitInsn(RETURN);
        helper.visitMaxs(1, 2);
        mixin.methods.add(helper);
        MethodNode lambda = new MethodNode(ACC_PRIVATE | ACC_SYNTHETIC, "lambda$0", "()V", null, null);
        lambda.visitVarInsn(ALOAD, 0);
        lambda.visitInsn(FCONST_1);
        lambda.visitMethodInsn(INVOKESPECIAL, MIXIN, "helper", "(F)V", false);
        lambda.visitInsn(RETURN);
        lambda.visitMaxs(2, 1);
        mixin.methods.add(lambda);
    }

    @Test
    void theObjectsMembersAreThoseOfItsClass() throws Exception {
        working(handler("storm$work", "(FL" + CI + ";)V", inject("HEAD")));
        assertEquals(null, extract().get(0).reason());
        ClassNode n = copied();
        List<String> uses = new ArrayList<>();
        for (MethodNode m : n.methods) for (var i : m.instructions) {
            if (i instanceof org.objectweb.asm.tree.MethodInsnNode c && !c.owner.equals(CI)) uses.add(m.name + " " + c.getOpcode() + " " + c.owner.replace(n.name, "copy") + "." + c.name + c.desc);
            if (i instanceof org.objectweb.asm.tree.FieldInsnNode f) uses.add(m.name + " " + f.owner + "." + f.name);
            if (i instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d) uses.add(m.name + " " + d.desc + " " + String.valueOf(d.bsmArgs[1]).replace(n.name, "copy"));
            if (i instanceof org.objectweb.asm.tree.FrameNode f) assertEquals(ER, f.local.get(0));
        }
        String self = "(L" + ER + ";";
        assertEquals(Set.of("storm$work " + INVOKEVIRTUAL + " " + ER + ".func_1_()Z", "storm$work " + ER + ".field_2_", "storm$work " + INVOKESTATIC + " copy.helper" + self + "F)V",
                "storm$work " + self + ")Ljava/lang/Runnable; copy.lambda$0" + self + ")V (6)", "storm$work " + INVOKEINTERFACE + " java/lang/Runnable.run()V",
                "helper " + INVOKESTATIC + " mod/Storm.keep" + self + ")V", "lambda$0 " + INVOKESTATIC + " copy.helper" + self + "F)V",
                "at$storm$work " + INVOKESTATIC + " copy.storm$work" + self + "FL" + CI + ";)V"), Set.copyOf(uses));
    }

    @Test
    void theObjectComesAfterTheValuesOfAReplacedCall() throws Exception {
        MethodNode h = handler("storm$dry", "(L" + BIOME + ";)Z", annotation(M + "injection/Redirect;", "method", List.of("renderRainSnow(F)V"),
                "at", annotation(M + "injection/At;", "value", "INVOKE", "target", "L" + BIOME + ";canRain()Z")));
        h.visitVarInsn(ALOAD, 0);
        h.visitVarInsn(ALOAD, 1);
        h.visitMethodInsn(INVOKESTATIC, "mod/Storm", "dry", "(L" + ER + ";L" + BIOME + ";)Z", false);
        h.visitInsn(IRETURN);
        h.visitMaxs(2, 2);
        var rows = extract();
        assertEquals(ER + ".func_78474_d(F)V#replace:func_76738_d()Z\t" + copied().name + "\tat$storm$dry\t(L" + BIOME + ";L" + ER + ";)Z\t\n", list(rows, Set.of(MIXIN)));
    }

    /** A static field the mixin adds is one of the patched class: every copy, whatever its object, and what is left of the mixin share it. */
    @Test
    void aStaticFieldOfTheMixinIsSharedByAllObjects() throws Exception {
        mixin.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE | ACC_STATIC, "own", "D", null, null));
        MethodNode h = handler("storm$count", "(FL" + CI + ";)V", inject("TAIL"));
        h.visitFieldInsn(GETSTATIC, MIXIN, "own", "D");
        h.visitVarInsn(FLOAD, 1);
        h.visitInsn(F2D);
        h.visitInsn(DADD);
        h.visitFieldInsn(PUTSTATIC, MIXIN, "own", "D");
        h.visitInsn(RETURN);
        h.visitMaxs(4, 3);
        assertEquals(List.of(7.5D, 7.5D), countedByTwo());
    }

    private MethodNode counting() {
        mixin.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "own", "D", null, null));
        MethodNode h = handler("storm$count", "(FL" + CI + ";)V", inject("TAIL"));
        h.visitVarInsn(ALOAD, 0);
        h.visitInsn(DUP);
        h.visitFieldInsn(GETFIELD, MIXIN, "own", "D");
        h.visitVarInsn(FLOAD, 1);
        h.visitInsn(F2D);
        h.visitInsn(DADD);
        h.visitFieldInsn(PUTFIELD, MIXIN, "own", "D");
        h.visitInsn(RETURN);
        h.visitMaxs(5, 3);
        return h;
    }

    /** A field the mixin adds stays in the object: the copy asks the object through an interface the mixin has now, and what is left of the mixin sees the same value. */
    @Test
    void aFieldOfTheMixinIsReadAndWrittenInTheObject() throws Exception {
        counting();
        assertEquals(List.of(3.5D, 4D), countedByTwo());
    }

    /** The handler's copy run three times for two objects of the merged class: the field's value as each sees it. */
    private List<Object> countedByTwo() throws Exception {
        assertEquals(null, extract().get(0).reason());
        byte[] copy = bytes(copied()), callback = returnable();
        String access = classes.keySet().stream().filter(n -> n.endsWith("__fields")).findFirst().orElseThrow();
        ClassNode merged = new ClassNode();
        new ClassReader(classes.get(MIXIN)).accept(new org.objectweb.asm.commons.ClassRemapper(merged, new org.objectweb.asm.commons.SimpleRemapper(MIXIN, ER)), 0);
        assertEquals(List.of(access), merged.interfaces);
        merged.access = ACC_PUBLIC;
        merged.methods.removeIf(m -> m.name.startsWith("storm$"));
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(ALOAD, 0);
        init.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(RETURN);
        init.visitMaxs(1, 1);
        merged.methods.add(init);
        byte[] target = bytes(merged), fields = classes.get(access);
        var loader = new ClassLoader(getClass().getClassLoader()) {
            Class<?> define(byte[] b) {
                return defineClass(null, b, 0, b.length);
            }
        };
        ClassNode info = new ClassNode();
        new ClassReader(callback).accept(new org.objectweb.asm.commons.ClassRemapper(info, new org.objectweb.asm.commons.SimpleRemapper(CIR, CI)), 0);
        loader.define(fields);
        loader.define(bytes(info));
        Class<?> game = loader.define(target);
        var hook = Arrays.stream(loader.define(copy).getMethods()).filter(m -> m.getName().equals("storm$count")).findFirst().orElseThrow();
        Object one = game.getConstructor().newInstance(), other = game.getConstructor().newInstance();
        for (float f : new float[] {1.5F, 2F}) hook.invoke(null, one, f, null);
        hook.invoke(null, other, 4F, null);
        var own = game.getDeclaredField("own");
        own.setAccessible(true);
        return List.of(own.get(one), own.get(other));
    }

    /** A mixin that is not applied adds no field: its handlers that need one are reported. */
    @Test
    void aFieldOfAMixinThatIsNotAppliedIsReported() {
        counting();
        var rows = extract();
        var inPlace = new MixinsInPlace1710.Result();
        assertEquals(List.of(1, 0), List.of(listed(rows, inPlace), lost(rows, inPlace)));
        inPlace.dropped(MIXIN);
        assertEquals(List.of(0, 1), List.of(listed(rows, inPlace), lost(rows, inPlace)));
    }

    private int listed(List<VanillaMixinHooks.Row> rows, MixinsInPlace1710.Result inPlace) {
        Map<String, byte[]> out = new HashMap<>();
        VanillaMixinHooks.finish(rows, out, Set.of(MIXIN), UnaryOperator.identity(), new LinkReport(), Set.of(), inPlace, Map.of());
        return out.size();
    }

    private int lost(List<VanillaMixinHooks.Row> rows, MixinsInPlace1710.Result inPlace) {
        return (int) VanillaMixinHooks.finish(rows, new HashMap<>(), Set.of(MIXIN), UnaryOperator.identity(), new LinkReport(), Set.of(), inPlace, Map.of()).stream()
                .filter(n -> n.contains("storm$count (a field of the mixin, which is not applied)")).count();
    }

    /** A place the run time has in every class of a package. */
    @Test
    void aMethodAskedOfEveryClassOfAPackageIsAPlace() {
        on("net/minecraft/inventory/ContainerChest");
        MethodNode h = handler("storm$reach", "(FL" + CI + ";)V", inject("TAIL"));
        h.access = ACC_PRIVATE | ACC_STATIC;
        h.visitInsn(RETURN);
        h.visitMaxs(0, 2);
        var rows = extract();
        String method = rows.get(0).site().substring(rows.get(0).site().indexOf('.') + 1, rows.get(0).site().indexOf('(') + 1);
        for (String place : List.of("net/minecraft/inventory/*." + method + "#tail", "net/minecraft/client/*." + method + "#tail", "net/minecraft/inventory/*." + method + "#head")) {
            assertEquals(place.startsWith("net/minecraft/inventory/") && place.endsWith("#tail") ? 1 : 0, VanillaMixinHooks.placed(rows, Set.of(place), UnaryOperator.identity()).size(), place);
        }
    }

    /** A static method of the mixin has no object to ask for a field; and a super call has no place in a static copy. */
    @Test
    void whatOnlyTheMixinHasIsReported() {
        mixin.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE | ACC_STATIC, "own", "I", null, null));
        MethodNode h = handler("storm$own", "(FL" + CI + ";)V", inject("TAIL"));
        h.visitMethodInsn(INVOKESTATIC, MIXIN, "storm$read", "()V", false);
        h.visitInsn(RETURN);
        h.visitMaxs(1, 3);
        MethodNode read = new MethodNode(ACC_PRIVATE | ACC_STATIC, "storm$read", "()V", null, null);
        read.visitFieldInsn(GETSTATIC, MIXIN, "own", "I");
        read.visitInsn(POP);
        read.visitInsn(RETURN);
        read.visitMaxs(1, 0);
        mixin.methods.add(read);
        refused(extract(), "a field of the mixin, in a method without its object");
        mixin.methods.clear();
        h = handler("storm$up", "(FL" + CI + ";)V", inject("TAIL"));
        h.visitVarInsn(ALOAD, 0);
        h.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "hashCode", "()I", false);
        h.visitInsn(POP);
        h.visitInsn(RETURN);
        h.visitMaxs(1, 3);
        refused(extract(), "a call of the overridden method");
    }

    /** A handler that would run on a placeholder of the layer (a method that does nothing) is not run at all. */
    @Test
    void aMemberTheLayerDoesNotHaveKeepsTheHandlerOut() throws Exception {
        working(handler("storm$work", "(FL" + CI + ";)V", inject("HEAD")));
        var rows = extract();
        String copy = copied().name;
        LinkReport links = new LinkReport();
        links.stubbed("legacyconnector/v1_7_10/" + ER, "shake()Z", copy);
        Map<String, byte[]> out = new HashMap<>();
        assertEquals(List.of("1 mixin handler(s) on Minecraft's own classes are not carried over: RainMixin.storm$work (it needs " + ER + ".shake()Z, which the layer does not have)"),
                VanillaMixinHooks.finish(rows, out, Set.of(MIXIN), UnaryOperator.identity(), links));
        assertEquals(Map.of(), out);
        assertEquals(Map.of(), links.stubbedMembers);
    }

    private static final String EARLY = "com/gtnewhorizon/gtnhmixins/IEarlyMixinLoader";

    /** A config without a list, and the coremod that has the list in code. */
    private void listedInCode(String api, String extra) {
        jar.version = LegacyVersion.V1_7_10;
        other.put("storm.json", ("{" + extra + "\"package\":\"mod.mixins\"}").getBytes(StandardCharsets.UTF_8));
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.name = "mod/Core";
        n.superName = "java/lang/Object";
        n.interfaces.add(api);
        MethodNode m = new MethodNode(ACC_PUBLIC, "getMixinConfig", "()Ljava/lang/String;", null, null);
        m.visitLabel(new org.objectweb.asm.Label());
        m.visitLdcInsn("storm.json");
        m.visitInsn(ARETURN);
        m.visitMaxs(1, 1);
        n.methods.add(m);
        classes.put(n.name, bytes(n));
    }

    /** The run time asks the coremod at every start (side, config file, other coremods): the hook carries its mixin's name in that list. */
    @Test
    void aMixinTheCoremodListsInCodeWaitsForItsAnswer() throws Exception {
        drawing("RETURN");
        listedInCode(EARLY, "");
        var rows = extract();
        String line = ER + ".func_78474_d(F)V#tail\t" + copied().name + "\tat$storm$draw\t(F)V\t\t\t\tstorm.json RainMixin\n";
        assertEquals(line, list(rows, Set.of()));
        assertEquals(List.of("1 mixin handler(s) on Minecraft's own classes are offered to the same places of the modern game when the coremod's own list names their mixin: "
                + "RainMixin.storm$draw"), VanillaMixinHooks.finish(rows, new HashMap<>(), Set.of(), UnaryOperator.identity()));
    }

    /** A late loader's handlers have no place at the run time (it asks early loaders only), and a config plugin decides on its own. */
    @Test
    void aListNobodyAsksForIsNotGuessed() {
        drawing("RETURN");
        listedInCode("com/gtnewhorizon/gtnhmixins/ILateMixinLoader", "");
        assertEquals(List.of(), extract());
        listedInCode(EARLY, "\"plugin\":\"mod.Plugin\",");
        assertEquals(List.of(), extract());
    }

    /** A handler that calls {@code owner.open()}; the class and the method have the given access. */
    private List<VanillaMixinHooks.Row> calling(String owner, int classAccess, int methodAccess) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = classAccess;
        n.name = owner;
        n.superName = "java/lang/Object";
        MethodNode open = new MethodNode(ACC_STATIC | methodAccess, "open", "()V", null, null);
        open.visitInsn(RETURN);
        open.visitMaxs(0, 0);
        n.methods.add(open);
        classes.put(owner, bytes(n));
        MethodNode h = handler("storm$open", "(FL" + CI + ";)V", inject("TAIL"));
        h.visitMethodInsn(INVOKESTATIC, owner, "open", "()V", false);
        h.visitInsn(RETURN);
        h.visitMaxs(0, 3);
        return extract();
    }

    private void refused(List<VanillaMixinHooks.Row> rows, String why) {
        assertEquals(1, rows.size());
        assertEquals(why, rows.get(0).reason());
        assertFalse(classes.keySet().stream().anyMatch(c -> c.startsWith(VanillaMixinHooks.PACKAGE)));
    }

    /** The copy is in another package: it would end in an IllegalAccessError in the middle of a frame. */
    @Test
    void aMemberOnlyThePackageSeesIsReported() {
        refused(calling("mod/mixins/Helper", ACC_PUBLIC, 0), "a member only its package sees");
    }

    @Test
    void aClassOnlyThePackageSeesIsReported() {
        refused(calling("mod/mixins/Helper", 0, ACC_PUBLIC), "a class only its package sees");
    }

    @Test
    void aClassInsideTheMixinIsReported() {
        refused(calling(MIXIN + "$1", ACC_PUBLIC, ACC_PUBLIC), "a class inside the mixin");
    }

    @Test
    void aPublicMemberIsCarriedOver() throws Exception {
        assertEquals(null, calling("mod/mixins/Helper", ACC_PUBLIC, ACC_PUBLIC).get(0).reason());
        copied();
    }

    @Test
    void whatThePlayerMaySwitchOffIsNeverRun() {
        drawing("RETURN");
        config("\"plugin\":\"mod.Plugin\",");
        assertEquals("", list(extract(), Set.of(MIXIN)));
        config("");
        registration(true);
        assertEquals("", list(extract(), Set.of(MIXIN)));
    }

    private static final String CIR = "org/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable", RB = "net/minecraft/client/renderer/RenderBlocks", BLOCK = "net/minecraft/block/Block";

    private void on(String target) {
        mixin.invisibleAnnotations = new ArrayList<>(List.of(annotation(M + "Mixin;", "value", List.of(Type.getObjectType(target)))));
    }

    /** What a hook uses of Mixin's CallbackInfoReturnable, which the loader's tests do not have: given to it under Mixin's name. */
    public static class Returnable {
        private Object value;
        private boolean cancelled;

        public Returnable(String id, boolean cancellable) {}

        public Returnable(String id, boolean cancellable, float value) {
            this.value = value;
        }

        public void setReturnValue(Object value) {
            this.value = value;
            cancelled = true;
        }

        public boolean isCancelled() {
            return cancelled;
        }

        public Object getReturnValue() {
            return value;
        }

        public float getReturnValueF() {
            return value == null ? 0F : (Float) value;
        }
    }

    private static byte[] returnable() throws java.io.IOException {
        ClassWriter w = new ClassWriter(0);
        new ClassReader(Returnable.class.getName()).accept(new org.objectweb.asm.commons.ClassRemapper(w,
                new org.objectweb.asm.commons.SimpleRemapper(Type.getInternalName(Returnable.class), CIR)), 0);
        return w.toByteArray();
    }

    /** The place's hook as the game would call it: the copied class, loaded beside the callback class. */
    private Object call(String name, Class<?>[] types, Object... values) throws Exception {
        byte[] code = bytes(copied()), callback = returnable();
        Class<?> c = new ClassLoader(getClass().getClassLoader()) {
            Class<?> define() {
                defineClass(null, callback, 0, callback.length);
                return defineClass(null, code, 0, code.length);
            }
        }.define();
        return c.getMethod(name, types).invoke(null, values);
    }

    /** {@code if (x > 0) cir.setReturnValue(x > 5)}: the method returns with it, or goes on. */
    @Test
    void aResultSetAtTheStartEndsTheMethodWithIt() throws Exception {
        on("net/minecraftforge/client/ForgeHooksClient");
        MethodNode h = handler("storm$take", "(IL" + CIR + ";)V", annotation(M + "injection/Inject;", "method", List.of("renderInventoryItem"),
                "at", List.of(annotation(M + "injection/At;", "value", "HEAD")), "cancellable", true));
        h.signature = "(IL" + CIR + "<Ljava/lang/Boolean;>;)V";
        h.access = ACC_PRIVATE | ACC_STATIC;
        var end = new org.objectweb.asm.Label();
        h.visitVarInsn(ILOAD, 0);
        h.visitJumpInsn(IFLE, end);
        h.visitVarInsn(ALOAD, 1);
        h.visitVarInsn(ILOAD, 0);
        h.visitInsn(ICONST_5);
        h.visitInsn(IDIV);
        h.visitMethodInsn(INVOKESTATIC, "java/lang/Integer", "valueOf", "(I)Ljava/lang/Integer;", false);
        h.visitMethodInsn(INVOKEVIRTUAL, CIR, "setReturnValue", "(Ljava/lang/Object;)V", false);
        h.visitLabel(end);
        h.visitFrame(F_SAME, 0, null, 0, null);
        h.visitInsn(RETURN);
        h.visitMaxs(3, 2);
        var rows = extract();
        assertEquals("net/minecraftforge/client/ForgeHooksClient.renderInventoryItem(I)Z#head-result\t" + copied().name + "\tat$storm$take\t(I)[Ljava/lang/Object;\t\n",
                list(rows, Set.of(MIXIN)));
        assertEquals(null, call("at$storm$take", new Class<?>[] {int.class}, 0), "the handler left the method alone");
        assertEquals(List.of(2), List.of((Object[]) call("at$storm$take", new Class<?>[] {int.class}, 10)));
    }

    /** {@code cir.setReturnValue(cir.getReturnValue() * 2)} for a positive partial tick: the result comes first and the new one goes back. */
    @Test
    void aResultLookedAtAtTheEndIsPassedThrough() throws Exception {
        MethodNode h = handler("storm$fov", "(FL" + CIR + ";)V", annotation(M + "injection/Inject;", "method", List.of("getFov(F)F"),
                "at", List.of(annotation(M + "injection/At;", "value", "RETURN")), "cancellable", true));
        h.access = ACC_PRIVATE | ACC_STATIC;
        var end = new org.objectweb.asm.Label();
        h.visitVarInsn(FLOAD, 0);
        h.visitInsn(FCONST_0);
        h.visitInsn(FCMPL);
        h.visitJumpInsn(IFLE, end);
        h.visitVarInsn(ALOAD, 1);
        h.visitVarInsn(ALOAD, 1);
        h.visitMethodInsn(INVOKEVIRTUAL, CIR, "getReturnValueF", "()F", false);
        h.visitInsn(FCONST_2);
        h.visitInsn(FMUL);
        h.visitMethodInsn(INVOKESTATIC, "java/lang/Float", "valueOf", "(F)Ljava/lang/Float;", false);
        h.visitMethodInsn(INVOKEVIRTUAL, CIR, "setReturnValue", "(Ljava/lang/Object;)V", false);
        h.visitLabel(end);
        h.visitFrame(F_SAME, 0, null, 0, null);
        h.visitInsn(RETURN);
        h.visitMaxs(3, 2);
        var rows = extract();
        assertEquals(ER + ".getFov(F)F#tail\t" + copied().name + "\tat$storm$fov\t(FF)F\tresult\n", list(rows, Set.of(MIXIN)));
        Class<?>[] two = {float.class, float.class};
        assertEquals(140F, call("at$storm$fov", two, 70F, 1F));
        assertEquals(70F, call("at$storm$fov", two, 70F, 0F), "a handler that sets nothing keeps the result");
    }

    private static final String LIST = "net/minecraft/server/management/PlayerList", JOIN = "initializeConnectionToPlayer(Lnet/minecraft/network/NetworkManager;"
            + "Lnet/minecraft/entity/player/EntityPlayerMP;Lnet/minecraft/network/NetHandlerPlayServer;)V";

    /** A handler right before a packet is made while a player joins, named without its method's descriptor. */
    private List<VanillaMixinHooks.Row> beforeThePacket(String packet) {
        on(LIST);
        MethodNode h = handler("storm$joins", JOIN.substring(JOIN.indexOf('('), JOIN.indexOf(')')) + "L" + CI + ";)V", annotation(M + "injection/Inject;",
                "method", List.of("initializeConnectionToPlayer"), "at", List.of(annotation(M + "injection/At;", "value", "INVOKE", "target",
                        "Lnet/minecraft/network/play/server/" + packet + ";<init>(I)V", "shift", new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", "BEFORE"}))));
        h.visitInsn(RETURN);
        h.visitMaxs(0, 5);
        return extract();
    }

    @Test
    void aHandlerRightBeforeAKnownCallIsAHook() {
        var rows = beforeThePacket("SPacketHeldItemChange");
        assertEquals(1, rows.size(), rows.toString());
        assertEquals(LIST + "." + JOIN + "#before:new net/minecraft/network/play/server/SPacketHeldItemChange(I)V", rows.get(0).site());
        assertEquals(JOIN.substring(JOIN.indexOf('('), JOIN.indexOf(')')) + ")Z", rows.get(0).desc(), "it answers whether the handler ended the method");
    }

    @Test
    void aHandlerBeforeACallWithoutAPlaceIsReported() {
        var rows = beforeThePacket("SPacketOther");
        assertEquals(1, rows.size(), rows.toString());
        assertEquals("a place with shift", rows.get(0).reason());
    }

    private static final String GAME = "net/minecraft/client/Minecraft", RESOLUTION = "net/minecraft/client/gui/ScaledResolution";

    private static AnnotationNode at(String value, String target, Object... more) {
        var at = annotation(M + "injection/At;", "value", value, "target", target);
        at.values.addAll(Arrays.asList(more));
        return at;
    }

    private void empty(MethodNode h, int locals) {
        h.visitInsn(RETURN);
        h.visitMaxs(0, locals);
    }

    @Test
    void aHandlerAfterAKnownCallCanEndTheMethod() throws Exception {
        on(GAME);
        empty(handler("storm$keys", "(L" + CI + ";)V", annotation(M + "injection/Inject;", "method", List.of("func_71407_l()V"), "at",
                List.of(at("INVOKE", "L" + GAME + ";func_184118_az()V", "shift", new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", "AFTER"})))), 2);
        var rows = extract();
        copied();
        assertEquals(List.of(GAME + ".func_71407_l()V#after:func_184118_az()V ()Z"), rows.stream().map(r -> r.site() + " " + r.desc()).toList());
    }

    @Test
    void aHandlerBeforeAFieldIsReadTakesTheLocalsInOrder() throws Exception {
        on(ER);
        String hud = "Lnet/minecraft/client/settings/GameSettings;field_74319_N:Z";
        empty(handler("storm$tint", "(FJL" + CI + ";ZL" + RESOLUTION + ";II)V", annotation(M + "injection/Inject;", "method", List.of("func_181560_a(FJ)V"), "at",
                List.of(at("FIELD", hud, "opcode", GETFIELD)))), 9);
        var rows = extract();
        copied();
        assertEquals(List.of(ER + ".func_181560_a(FJ)V#before:field_74319_N:Z (FJZL" + RESOLUTION + ";II)Z"), rows.stream().map(r -> r.site() + " " + r.desc()).toList());
    }

    @Test
    void aHandlerThatTakesOtherLocalsIsReported() {
        on(ER);
        empty(handler("storm$tint", "(FJL" + CI + ";I)V", annotation(M + "injection/Inject;", "method", List.of("func_181560_a(FJ)V"), "at",
                List.of(at("FIELD", "Lnet/minecraft/client/settings/GameSettings;field_74319_N:Z", "opcode", GETFIELD)))), 6);
        refused(extract(), "captured values");
    }

    /** A method of the patched class under a name of the mixin: the copy calls it on the object by its own name. */
    @Test
    void anInvokerCallsThePatchedClass() throws Exception {
        on(ER);
        MethodNode own = new MethodNode(ACC_PROTECTED | ACC_ABSTRACT, "storm$slotAt", "(I)I", null, null);
        own.visibleAnnotations = new ArrayList<>(List.of(annotation(M + "gen/Invoker;", "value", "func_9_")));
        mixin.methods.add(own);
        MethodNode h = handler("storm$click", "(IL" + CI + ";)V", annotation(M + "injection/Inject;", "method", List.of("func_2_(I)V"), "at",
                List.of(annotation(M + "injection/At;", "value", "HEAD")), "cancellable", true));
        h.visitVarInsn(ALOAD, 0);
        h.visitVarInsn(ILOAD, 1);
        h.visitMethodInsn(INVOKEVIRTUAL, MIXIN, "storm$slotAt", "(I)I", false);
        h.visitInsn(POP);
        h.visitInsn(RETURN);
        h.visitMaxs(2, 3);
        var rows = extract();
        ClassNode n = copied();
        assertEquals(List.of("null " + ER + ".func_2_(I)V#head-cancel (L" + ER + ";I)Z"), rows.stream().map(r -> r.reason() + " " + r.site() + " " + r.desc()).toList());
        assertTrue(n.methods.stream().flatMap(m -> Arrays.stream(m.instructions.toArray())).anyMatch(i -> i instanceof org.objectweb.asm.tree.MethodInsnNode c
                && c.owner.equals(ER) && c.name.equals("func_9_") && c.desc.equals("(I)I")), "the patched class's own method is called");
    }

    /** A constant of a 1.12.2 method is a hook where the run time has the place. */
    @Test
    void aKnownConstantOf1122IsAHook() throws Exception {
        on(GAME);
        changing("views", "(I)I", annotation(M + "injection/ModifyConstant;", "method", List.of("func_184117_aA()V"),
                "constant", List.of(annotation(M + "injection/Constant;", "intValue", 2))), false);
        var rows = extract();
        copied();
        assertEquals(List.of(GAME + ".func_184117_aA()V#const:2 ()I"), rows.stream().map(r -> r.site() + " " + r.desc()).toList());
    }

    /** GTNHLib's block models: after the bounds are set, with the render type the method has in a local variable. */
    private List<VanillaMixinHooks.Row> afterTheBounds(String local, String extra) {
        on(RB);
        MethodNode h = handler("storm$draw", "(L" + BLOCK + ";IIIL" + CIR + ";I)V", annotation(M + "injection/Inject;", "method", List.of("func_147805_b(L" + BLOCK + ";III)Z"),
                "at", List.of(annotation(M + "injection/At;", "value", "INVOKE", "target", "L" + RB + ";func_147775_a(L" + BLOCK + ";)V",
                        "shift", new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", "AFTER"})), "cancellable", true));
        h.visitVarInsn(ALOAD, 5);
        h.visitVarInsn(ILOAD, 6);
        h.visitMethodInsn(INVOKESTATIC, "java/lang/Integer", "valueOf", "(I)Ljava/lang/Integer;", false);
        h.visitMethodInsn(INVOKEVIRTUAL, CIR, "setReturnValue", "(Ljava/lang/Object;)V", false);
        h.visitInsn(RETURN);
        h.visitMaxs(2, 7);
        @SuppressWarnings("unchecked")
        List<AnnotationNode>[] on = new List[6];
        on[5] = List.of(extra == null ? annotation("Lcom/llamalad7/mixinextras/sugar/Local;", "name", List.of(local))
                : annotation("Lcom/llamalad7/mixinextras/sugar/Local;", "name", List.of(local), extra, 1));
        h.invisibleParameterAnnotations = on;
        return extract();
    }

    @Test
    void aLocalVariableThePlaceHasIsGiven() throws Exception {
        var rows = afterTheBounds("l", null);
        assertEquals(RB + ".func_147805_b(L" + BLOCK + ";III)Z#after:func_147775_a(L" + BLOCK + ";)V\t" + copied().name
                + "\tat$storm$draw\t(L" + BLOCK + ";IIII)[Ljava/lang/Object;\t\n", list(rows, Set.of(MIXIN)));
    }

    /** Nothing is made up for a value the place does not have. */
    @Test
    void anotherLocalVariableIsReported() {
        refused(afterTheBounds("meta", null), "captured values");
    }

    @Test
    void aLocalVariableFoundAnotherWayIsReported() {
        refused(afterTheBounds("l", "ordinal"), "captured values");
    }
}
