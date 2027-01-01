package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** A 1.16.5 mod's calls of playerAnimator 0.4 reach the 1.21.1 build: the old bending helper is the layer's, the rest the library's own. */
class PlayerAnimRows1165Test {
    private static final String LIB = "dev/kosmx/playerAnim/", OLD = LIB + "impl/IBendHelper", LAYER = "org/kylebeep/legacyconnector/compat/playeranim/";
    private static final String HELPER = "L" + LAYER + "IBendHelper;", PART = "Lnet/minecraft/client/model/geom/ModelPart;", SUPPLIER = "L" + LIB + "core/util/SetableSupplier;";

    @AfterEach
    void reset() {
        Mc1201Tables.setFallbackRoots(Set.of());
    }

    private static List<String> migrated(String version, MethodInsnNode... calls) {
        ClassNode node = new ClassNode();
        node.name = "x/Y";
        node.superName = "java/lang/Object";
        node.version = Opcodes.V17;
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "()V", null, null);
        for (MethodInsnNode c : calls) m.instructions.add(c);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource(version));
        List<String> out = new ArrayList<>();
        for (var i : m.instructions) {
            if (i instanceof MethodInsnNode c) out.add((c.getOpcode() == Opcodes.INVOKESTATIC ? "static " : "") + c.owner.replace(LAYER, "") + "." + c.name + c.desc);
            else if (i instanceof TypeInsnNode t) out.add("cast " + t.desc);
        }
        return out;
    }

    @Test
    void theOldBendingHelperIsTheLayersForMods1165AndOlder() {
        for (String v : List.of("1.16.1", "1.16.5")) {
            assertEquals(LAYER + "IBendHelper", Mc1201Tables.forSource(v).classes.get(OLD), v);
            assertEquals(LAYER + "IBendHelper$DummyBendable", Mc1201Tables.forSource(v).classes.get(OLD + "$DummyBendable"), v);
            assertEquals(LAYER + "BendHelper", Mc1201Tables.forSource(v).classes.get(LIB + "impl/animation/BendHelper"), v);
        }
        // from 1.18 on the library has the new helper under the second name, which must keep it
        for (String v : List.of("1.18.2", "1.20.1")) assertEquals(null, Mc1201Tables.forSource(v).classes.get(LIB + "impl/animation/BendHelper"), v);
    }

    @Test
    void theCallsThatNameTheLibrarysClassesReachTheBridge() {
        List<String> parts = List.of("Torso", "RightArm", "LeftArm", "RightLeg", "LeftLeg");
        for (String p : parts) {
            assertEquals(List.of("static PlayerAnimBridge.get" + p + "(Ljava/lang/Object;)" + HELPER, "static PlayerAnimBridge.set" + p + "(Ljava/lang/Object;" + HELPER + ")V"),
                    migrated("1.16.5", new MethodInsnNode(Opcodes.INVOKEINTERFACE, LIB + "impl/IMutableModel", "get" + p, "()" + HELPER, true),
                            new MethodInsnNode(Opcodes.INVOKEINTERFACE, LIB + "impl/IMutableModel", "set" + p, "(" + HELPER + ")V", true)));
        }
        String bend = LAYER + "IBendHelper";
        assertEquals(List.of("static PlayerAnimBridge.create(" + PART + "ZLjava/lang/Object;)" + HELPER, "static PlayerAnimBridge.create(" + PART + "Ljava/lang/Object;)" + HELPER,
                "static PlayerAnimBridge.bend(" + HELPER + "Ljava/lang/Object;)V", "static PlayerAnimBridge.setAnimation(" + HELPER + "Ljava/lang/Object;)V",
                "static PlayerAnimBridge.rotateMatrixStack(Lcom/mojang/blaze3d/vertex/PoseStack;Ljava/lang/Object;)V", "IBendHelper.bend(FF)V"),
                migrated("1.16.5", new MethodInsnNode(Opcodes.INVOKESTATIC, bend, "create", "(" + PART + "Z" + SUPPLIER + ")" + HELPER, true),
                        new MethodInsnNode(Opcodes.INVOKESTATIC, bend, "create", "(" + PART + SUPPLIER + ")" + HELPER, true),
                        new MethodInsnNode(Opcodes.INVOKEINTERFACE, bend, "bend", "(L" + LIB + "core/util/Pair;)V", true),
                        new MethodInsnNode(Opcodes.INVOKEINTERFACE, bend, "setAnimation", "(" + SUPPLIER + ")V", true),
                        new MethodInsnNode(Opcodes.INVOKESTATIC, bend, "rotateMatrixStack", "(Lcom/mojang/blaze3d/vertex/PoseStack;L" + LIB + "core/util/Pair;)V", true),
                        new MethodInsnNode(Opcodes.INVOKEINTERFACE, bend, "bend", "(FF)V", true)));
    }

    /** The registry's answer became {@code IPlayable} with the 2.x builds: for mods of every version. */
    @Test
    void anAnimationIsAskedForByItsOldType() {
        String frames = LIB + "core/data/KeyframeAnimation", id = "(Lnet/minecraft/resources/ResourceLocation;)";
        for (String v : List.of("1.16.5", "1.18.2", "1.19.2", "1.20.1")) {
            assertEquals(List.of("static PlayerAnimData.getAnimation" + id + "Ljava/lang/Object;", "cast " + frames),
                    migrated(v, new MethodInsnNode(Opcodes.INVOKESTATIC, LIB + "minecraftApi/PlayerAnimationRegistry", "getAnimation", id + "L" + frames + ";", false)), v);
        }
    }

    @Test
    void animationsAModReadsItselfGoThroughTheBridge() {
        String owner = LIB + "core/data/gson/AnimationSerializing";
        for (String v : List.of("1.16.5", "1.18.2", "1.19.2", "1.20.1")) for (String from : List.of("InputStream", "Reader")) {
            String desc = "(Ljava/io/" + from + ";)Ljava/util/List;";
            assertEquals(List.of("static PlayerAnimData.deserializeAnimation" + desc), migrated(v, new MethodInsnNode(Opcodes.INVOKESTATIC, owner, "deserializeAnimation", desc, false)), v);
        }
    }

    /** With an old copy of the library as the pack's only one, mods talk to that copy. */
    @Test
    void theRowsAreOffWhenTheOldLibraryItselfRuns() {
        Mc1201Tables.setFallbackRoots(Set.of(LIB));
        assertEquals(null, Mc1201Tables.forSource("1.16.5").classes.get(OLD));
        String desc = "(Lnet/minecraft/resources/ResourceLocation;)L" + LIB + "core/data/KeyframeAnimation;";
        List<String> calls = migrated("1.16.5", new MethodInsnNode(Opcodes.INVOKESTATIC, LIB + "minecraftApi/PlayerAnimationRegistry", "getAnimation", desc, false));
        assertTrue(calls.contains("static " + LIB + "minecraftApi/PlayerAnimationRegistry.getAnimation" + desc), calls.toString());
    }
}
