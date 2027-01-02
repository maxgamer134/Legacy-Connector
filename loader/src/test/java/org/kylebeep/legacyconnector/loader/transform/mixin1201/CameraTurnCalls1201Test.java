package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Up to 1.20.1 Camera.setup turned the camera three times with setRotation(yaw, pitch): the view, the view from the front, the sleeper's. NeoForge 1.21.1 adds the roll
 * to the first two. Hooks on the calls follow, each on the calls it met.
 */
class CameraTurnCalls1201Test {
    private static final String CAMERA = "net/minecraft/client/Camera", TURN = "L" + CAMERA + ";setRotation", OLD = TURN + "(FF)V", ROLLED = TURN + "(FFF)V";
    private static final String SETUP = "(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;", CALLBACK = "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V";

    @Test
    void theWrappedCallHasTheRoll() {
        CallShape1201.Row row = TargetRemap.callShape(CAMERA, "setRotation", "(FF)V");
        assertNotNull(row);
        assertEquals("(FFF)V", row.newDesc());
    }

    @Test
    void anInjectMeetsAllThree() {
        assertEquals(List.of("turn " + TURN), hooks(INJECT, CALLBACK, null, null));
        assertEquals(List.of("turn " + TURN + " #2"), hooks(INJECT, CALLBACK, 2, null));
    }

    @Test
    void aRedirectMeetsTheTurnsWithTheRollAndTheSleepers() {
        assertEquals(List.of("turn " + OLD, "turn$mcc1201call " + ROLLED), hooks(CallShape1201.REDIRECT, "(L" + CAMERA + ";FF)V", null, null));
        assertEquals(List.of("turn " + OLD + " require 1", "turn$mcc1201call " + ROLLED + " require 2"),
                hooks(CallShape1201.REDIRECT, "(L" + CAMERA + ";FF)V", null, 3));
    }

    @Test
    void aWrapOfOneCallStaysWithIt() {
        String wrap = "(L" + CAMERA + ";FFL" + CallShape1201.OPERATION + ";)V";
        assertEquals(List.of("turn$mcc1201call " + ROLLED + " #0"), hooks(CallShape1201.WRAP_OPERATION, wrap, 0, null));
        assertEquals(List.of("turn$mcc1201call " + ROLLED + " #1"), hooks(CallShape1201.WRAP_OPERATION, wrap, 1, null));
        assertEquals(List.of("turn " + OLD + " #0"), hooks(CallShape1201.WRAP_OPERATION, wrap, 2, null));
        assertEquals(List.of("turn " + OLD, "turn$mcc1201call " + ROLLED), hooks(CallShape1201.WRAP_OPERATION, wrap, null, null));
    }

    /** "method target #ordinal require n" of every hook the mixin has after the repair. */
    private static List<String> hooks(String injector, String desc, Integer ordinal, Integer require) {
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", OLD));
        if (ordinal != null) at.values.addAll(List.of("ordinal", ordinal));
        AnnotationNode hook = new AnnotationNode(injector);
        hook.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("setup")), "at", injector.equals(CallShape1201.REDIRECT) ? at : new ArrayList<>(List.of(at))));
        if (require != null) hook.values.addAll(List.of("require", require));
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "turn", desc, null, null);
        h.visitInsn(Opcodes.RETURN);
        h.visibleAnnotations = new ArrayList<>(List.of(hook));
        ClassNode node = new ClassNode();
        node.name = "mod/CameraMixin";
        node.methods.add(h);
        InjectionRepair.run(node, List.of(CAMERA), new Game(), java.util.Map.of(), new InjectionRepair.Counts());
        List<String> out = new ArrayList<>();
        for (MethodNode m : node.methods) for (AnnotationNode a : InjectionRepair.injectorAnnotations(m)) for (AnnotationNode p : CallShape1201.ats(a)) {
            int n = CallShape1201.ordinalOf(a), r = a.values.indexOf("require");
            out.add(m.name + " " + InjectionRepair.string(p, "target") + (n < 0 ? "" : " #" + n) + (r < 0 ? "" : " require " + a.values.get(r + 1)));
        }
        out.sort(null);
        return out;
    }

    /** The camera of NeoForge 1.21.1. */
    private static final class Game implements HostIndex {
        @Override
        public boolean hasClass(String owner) {
            return owner.equals(CAMERA);
        }

        @Override
        public Lookup methods(String owner, String name) {
            if (!owner.equals(CAMERA)) return null;
            List<String> all = name.equals("setup") ? List.of(SETUP) : name.equals("setRotation") ? List.of("(FF)V", "(FFF)V") : List.of();
            return new Lookup(all, all, true);
        }

        @Override
        public Boolean isStatic(String owner, String name, String desc) {
            return owner.equals(CAMERA) ? false : null;
        }

        @Override
        public Boolean hasField(String owner, String name) {
            return null;
        }
    }
}
