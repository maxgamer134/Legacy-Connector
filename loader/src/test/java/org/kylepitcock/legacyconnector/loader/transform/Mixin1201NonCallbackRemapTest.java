package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Injectors without a callback into vanilla methods whose parameters 1.21.1 reshaped (M rows of mixin-targets.tsv): a {@code @Redirect} or
 * {@code @ModifyConstant} acts inside the body, so only its selector moves; a {@code @ModifyVariable} at HEAD of a parameter the row rebuilds becomes a HEAD
 * injection handed the rebuilt value. 1.16 shapes (LevelRenderer.renderLevel with the pose stack and partial tick, renderSky(PoseStack, float)) after the
 * 1.16.5 forward stages, run through the whole proof against the real 1.21.1 member index.
 */
class Mixin1201NonCallbackRemapTest implements Opcodes {
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    private static final String MODIFY_VARIABLE = "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;";
    private static final String MODIFY_CONSTANT = "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String AT = "Lorg/spongepowered/asm/mixin/injection/At;";
    private static final String LEVEL_RENDERER = "net/minecraft/client/renderer/LevelRenderer";
    private static final String POSE = "Lcom/mojang/blaze3d/vertex/PoseStack;";
    private static final String OLD_RENDER_LEVEL = "renderLevel(" + POSE + "FJZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;"
            + "Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;)V";
    private static final String NEW_RENDER_LEVEL = "renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;"
            + "Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V";

    private static ClassNode mixin(String name, String target) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = "java/lang/Object";
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        a.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(a));
        return n;
    }

    /** A handler returning its first argument (or a constant), annotated with {@code injector(method = selector, at = at)}. */
    private static MethodNode handler(ClassNode n, String name, String desc, String injector, String selector, AnnotationNode at, Object... extra) {
        MethodNode m = new MethodNode(ACC_PRIVATE, name, desc, null, null);
        Type ret = Type.getReturnType(desc);
        Type[] args = Type.getArgumentTypes(desc);
        if (args.length > 0 && args[0].equals(ret)) m.instructions.add(new VarInsnNode(ret.getOpcode(ILOAD), 1));
        else m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ret.getOpcode(IRETURN)));
        m.maxLocals = 8;
        m.maxStack = 2;
        AnnotationNode a = new AnnotationNode(injector);
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(selector))));
        if (at != null) {
            a.values.add("at");
            a.values.add(at);
        }
        a.values.addAll(List.of(extra));
        m.invisibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(m);
        return m;
    }

    private static AnnotationNode at(String value, String target) {
        AnnotationNode at = new AnnotationNode(AT);
        at.values = new ArrayList<>(List.of("value", value));
        if (target != null) at.values.addAll(List.of("target", target));
        return at;
    }

    private static Mixin1201.Stats run(ClassNode n) {
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        return st;
    }

    @SuppressWarnings("unchecked")
    private static String selector(AnnotationNode a) {
        return (String) ((List<Object>) a.values.get(a.values.indexOf("method") + 1)).get(0);
    }

    @Test
    void aRedirectInsideAReshapedMethodOnlyMovesItsSelector() {
        ClassNode n = mixin("m/EntitiesMixin", LEVEL_RENDERER);
        MethodNode h = handler(n, "filterEntities", "(Lnet/minecraft/client/multiplayer/ClientLevel;)Ljava/lang/Iterable;", REDIRECT, OLD_RENDER_LEVEL,
                at("INVOKE", "Lnet/minecraft/client/multiplayer/ClientLevel;entitiesForRendering()Ljava/lang/Iterable;"));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertEquals(NEW_RENDER_LEVEL, selector(h.invisibleAnnotations.get(0)));
        assertEquals(REDIRECT, h.invisibleAnnotations.get(0).desc);
    }

    @Test
    void aRedirectThatCapturesTheTargetsArgumentsStaysDropped() {
        ClassNode n = mixin("m/CaptureMixin", LEVEL_RENDERER);
        handler(n, "filterEntities", "(Lnet/minecraft/client/multiplayer/ClientLevel;" + POSE + "F)Ljava/lang/Iterable;", REDIRECT, OLD_RENDER_LEVEL,
                at("INVOKE", "Lnet/minecraft/client/multiplayer/ClientLevel;entitiesForRendering()Ljava/lang/Iterable;"));
        assertEquals(1, run(n).repair.dropped, "the handler reads the old parameters, which the new target does not hand over");
    }

    @Test
    void aRedirectOfACall121NoLongerMakesStaysDropped() {
        // 1.16 GUI code called the inherited static fill(PoseStack, ...); 1.20 draws through GuiGraphics, so the point is never found
        ClassNode n = mixin("m/GoneCallMixin", LEVEL_RENDERER);
        handler(n, "noCall", "(Lnet/minecraft/client/multiplayer/ClientLevel;)Ljava/lang/Iterable;", REDIRECT, OLD_RENDER_LEVEL,
                at("INVOKE", "Lnet/minecraft/client/multiplayer/ClientLevel;entitiesForRendering(" + POSE + ")Ljava/lang/Iterable;"));
        assertEquals(1, run(n).repair.dropped);
    }

    @Test
    void aModifyConstantOfThe116SkyFollowsItsRow() {
        ClassNode n = mixin("m/SkyMixin", LEVEL_RENDERER);
        AnnotationNode constant = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Constant;");
        constant.values = new ArrayList<>(List.of("floatValue", 100.0F));
        MethodNode h = handler(n, "skySize", "(F)F", MODIFY_CONSTANT, "renderSky(" + POSE + "F)V", null, "constant", new ArrayList<Object>(List.of(constant)));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        assertTrue(selector(h.invisibleAnnotations.get(0)).startsWith("renderSky(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;F"));
    }

    @Test
    void aModifyVariableOfARebuiltParameterBecomesAHeadInjection() {
        ClassNode n = mixin("m/PoseMixin", LEVEL_RENDERER);
        handler(n, "rememberPose", "(" + POSE + ")" + POSE, MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null));
        handler(n, "rememberPartialTick", "(F)F", MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        for (String name : new String[] {"rememberPose", "rememberPartialTick"}) {
            MethodNode w = method(n, name + "$mcc1201head");
            assertNotNull(w, name + " has its HEAD wrapper");
            assertEquals(1, n.methods.stream().filter(m -> m.name.startsWith(name + "$")).count(), "one wrapper, one path");
            AnnotationNode a = w.invisibleAnnotations.get(0);
            assertEquals(INJECT, a.desc);
            assertEquals(NEW_RENDER_LEVEL, selector(a));
            assertTrue(w.desc.endsWith("Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V"));
            boolean callsHandler = false;
            for (AbstractInsnNode i : w.instructions) callsHandler |= i instanceof MethodInsnNode mi && mi.name.equals(name);
            assertTrue(callsHandler);
        }
        for (MethodNode m : n.methods) {
            if (!m.name.startsWith("remember") || m.name.contains("$")) continue;
            assertTrue(m.invisibleAnnotations == null || m.invisibleAnnotations.stream().noneMatch(x -> x.desc.equals(MODIFY_VARIABLE)), "the old injector left " + m.name);
        }
    }

    @Test
    void anOrdinalSelectsTheRebuiltParameter() {
        ClassNode n = mixin("m/OrdinalTickMixin", LEVEL_RENDERER);
        handler(n, "firstFloat", "(F)F", MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null), "ordinal", 0);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        MethodNode w = method(n, "firstFloat$mcc1201head");
        assertNotNull(w, String.valueOf(st.repair.notes));
        assertEquals(NEW_RENDER_LEVEL, selector(w.invisibleAnnotations.get(0)));
        boolean tick = false;
        for (AbstractInsnNode i : w.instructions) tick |= i instanceof MethodInsnNode mi && mi.name.equals("partialTick");
        assertTrue(tick, "the float is rebuilt from the DeltaTracker");
    }

    @Test
    void anOrdinalOfAKeptParameterFollowsItsNewPlace() {
        // renderClouds(PoseStack, Matrix4f, float, double x3) -> (PoseStack, Matrix4f, Matrix4f, float, double x3): the second double is still the second double
        ClassNode n = mixin("m/CloudsMixin", LEVEL_RENDERER);
        String old = "renderClouds(" + POSE + "Lorg/joml/Matrix4f;FDDD)V";
        MethodNode h = handler(n, "cloudY", "(D)D", MODIFY_VARIABLE, old, at("HEAD", null), "ordinal", 1);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        assertEquals(MODIFY_VARIABLE, h.invisibleAnnotations.get(0).desc, "still a @ModifyVariable");
        assertEquals("renderClouds(" + POSE + "Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V", selector(h.invisibleAnnotations.get(0)));
        assertTrue(n.methods.stream().noneMatch(m -> m.name.contains("$")), "no wrapper");
    }

    @Test
    void aKeptParameterKeepsTheModifyVariable() {
        // renderLevel's Camera is parameter 4 before and 2 after; the handler still replaces it
        ClassNode n = mixin("m/CameraMixin", LEVEL_RENDERER);
        MethodNode h = handler(n, "camera", "(Lnet/minecraft/client/Camera;)Lnet/minecraft/client/Camera;", MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        assertEquals(MODIFY_VARIABLE, h.invisibleAnnotations.get(0).desc);
        assertEquals(NEW_RENDER_LEVEL, selector(h.invisibleAnnotations.get(0)));
        assertTrue(n.methods.stream().noneMatch(m -> m.name.contains("$")), "no wrapper");
    }

    @Test
    void aKeptParameterWhoseTypeTheNewMethodRepeatsIsNotGuessed() {
        // renderClouds gained a second Matrix4f: an implicit selection of the Matrix4f would be ambiguous, so the injector is not moved
        ClassNode n = mixin("m/CloudsMatrixMixin", LEVEL_RENDERER);
        String old = "renderClouds(" + POSE + "Lorg/joml/Matrix4f;FDDD)V";
        handler(n, "matrix", "(Lorg/joml/Matrix4f;)Lorg/joml/Matrix4f;", MODIFY_VARIABLE, old, at("HEAD", null));
        Mixin1201.Stats st = run(n);
        assertEquals(1, st.repair.dropped, String.valueOf(st.repair.notes));
        assertTrue(n.methods.stream().noneMatch(m -> m.name.contains("$")), "no wrapper");
    }

    @Test
    void theHeadInjectionKeepsRequireAndVisibility() {
        ClassNode n = mixin("m/RequiredPoseMixin", LEVEL_RENDERER);
        MethodNode h = handler(n, "pose", "(" + POSE + ")" + POSE, MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null), "require", 1);
        // compiled with a runtime-visible copy of the annotation
        h.visibleAnnotations = h.invisibleAnnotations;
        h.invisibleAnnotations = null;
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        MethodNode w = method(n, "pose$mcc1201head");
        assertNotNull(w, String.valueOf(st.repair.notes));
        assertTrue(w.invisibleAnnotations == null || w.invisibleAnnotations.isEmpty());
        AnnotationNode a = w.visibleAnnotations.get(0);
        assertEquals(INJECT, a.desc);
        // the require moved with the injection; like every require of a translated mixin it is then relaxed to 0
        assertTrue(a.values.contains("require"), String.valueOf(a.values));
        assertEquals(0, a.values.get(a.values.indexOf("require") + 1));
        assertTrue(h.visibleAnnotations.isEmpty(), "the @ModifyVariable left the handler");
    }

    @Test
    void twoHandlersOnOneMethodGetTheirOwnWrappersAndTheValuesComeFromTheRow() {
        ClassNode n = mixin("m/TwoCapturesMixin", LEVEL_RENDERER);
        handler(n, "pose", "(" + POSE + ")" + POSE, MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null));
        handler(n, "tick", "(F)F", MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        MethodNode wp = method(n, "pose$mcc1201head");
        MethodNode wt = method(n, "tick$mcc1201head");
        assertTrue(wp != null && wt != null && wp != wt, String.valueOf(st.repair.notes));
        assertEquals(2, st.repair.notes.stream().filter(s -> s.contains("its answer replaces nothing")).count(), "the report notes each injection");
        // helper without an argument (freshPoseStack@) and helper of a new parameter (partialTick@0: the DeltaTracker in slot 1)
        MethodInsnNode poseSource = firstStaticCall(wp);
        assertEquals("freshPoseStack", poseSource.name);
        assertEquals("()" + POSE, poseSource.desc);
        MethodInsnNode tickSource = firstStaticCall(wt);
        assertEquals("partialTick", tickSource.name);
        assertEquals("(Lnet/minecraft/client/DeltaTracker;)F", tickSource.desc);
        assertTrue(tickSource.getPrevious() instanceof VarInsnNode v && v.getOpcode() == ALOAD && v.var == 1, "the DeltaTracker is handed to the helper");
        // the answer is discarded
        boolean pop = false;
        for (AbstractInsnNode i : wt.instructions) pop |= i.getOpcode() == POP;
        assertTrue(pop);
    }

    @Test
    void aStaticHandlerGetsAStaticWrapper() {
        ClassNode n = mixin("m/StaticTickMixin", LEVEL_RENDERER);
        MethodNode h = handler(n, "tick", "(F)F", MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null));
        h.access |= ACC_STATIC;
        h.instructions.clear();
        h.instructions.add(new VarInsnNode(FLOAD, 0));
        h.instructions.add(new InsnNode(FRETURN));
        Mixin1201.Stats st = run(n);
        MethodNode w = method(n, "tick$mcc1201head");
        assertNotNull(w, String.valueOf(st.repair.notes));
        assertTrue((w.access & ACC_STATIC) != 0, "static wrapper");
        MethodInsnNode tickSource = firstStaticCall(w);
        assertTrue(tickSource.getPrevious() instanceof VarInsnNode v && v.var == 0, "the DeltaTracker is slot 0 of a static wrapper");
        boolean callsStatic = false;
        for (AbstractInsnNode i : w.instructions) callsStatic |= i instanceof MethodInsnNode mi && mi.name.equals("tick") && mi.getOpcode() == INVOKESTATIC;
        assertTrue(callsStatic);
    }

    @Test
    void aSelectionByIndexOrNameIsLeftAlone() {
        ClassNode n = mixin("m/IndexedMixin", LEVEL_RENDERER);
        handler(n, "byIndex", "(F)F", MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null), "index", 2);
        handler(n, "byName", "(F)F", MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null), "name", new ArrayList<Object>(List.of("partialTicks")));
        run(n);
        assertTrue(n.methods.stream().noneMatch(m -> m.name.contains("$")), "no wrapper");
    }

    private static MethodInsnNode firstStaticCall(MethodNode m) {
        for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode mi && mi.getOpcode() == INVOKESTATIC) return mi;
        return null;
    }

    private static MethodNode method(ClassNode n, String name) {
        for (MethodNode m : n.methods) if (m.name.equals(name)) return m;
        return null;
    }
}
