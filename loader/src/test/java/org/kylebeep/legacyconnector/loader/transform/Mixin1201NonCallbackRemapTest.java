package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    private static final String MODIFY_EXPRESSION = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";
    private static final String PARTIAL_TICK_CALL = "Lnet/minecraft/client/DeltaTracker;getGameTimeDeltaPartialTick(Z)F";
    private static final String AT = "Lorg/spongepowered/asm/mixin/injection/At;";
    private static final String SETUP_COLOR = "Lnet/minecraft/client/renderer/FogRenderer;setupColor(Lnet/minecraft/client/Camera;FLnet/minecraft/client/multiplayer/ClientLevel;IF)V";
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

    private static final String CHUNK_CACHE = "net/minecraft/client/multiplayer/ClientChunkCache";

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
    void aRedirectThatCapturesTheTargetsArgumentsGetsThemRebuilt() {
        ClassNode n = mixin("m/CaptureMixin", LEVEL_RENDERER);
        MethodNode h = handler(n, "filterEntities", "(Lnet/minecraft/client/multiplayer/ClientLevel;" + POSE + "F)Ljava/lang/Iterable;", REDIRECT, OLD_RENDER_LEVEL,
                at("INVOKE", "Lnet/minecraft/client/multiplayer/ClientLevel;entitiesForRendering()Ljava/lang/Iterable;"));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        MethodNode w = method(n, "filterEntities$mcc1201");
        assertNotNull(w, String.valueOf(st.repair.notes));
        // the call's receiver, then every new parameter of renderLevel (Mixin hands a redirect handler the target's parameters after the call's values)
        assertEquals("(Lnet/minecraft/client/multiplayer/ClientLevel;" + NEW_RENDER_LEVEL.substring(NEW_RENDER_LEVEL.indexOf('(') + 1, NEW_RENDER_LEVEL.indexOf(')'))
                + ")Ljava/lang/Iterable;", w.desc);
        AnnotationNode a = w.invisibleAnnotations.get(0);
        assertEquals(REDIRECT, a.desc);
        assertEquals(NEW_RENDER_LEVEL, selector(a));
        assertTrue(h.invisibleAnnotations.stream().noneMatch(x -> x.desc.equals(REDIRECT)), "the redirect left the mod's handler");
        // the old pose stack and partial tick are rebuilt by the row (cameraPose@5: a stack holding the frustum matrix; partialTick@0 of the DeltaTracker
        // in slot 2)
        List<String> helpers = new ArrayList<>();
        for (AbstractInsnNode i : w.instructions) if (i instanceof MethodInsnNode mi && mi.getOpcode() == INVOKESTATIC) helpers.add(mi.name);
        assertEquals(List.of("cameraPose", "partialTick"), helpers);
        MethodInsnNode tick = null;
        for (AbstractInsnNode i : w.instructions) if (i instanceof MethodInsnNode mi && mi.name.equals("partialTick")) tick = mi;
        assertTrue(tick.getPrevious() instanceof VarInsnNode v && v.var == 2, "the DeltaTracker follows the receiver");
        boolean calls = false;
        for (AbstractInsnNode i : w.instructions) calls |= i instanceof MethodInsnNode mi && mi.name.equals("filterEntities") && mi.desc.equals(h.desc);
        assertTrue(calls);
    }

    @Test
    void aRedirectCapturingAnOldParameterOfAnotherTypeStaysDropped() {
        ClassNode n = mixin("m/WrongCaptureMixin", LEVEL_RENDERER);
        handler(n, "filterEntities", "(Lnet/minecraft/client/multiplayer/ClientLevel;F)Ljava/lang/Iterable;", REDIRECT, OLD_RENDER_LEVEL,
                at("INVOKE", "Lnet/minecraft/client/multiplayer/ClientLevel;entitiesForRendering()Ljava/lang/Iterable;"));
        assertEquals(1, run(n).repair.dropped, "the float is not the target's first parameter: the handler does not capture a prefix of them");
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
        // ClientChunkCache.drop(int, int)'s chunk x: 1.21.1 takes a ChunkPos, which carries no replaced value (no rewrap), so the handler reads it at HEAD
        ClassNode n = mixin("m/DropMixin", CHUNK_CACHE);
        handler(n, "rememberX", "(I)I", MODIFY_VARIABLE, "drop(II)V", at("HEAD", null), "ordinal", 0);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped);
        for (String name : new String[] {"rememberX"}) {
            MethodNode w = method(n, name + "$mcc1201head");
            assertNotNull(w, name + " has its HEAD wrapper");
            assertEquals(1, n.methods.stream().filter(m -> m.name.startsWith(name + "$")).count(), "one wrapper, one path");
            AnnotationNode a = w.invisibleAnnotations.get(0);
            assertEquals(INJECT, a.desc);
            assertEquals("drop(Lnet/minecraft/world/level/ChunkPos;)V", selector(a));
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
    void aParameterTheNewMethodTakesFromACallBecomesAModifyExpressionValue() {
        // renderLevel's partial tick: 1.21.1 reads it from the DeltaTracker first thing (expr flag of the row), so the handler replaces that value
        ClassNode n = mixin("m/TickMixin", LEVEL_RENDERER);
        MethodNode h = handler(n, "partialTick", "(F)F", MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null), "require", 1);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        assertTrue(n.methods.stream().noneMatch(m -> m.name.contains("$")), "no wrapper: the handler keeps its (F)F shape");
        AnnotationNode a = h.invisibleAnnotations.get(0);
        assertEquals(MODIFY_EXPRESSION, a.desc);
        assertEquals(NEW_RENDER_LEVEL, selector(a));
        AnnotationNode point = (AnnotationNode) a.values.get(a.values.indexOf("at") + 1);
        assertEquals("INVOKE", point.values.get(point.values.indexOf("value") + 1));
        assertEquals(PARTIAL_TICK_CALL, point.values.get(point.values.indexOf("target") + 1));
        assertEquals(0, point.values.get(point.values.indexOf("ordinal") + 1));
        assertTrue(a.values.contains("require"), "the require moved with it");
        assertTrue(st.repair.notes.stream().anyMatch(x -> x.contains("@ModifyExpressionValue")), String.valueOf(st.repair.notes));
    }

    @Test
    void anOrdinalSelectsTheRebuiltParameter() {
        ClassNode n = mixin("m/OrdinalTickMixin", LEVEL_RENDERER);
        MethodNode h = handler(n, "firstFloat", "(F)F", MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null), "ordinal", 0);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        AnnotationNode a = h.invisibleAnnotations.get(0);
        assertEquals(MODIFY_EXPRESSION, a.desc, "the first float of the old method is the partial tick");
        assertTrue(!a.values.contains("ordinal"), "the variable ordinal does not carry over to the expression");
    }

    @Test
    void aNewObjectTheMethodMakesForTheParameterIsModified() {
        // GameRenderer.renderLevel(float, long, PoseStack): 1.21.1 makes that pose stack itself (the only new PoseStack of the method)
        ClassNode n = mixin("m/GamePoseMixin", "net/minecraft/client/renderer/GameRenderer");
        MethodNode h = handler(n, "pose", "(" + POSE + ")" + POSE, MODIFY_VARIABLE, "renderLevel(FJ" + POSE + ")V", at("HEAD", null));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        AnnotationNode a = h.invisibleAnnotations.get(0);
        assertEquals(MODIFY_EXPRESSION, a.desc);
        assertEquals("renderLevel(Lnet/minecraft/client/DeltaTracker;)V", selector(a));
        AnnotationNode point = (AnnotationNode) a.values.get(a.values.indexOf("at") + 1);
        assertEquals("NEW", point.values.get(point.values.indexOf("value") + 1));
        assertEquals("com/mojang/blaze3d/vertex/PoseStack", point.values.get(point.values.indexOf("target") + 1));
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
    void aLocalSelectedByOrdinalOfATypeTheRowKeepsInOrderMovesOn() {
        // 1.16's renderLevel took the partial tick and stored the render distance (floats 0 and 1); 1.21.1's stores both, in that order (sameLocals=F):
        // a @ModifyVariable of float 1 at the setupColor call (SecurityCraft's camera feed fog distance) is the same variable in the new method
        ClassNode n = mixin("m/FogDistanceMixin", LEVEL_RENDERER);
        MethodNode h = handler(n, "fog", "(F)F", MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("INVOKE", SETUP_COLOR), "ordinal", 1);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        assertEquals(MODIFY_VARIABLE, h.invisibleAnnotations.get(0).desc, "still a @ModifyVariable");
        assertEquals(NEW_RENDER_LEVEL, selector(h.invisibleAnnotations.get(0)));
        assertTrue(n.methods.stream().noneMatch(m -> m.name.contains("$")), "no wrapper");
    }

    private static final String TESSELATE_ARGS = "Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/client/resources/model/BakedModel;"
            + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;" + POSE + "Lcom/mojang/blaze3d/vertex/VertexConsumer;Z"
            + "Lnet/minecraft/util/RandomSource;JILnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;";
    private static final String OLD_TESSELATE = "tesselateBlock(" + TESSELATE_ARGS + "Z)V";
    private static final String GET_OFFSET = "Lnet/minecraft/world/level/block/state/BlockState;getOffset(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;";

    @Test
    void aBooleanAfterARemovedBooleanParameterIsRecountedAndTheUnreadCaptureIsCut() {
        // Forge 1.19.2's tesselateBlock took a last boolean 1.21.1 dropped (paramLocals=Z): the ambient-occlusion flag it stored was boolean 2 and is
        // boolean 1 now; the handler captured all 13 old arguments and never reads the dropped one, so it captures the 12 the new method takes
        ClassNode n = mixin("m/AdaptiveAoMixin", "net/minecraft/client/renderer/block/ModelBlockRenderer");
        MethodNode h = handler(n, "ao", "(Z" + TESSELATE_ARGS + "Z)Z", MODIFY_VARIABLE, OLD_TESSELATE, at("INVOKE", GET_OFFSET), "ordinal", 2);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, String.valueOf(st.repair.notes));
        AnnotationNode a = h.invisibleAnnotations.get(0);
        assertEquals(MODIFY_VARIABLE, a.desc, "still a @ModifyVariable");
        assertEquals("tesselateBlock(" + TESSELATE_ARGS + ")V", selector(a));
        assertEquals(1, a.values.get(a.values.indexOf("ordinal") + 1));
        assertEquals("(Z" + TESSELATE_ARGS + ")Z", h.desc);
    }

    @Test
    void aModifyVariableOfTheRemovedParameterIsDead() {
        // boolean 1 of the old method is the dropped parameter itself: 1.21.1 has no such value to replace
        ClassNode n = mixin("m/QueryFlagMixin", "net/minecraft/client/renderer/block/ModelBlockRenderer");
        handler(n, "query", "(Z" + TESSELATE_ARGS + "Z)Z", MODIFY_VARIABLE, OLD_TESSELATE, at("INVOKE", GET_OFFSET), "ordinal", 1);
        Mixin1201.Stats st = run(n);
        assertEquals(1, st.repair.dropped, String.valueOf(st.repair.notes));
    }

    @Test
    void aHandlerThatReadsTheRemovedParameterKeepsItsShapeAndIsDropped() {
        ClassNode n = mixin("m/ReadsQueryMixin", "net/minecraft/client/renderer/block/ModelBlockRenderer");
        MethodNode h = handler(n, "ao", "(Z" + TESSELATE_ARGS + "Z)Z", MODIFY_VARIABLE, OLD_TESSELATE, at("INVOKE", GET_OFFSET), "ordinal", 2);
        h.instructions.clear();
        h.instructions.add(new VarInsnNode(ILOAD, 15)); // the dropped flag: this 0, the value 1, the 12 kept arguments 2-14 (the long takes two)
        h.instructions.add(new InsnNode(IRETURN));
        Mixin1201.Stats st = run(n);
        assertEquals(1, st.repair.dropped, String.valueOf(st.repair.notes));
        assertEquals("(Z" + TESSELATE_ARGS + "Z)Z", h.desc);
    }

    @Test
    void aLocalOfATypeTheRowDoesNotVouchForIsNotMoved() {
        // the same point, a Matrix4f by ordinal: 1.21.1's renderLevel takes a second matrix, so the ordinal may name another variable
        ClassNode n = mixin("m/MatrixLocalMixin", LEVEL_RENDERER);
        handler(n, "matrix", "(Lorg/joml/Matrix4f;)Lorg/joml/Matrix4f;", MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("INVOKE", SETUP_COLOR), "ordinal", 0);
        Mixin1201.Stats st = run(n);
        assertEquals(1, st.repair.dropped, String.valueOf(st.repair.notes));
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
        ClassNode n = mixin("m/RequiredDropMixin", CHUNK_CACHE);
        MethodNode h = handler(n, "pose", "(I)I", MODIFY_VARIABLE, "drop(II)V", at("HEAD", null), "require", 1);
        h.invisibleAnnotations.get(0).values.addAll(List.of("ordinal", 0));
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
        // renderLevel's frame-time budget (nanoTime) and ClientChunkCache.drop(int, int)'s chunk x carry no replaced value in 1.21.1: both keep HEAD wrappers
        ClassNode n = mixin("m/TwoCapturesMixin", LEVEL_RENDERER);
        handler(n, "pose", "(J)J", MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null));
        handler(n, "pose2", "(J)J", MODIFY_VARIABLE, OLD_RENDER_LEVEL, at("HEAD", null));
        Mixin1201.Stats st = run(n);
        ClassNode g = mixin("m/ChunkDropMixin", "net/minecraft/client/multiplayer/ClientChunkCache");
        MethodNode x = handler(g, "chunkX", "(I)I", MODIFY_VARIABLE, "drop(II)V", at("HEAD", null));
        x.invisibleAnnotations.get(0).values.addAll(List.of("ordinal", 0));
        Mixin1201.Stats gt = run(g);
        assertEquals(0, st.repair.dropped + gt.repair.dropped, st.repair.notes + " " + gt.repair.notes);
        MethodNode wp = method(n, "pose$mcc1201head");
        MethodNode wp2 = method(n, "pose2$mcc1201head");
        MethodNode wt = method(g, "chunkX$mcc1201head");
        assertTrue(wp != null && wp2 != null && wp != wp2 && wt != null, st.repair.notes + " " + gt.repair.notes);
        assertEquals(2, st.repair.notes.stream().filter(s -> s.contains("its answer replaces nothing")).count(), "the report notes each injection");
        // helper without an argument (nanoTime@) and helper of a new parameter (chunkX@0: the ChunkPos in slot 1)
        MethodInsnNode poseSource = firstStaticCall(wp);
        assertEquals("()J", poseSource.desc, poseSource.name);
        MethodInsnNode tickSource = firstStaticCall(wt);
        assertEquals("chunkX", tickSource.name);
        assertEquals("(Lnet/minecraft/world/level/ChunkPos;)I", tickSource.desc);
        assertTrue(tickSource.getPrevious() instanceof VarInsnNode v && v.getOpcode() == ALOAD && v.var == 1, "the ChunkPos is handed to the helper");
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

    private static final String ARMOR_LAYER = "net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer";
    private static final String ARMOR_ARGS = POSE + "Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;"
            + "Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;";
    private static final String CALLBACK = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";

    @Test
    void anArmorHookFollowsTheOverloadNeoForgeDraws() {
        // the old renderArmorPiece is still declared, deprecated and uncalled: by full descriptor, or by name alone
        for (String old : List.of("renderArmorPiece(" + ARMOR_ARGS + ")V", "renderArmorPiece")) {
            for (AnnotationNode point : List.of(at("HEAD", null), at("INVOKE", "L" + ARMOR_LAYER + ";renderModel(" + POSE + "Lnet/minecraft/client/renderer/MultiBufferSource;"
                    + "ILnet/minecraft/world/item/ArmorItem;Lnet/minecraft/client/model/Model;ZFFFLnet/minecraft/resources/ResourceLocation;)V"))) {
                ClassNode n = mixin("m/ArmorMixin", ARMOR_LAYER);
                MethodNode h = handler(n, "drawOwnModel", "(" + ARMOR_ARGS + CALLBACK + ")V", INJECT, old, point);
                h.instructions.clear();
                h.instructions.add(new InsnNode(RETURN));
                Mixin1201.Stats st = run(n);
                assertEquals(0, st.repair.dropped, st.repair.notes.toString());
                MethodNode injected = n.methods.stream().filter(m -> m.invisibleAnnotations != null
                        && m.invisibleAnnotations.stream().anyMatch(a -> a.desc.equals(INJECT))).findFirst().orElseThrow();
                assertEquals("renderArmorPiece(" + ARMOR_ARGS + "FFFFFF)V", selector(injected.invisibleAnnotations.get(0)));
                assertEquals("(" + ARMOR_ARGS + "FFFFFF" + CALLBACK + ")V", injected.desc);
                if (point.values.contains("INVOKE")) assertTrue(point.values.get(3).toString().endsWith("renderModel(" + POSE
                        + "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/Model;ILnet/minecraft/resources/ResourceLocation;)V"));
            }
        }
    }

    @Test
    void aValueHookInTheArmorPieceMovesWithoutItsHandlerChanging() {
        ClassNode n = mixin("m/ArmorStackMixin", ARMOR_LAYER);
        String stack = "Lnet/minecraft/world/item/ItemStack;";
        MethodNode h = handler(n, "stack", "(" + stack + ")" + stack, MODIFY_EXPRESSION, "renderArmorPiece",
                at("INVOKE", "Lnet/minecraft/world/entity/LivingEntity;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)" + stack));
        assertEquals(0, run(n).repair.dropped);
        assertEquals("renderArmorPiece(" + ARMOR_ARGS + "FFFFFF)V", selector(h.invisibleAnnotations.get(0)));
        assertEquals("(" + stack + ")" + stack, h.desc);
    }

    /** The annotation of parameter {@code index} that shares a value between the mixin's hooks (MixinExtras). */
    @SuppressWarnings("unchecked")
    private static void share(MethodNode m, int index) {
        AnnotationNode share = new AnnotationNode("Lcom/llamalad7/mixinextras/sugar/Share;");
        share.values = new ArrayList<>(List.of("value", "item_by_slot"));
        m.invisibleParameterAnnotations = new List[Type.getArgumentTypes(m.desc).length];
        m.invisibleParameterAnnotations[index] = new ArrayList<>(List.of(share));
    }

    @Test
    void theTwoArmorHooksThatShareAValueMoveTogether() {
        // one hook stores the stack, the other draws the model with it: the second alone reads null and stops the game
        String stack = "Lnet/minecraft/world/item/ItemStack;";
        String ref = "Lcom/llamalad7/mixinextras/sugar/ref/LocalRef;";
        ClassNode n = mixin("m/SharedArmorMixin", ARMOR_LAYER);
        MethodNode store = handler(n, "store", "(" + stack + ref + ")" + stack, MODIFY_EXPRESSION, "renderArmorPiece",
                at("INVOKE", "Lnet/minecraft/world/entity/LivingEntity;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)" + stack));
        share(store, 1);
        MethodNode draw = handler(n, "draw", "(" + ARMOR_ARGS + CALLBACK + ref + ")V", INJECT, "renderArmorPiece", at("INVOKE", "L" + ARMOR_LAYER + ";renderModel(" + POSE
                + "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/item/ArmorItem;Lnet/minecraft/client/model/Model;ZFFFLnet/minecraft/resources/ResourceLocation;)V"));
        draw.instructions.clear();
        draw.instructions.add(new InsnNode(RETURN));
        draw.maxLocals = 9;
        share(draw, 7);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, st.repair.notes.toString());
        assertEquals("renderArmorPiece(" + ARMOR_ARGS + "FFFFFF)V", selector(store.invisibleAnnotations.get(0)));
        assertEquals("(" + stack + ref + ")" + stack, store.desc);
        assertNotNull(store.invisibleParameterAnnotations[1]);
        MethodNode injected = n.methods.stream().filter(m -> m.invisibleAnnotations != null
                && m.invisibleAnnotations.stream().anyMatch(a -> a.desc.equals(INJECT))).findFirst().orElseThrow();
        assertEquals("renderArmorPiece(" + ARMOR_ARGS + "FFFFFF)V", selector(injected.invisibleAnnotations.get(0)));
        assertEquals("(" + ARMOR_ARGS + "FFFFFF" + CALLBACK + ref + ")V", injected.desc);
        assertNotNull(injected.invisibleParameterAnnotations[13], "the shared value stays marked");
    }

    /** The armour pair again, with the storing hook at a call 1.21.1 no longer has; {@code id} is the storing hook's value. */
    private static ClassNode pairWithoutItsWriter(String id) {
        return pairWithout(id, true);
    }

    /** {@code writerGone} false: the hook at the missing call reads the value, the other sets it. */
    private static ClassNode pairWithout(String id, boolean writerGone) {
        String ref = "Lcom/llamalad7/mixinextras/sugar/ref/LocalRef;";
        ClassNode n = mixin("m/SharedArmorMixin", ARMOR_LAYER);
        for (String name : new String[] {"store", "draw"}) {
            AnnotationNode at = name.equals("store") ? at("INVOKE", "Lnet/minecraft/world/entity/LivingEntity;noSuchMethodAnyMore(I)V") : at("HEAD", null);
            MethodNode m = handler(n, name, "(" + CALLBACK + ref + ")V", INJECT, "renderArmorPiece", null, "at", new ArrayList<Object>(List.of(at)));
            boolean sets = name.equals("store") == writerGone;
            m.instructions.clear();
            m.instructions.add(new VarInsnNode(ALOAD, 2));
            if (sets) m.instructions.add(new InsnNode(ACONST_NULL));
            m.instructions.add(new MethodInsnNode(INVOKEINTERFACE, "com/llamalad7/mixinextras/sugar/ref/LocalRef", sets ? "set" : "get",
                    sets ? "(Ljava/lang/Object;)V" : "()Ljava/lang/Object;", true));
            if (!sets) m.instructions.add(new InsnNode(POP));
            m.instructions.add(new InsnNode(RETURN));
            m.maxLocals = 3;
            m.maxStack = 2;
            share(m, 1);
            if (name.equals("store")) m.invisibleParameterAnnotations[1].get(0).values = new ArrayList<>(List.of("value", id));
        }
        return n;
    }

    private static List<String> hooks(ClassNode n) {
        List<String> out = new ArrayList<>();
        for (MethodNode m : n.methods) if (m.invisibleAnnotations != null && m.invisibleAnnotations.stream().anyMatch(a -> a.desc.equals(INJECT))) out.add(m.name);
        return out;
    }

    @Test
    void aHookWhoseSharedValueNobodySetsAnyMoreIsLeftOutToo() {
        ClassNode own = pairWithoutItsWriter("another");
        Mixin1201.Stats kept = run(own);
        assertEquals(1, hooks(own).size(), "a hook with a value of its own stays: " + kept.repair.notes);

        ClassNode n = pairWithoutItsWriter("item_by_slot");
        Mixin1201.Stats st = run(n);
        assertEquals(List.of(), hooks(n), st.repair.notes.toString());
        assertTrue(st.repair.notes.stream().anyMatch(s -> s.contains(".draw(") && s.contains("shares the shared value")), st.repair.notes.toString());
    }

    @Test
    void aHookThatSetsASharedValueOutlivesItsReader() {
        ClassNode n = pairWithout("item_by_slot", false);
        Mixin1201.Stats st = run(n);
        assertEquals(1, hooks(n).size(), "it may do more than set the value: " + st.repair.notes);
    }

    /** One hook writes a field of the mixin, another reads it: only a reader without any writer left is left out. */
    @Test
    void aHookThatReadsAFieldNobodyWritesAnyMoreIsLeftOutToo() {
        for (String shape : new String[] {"writer gone", "reader gone", "set elsewhere"}) {
            ClassNode n = pairWithoutItsWriter("another");
            n.fields = new ArrayList<>(List.of(new org.objectweb.asm.tree.FieldNode(ACC_PRIVATE, "seen", "I", null, null)));
            for (MethodNode m : n.methods) {
                boolean writes = m.name.equals("store") != shape.equals("reader gone");
                m.invisibleParameterAnnotations = null;
                m.desc = "(" + CALLBACK + ")V";
                m.instructions.clear();
                m.instructions.add(new VarInsnNode(ALOAD, 0));
                if (writes) m.instructions.add(new InsnNode(ICONST_1));
                m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(writes ? PUTFIELD : GETFIELD, n.name, "seen", "I"));
                if (!writes) m.instructions.add(new InsnNode(POP));
                m.instructions.add(new InsnNode(RETURN));
            }
            if (shape.equals("set elsewhere")) {
                MethodNode setter = new MethodNode(ACC_PUBLIC, "setSeen", "(I)V", null, null);
                setter.instructions.add(new VarInsnNode(ALOAD, 0));
                setter.instructions.add(new VarInsnNode(ILOAD, 1));
                setter.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(PUTFIELD, n.name, "seen", "I"));
                setter.instructions.add(new InsnNode(RETURN));
                setter.maxLocals = setter.maxStack = 2;
                n.methods.add(setter);
            }
            Mixin1201.Stats st = run(n);
            assertEquals(shape.equals("writer gone") ? 0 : 1, hooks(n).size(), shape + " " + st.repair.notes);
            assertEquals(shape.equals("writer gone"), st.repair.notes.stream().anyMatch(s -> s.contains(".draw(") && s.contains("reads the field seen, set by store")), shape);
        }
    }

    /** The game calls the longer overloads: a view a mod holds still, a camera roll and a tooltip background hooked in the short ones never showed. */
    @Test
    void hooksInTheCameraAndTooltipOverloadsTheGameNoLongerCallsFollowTheCalledOnes() {
        ClassNode n = mixin("m/CameraMixin", "net/minecraft/client/Camera");
        MethodNode hold = handler(n, "hold", "(FF" + CALLBACK + ")V", INJECT, "setRotation", null, "at", new ArrayList<Object>(List.of(at("HEAD", null))), "cancellable", true);
        MethodNode roll = handler(n, "roll", "(F)F", "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", "setRotation",
                at("INVOKE", "Lorg/joml/Quaternionf;rotationYXZ(FFF)Lorg/joml/Quaternionf;"), "index", 2);
        String painter = "Lnet/minecraft/client/gui/GuiGraphics;";
        ClassNode t = mixin("m/TooltipMixin", "net/minecraft/client/gui/screens/inventory/tooltip/TooltipRenderUtil");
        MethodNode fill = handler(t, "fill", "(" + painter + "IIIIII" + CALLBACK + ")V", INJECT, "renderRectangle", null, "at", new ArrayList<Object>(List.of(at("HEAD", null))));
        fill.access |= ACC_STATIC;
        for (MethodNode m : List.of(hold, fill)) {
            m.instructions.clear();
            m.instructions.add(new InsnNode(RETURN));
        }
        Mixin1201.Stats camera = run(n), tooltip = run(t);
        assertEquals(0, camera.repair.dropped + tooltip.repair.dropped, camera.repair.notes + " " + tooltip.repair.notes);
        assertEquals("setRotation(FFF)V", selector(roll.invisibleAnnotations.get(0)));
        for (ClassNode c : List.of(n, t)) {
            MethodNode hook = c.methods.stream().filter(m -> m.invisibleAnnotations != null && m.invisibleAnnotations.stream().anyMatch(a -> a.desc.equals(INJECT))).findFirst().orElseThrow();
            String args = c == n ? "FFF" : painter + "IIIIIII";
            assertEquals((c == n ? "setRotation(" : "renderRectangle(") + args + ")V", selector(hook.invisibleAnnotations.stream().filter(a -> a.desc.equals(INJECT)).findFirst().orElseThrow()));
            assertEquals("(" + args + CALLBACK + ")V", hook.desc);
        }
    }

    /** The ghost pair of a mod: one hook picks the render type, the other wraps the model's draw and lowers the alpha; both share the type. */
    @Test
    void aWrappedModelDrawGetsTheColourFloatsAndKeepsItsSharedValue() {
        String type = "Lnet/minecraft/client/renderer/RenderType;";
        String ref = "Lcom/llamalad7/mixinextras/sugar/ref/LocalRef;";
        String operation = "Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;";
        String model = "Lnet/minecraft/client/model/EntityModel;";
        String draw = POSE + "Lcom/mojang/blaze3d/vertex/VertexConsumer;II";
        String render = "render(Lnet/minecraft/world/entity/LivingEntity;FF" + POSE + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V";
        ClassNode n = mixin("m/GhostMixin", "net/minecraft/client/renderer/entity/LivingEntityRenderer");
        MethodNode pick = handler(n, "pick", "(" + type + ref + ")" + type, MODIFY_EXPRESSION, render, at("INVOKE",
                "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getRenderType(Lnet/minecraft/world/entity/LivingEntity;ZZZ)" + type));
        share(pick, 1);
        MethodNode alpha = handler(n, "alpha", "(" + model + draw + "FFFF" + operation + ref + ")V", "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;",
                render, at("INVOKE", model + "renderToBuffer(" + draw + "FFFF)V"));
        alpha.instructions.clear();
        alpha.instructions.add(new InsnNode(RETURN));
        alpha.maxLocals = 12;
        share(alpha, 10);
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, st.repair.notes.toString());
        MethodNode wrapper = n.methods.stream().filter(m -> m.name.equals("alpha$mcc1201call")).findFirst().orElseThrow(() -> new AssertionError(st.repair.notes.toString()));
        assertEquals("(" + model + draw + "I" + operation + ref + ")V", wrapper.desc);
        assertNotNull(wrapper.invisibleParameterAnnotations[7], "the shared value stays marked on the method Mixin calls");
        assertEquals(1, pick.invisibleAnnotations.size(), "the partner stays: " + st.repair.notes);
    }

    /** A captured local keeps the name players have; the name a recompiled development game gives it is only an alias. */
    @Test
    void aShadowOfACapturedLocalKeepsThePlayersName() {
        String data = "Lnet/minecraft/client/multiplayer/ServerData;", listener = "net/minecraft/client/multiplayer/ServerStatusPinger$1";
        ClassNode n = mixin("m/StatusMixin", listener);
        org.objectweb.asm.tree.FieldNode captured = new org.objectweb.asm.tree.FieldNode(ACC_FINAL, "val$data", data, null, null);
        AnnotationNode shadow = new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;");
        captured.visibleAnnotations = new ArrayList<>(List.of(shadow));
        n.fields.add(captured);
        MethodNode keep = handler(n, "keep", "(Lnet/minecraft/network/protocol/status/ClientboundStatusResponsePacket;" + CALLBACK + ")V", INJECT, "handleStatusResponse", at("HEAD", null));
        keep.instructions.clear();
        keep.instructions.add(new VarInsnNode(ALOAD, 0));
        org.objectweb.asm.tree.FieldInsnNode read = new org.objectweb.asm.tree.FieldInsnNode(GETFIELD, n.name, "val$data", data);
        keep.instructions.add(read);
        keep.instructions.add(new InsnNode(POP));
        keep.instructions.add(new InsnNode(RETURN));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, st.repair.notes.toString());
        assertEquals("val$data", captured.name);
        assertEquals("val$data", read.name);
        assertEquals(List.of("aliases", List.of("val$serverData")), shadow.values);
        assertTrue(n.methods.contains(keep), st.repair.notes.toString());
        assertTrue(McMembers1201.get(listener).fields().contains("val$data:" + data));
        assertFalse(McMembers1201.get(listener).fields().contains("val$serverData:" + data));
    }

    /** The listener pingServer makes got two constructor parameters: a hook that keeps the ping's ServerData gets the old ones. */
    @Test
    void aHookInTheStatusListenersConstructorGetsTheOldParameters() {
        String data = "Lnet/minecraft/client/multiplayer/ServerData;", run = "Ljava/lang/Runnable;", address = "Ljava/net/InetSocketAddress;";
        String lead = "Lnet/minecraft/client/multiplayer/ServerStatusPinger;Lnet/minecraft/network/Connection;" + data + run;
        ClassNode n = mixin("m/StatusMixin", "net/minecraft/client/multiplayer/ServerStatusPinger$1");
        MethodNode keep = handler(n, "keep", "(" + lead + address + CALLBACK + ")V", INJECT, "<init>", null, "at", new ArrayList<Object>(List.of(at("RETURN", null))));
        keep.instructions.clear();
        keep.instructions.add(new VarInsnNode(ALOAD, 3));
        keep.instructions.add(new InsnNode(POP));
        keep.instructions.add(new InsnNode(RETURN));
        Mixin1201.Stats st = run(n);
        assertEquals(0, st.repair.dropped, st.repair.notes.toString());
        MethodNode hook = n.methods.stream().filter(m -> m.invisibleAnnotations != null && m.invisibleAnnotations.stream().anyMatch(a -> a.desc.equals(INJECT))).findFirst().orElseThrow();
        assertEquals("(" + lead + run + address + "Lnet/minecraft/client/multiplayer/resolver/ServerAddress;" + CALLBACK + ")V", hook.desc);
    }

    /** A tint: a colour channel of the model's draw goes back into the packed colour, not in place of it. */
    @Test
    void aModifiedColourChannelOfAModelDrawStaysAChannel() {
        String draw = POSE + "Lcom/mojang/blaze3d/vertex/VertexConsumer;II";
        ClassNode n = mixin("m/TintMixin", "net/minecraft/client/renderer/entity/LivingEntityRenderer");
        handler(n, "blue", "(F)F", "Lorg/spongepowered/asm/mixin/injection/ModifyArg;",
                "render(Lnet/minecraft/world/entity/LivingEntity;FF" + POSE + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
                at("INVOKE", "Lnet/minecraft/client/model/EntityModel;renderToBuffer(" + draw + "FFFF)V"), "index", 6);
        Mixin1201.Stats st = run(n);
        MethodNode wrapper = n.methods.stream().filter(m -> m.name.equals("blue$mcc1201arg")).findFirst().orElseThrow(() -> new AssertionError(st.repair.notes.toString()));
        assertEquals("(I)I", wrapper.desc);
        List<String> calls = new ArrayList<>();
        for (org.objectweb.asm.tree.AbstractInsnNode in : wrapper.instructions) if (in instanceof org.objectweb.asm.tree.MethodInsnNode c) calls.add(c.name + c.desc);
        assertEquals(List.of("colorBlue(I)F", "blue(F)F", "withBlue(IF)I"), calls);
    }

    /** An accessor interface that lost one accessor to a helper and keeps another: the calls of the kept one keep their cast, unless the interface left its config. */
    @Test
    void theCastToAnAccessorInterfaceThatStaysIsKept() {
        for (boolean left : new boolean[] {false, true}) {
            ClassNode accessor = mixin("m/ViewAccessor", LEVEL_RENDERER);
            accessor.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
            ClassNode caller = new ClassNode();
            caller.version = V17;
            caller.access = ACC_PUBLIC;
            caller.name = "m/Caller";
            caller.superName = "java/lang/Object";
            MethodNode call = new MethodNode(ACC_STATIC, "call", "(L" + LEVEL_RENDERER + ";)Ljava/lang/Object;", null, null);
            for (String name : new String[] {"getGone", "getKept"}) {
                call.instructions.add(new VarInsnNode(ALOAD, 0));
                call.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(CHECKCAST, "m/ViewAccessor"));
                call.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(INVOKEINTERFACE, "m/ViewAccessor", name, "()Ljava/lang/Object;", true));
                call.instructions.add(new InsnNode(name.equals("getGone") ? POP : ARETURN));
            }
            caller.methods.add(call);
            Mixin1201.Stats st = new Mixin1201.Stats();
            st.instanceStandIns.put("m/ViewAccessor.getGone()Ljava/lang/Object;", "helper");
            if (left) st.droppedClasses.add("m/ViewAccessor");
            Mixin1201.redirectStandIns(List.of(accessor, caller), st);
            long casts = java.util.stream.StreamSupport.stream(call.instructions.spliterator(), false).filter(in -> in.getOpcode() == CHECKCAST).count();
            assertEquals(left ? 0 : 1, casts);
        }
    }
}
