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
            MethodNode w = null;
            // the stage D head-capture pass (headCaptures, $mcc1201head) and the moved-variable remap ($mcc1165) build the same HEAD injection; either may take it
            for (MethodNode m : n.methods) if (m.name.equals(name + "$mcc1165") || m.name.equals(name + "$mcc1201head")) w = m;
            assertNotNull(w, name + " has its HEAD wrapper");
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
}
