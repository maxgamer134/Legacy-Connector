package org.kylebeep.legacyconnector.loader.transform.mixin1201;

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

/**
 * A mod's @Redirect of the quads the block renderer asks a model for (a part cut out of a wall's face for what is set into it): Forge 36's
 * {@code renderModelSmooth}/{@code renderModelFlat} and Forge 37/40's {@code tesselateWithAO}/{@code tesselateWithoutAO} without a render type follow to
 * 1.21.1's methods and call, with the layer 1.21.1 names as the current one while the hook runs.
 */
class BlockModelQuadsHook1201Test {
    private static final String RENDERER = "net/minecraft/client/renderer/block/ModelBlockRenderer";
    private static final String TARGET = "Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/client/resources/model/BakedModel;"
            + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lcom/mojang/blaze3d/vertex/VertexConsumer;Z%sJI";
    private static final String DATA = "Lnet/neoforged/neoforge/client/model/data/ModelData;";
    private static final String TYPE = "Lnet/minecraft/client/renderer/RenderType;";
    private static final String SOURCE = "Lnet/minecraft/util/RandomSource;";
    private static final String MODEL = "Lnet/minecraft/client/resources/model/BakedModel;";
    private static final String QUADS = "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;%s" + DATA + "%s";
    private static final String SHORT = "(" + String.format(TARGET, SOURCE) + ")V";
    private static final String LONG = "(" + String.format(TARGET, SOURCE) + DATA + TYPE + ")V";

    /** The block renderer as 1.21.1 has it: both methods twice, the short one only calling the long one. */
    private static final HostIndex INDEX = new HostIndex() {
        public boolean hasClass(String owner) {
            return owner.equals(RENDERER) || owner.equals("net/minecraft/client/resources/model/BakedModel");
        }

        public Lookup methods(String owner, String name) {
            if (owner.equals(RENDERER)) return name.startsWith("tesselateWith") ? new Lookup(List.of(SHORT, LONG), List.of(SHORT, LONG), true) : new Lookup(List.of(), List.of(), true);
            if (!hasClass(owner)) return null;
            List<String> quads = List.of("(" + String.format(QUADS, SOURCE, TYPE) + ")Ljava/util/List;");
            return name.equals("getQuads") ? new Lookup(quads, quads, true) : new Lookup(List.of(), List.of(), true);
        }

        public Boolean isStatic(String owner, String name, String desc) {
            return hasClass(owner) ? Boolean.FALSE : null;
        }

        public Boolean hasField(String owner, String name) {
            return null;
        }
    };

    private static void check(String oldName, String newName) {
        ClassNode node = new ClassNode();
        node.name = "mod/mixin/BlockModelCutMixin";
        // the call's own values, then every parameter of the method
        String desc = "(" + MODEL + String.format(QUADS, SOURCE, "") + String.format(TARGET, SOURCE) + DATA + ")Ljava/util/List;";
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "cutCoveredFaces", desc, null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", MODEL + "getQuads(" + String.format(QUADS, SOURCE, "") + ")Ljava/util/List;"));
        AnnotationNode a = new AnnotationNode(CallShape1201.REDIRECT);
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(oldName)), "at", at));
        h.visibleAnnotations = new ArrayList<>(List.of(a));
        h.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        h.instructions.add(new InsnNode(Opcodes.ARETURN));
        h.maxStack = 1;
        h.maxLocals = 1 + (Type.getArgumentsAndReturnSizes(desc) >> 2);
        node.methods.add(h);
        InjectionRepair.Counts counts = new InjectionRepair.Counts();
        assertTrue(InjectionRepair.run(node, List.of(RENDERER), INDEX, Map.of(), counts), counts.notes.toString());

        MethodNode hooked = null;
        for (MethodNode m : node.methods) if (m.visibleAnnotations != null && m.visibleAnnotations.contains(a)) hooked = m;
        assertNotNull(hooked, "the redirect is still there: " + counts.notes);
        assertEquals(List.of(newName + LONG), a.values.get(1), "the method that asks the model, not the short overload");
        assertEquals(MODEL + "getQuads(" + String.format(QUADS, SOURCE, TYPE) + ")Ljava/util/List;", at.values.get(3));
        assertEquals("(" + MODEL + String.format(QUADS, SOURCE, TYPE) + LONG.substring(1, LONG.indexOf(')')) + ")Ljava/util/List;", hooked.desc);
        // from the hooked method down to the mod's own: the layer is set before it and put back after it
        List<String> calls = new ArrayList<>();
        follow(node, hooked, calls);
        assertTrue(calls.indexOf("layered") >= 0 && calls.indexOf("layered") < calls.indexOf("cutCoveredFaces")
                && calls.indexOf("cutCoveredFaces") < calls.indexOf("unlayer"), calls.toString());
    }

    private static void follow(ClassNode node, MethodNode from, List<String> calls) {
        for (AbstractInsnNode in : from.instructions) {
            if (!(in instanceof MethodInsnNode c)) continue;
            calls.add(c.name);
            if (c.owner.equals(node.name)) for (MethodNode m : node.methods) if (m.name.equals(c.name) && m.desc.equals(c.desc)) follow(node, m, calls);
        }
    }

    @Test
    void theNamesOfForge36Follow() {
        check("renderModelSmooth", "tesselateWithAO");
        check("renderModelFlat", "tesselateWithoutAO");
    }

    @Test
    void theNamesOfForge40Follow() {
        check("tesselateWithAO", "tesselateWithAO");
        check("tesselateWithoutAO", "tesselateWithoutAO");
    }
}
