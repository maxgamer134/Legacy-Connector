package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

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
 * Mixins into methods that were handed other things up to 1.17.1: {@code LivingEntity.knockback} a float (with the attacker before it to 1.15.2),
 * {@code ServerLevel.tickBlock} and {@code tickLiquid} the scheduled tick. And Forge's {@code ClientPlayerNetworkEvent.getController()} of 1.14.4 to 1.17.1.
 */
class OldHandovers1165Test implements Opcodes {
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;", CI = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
    private static final String TICK = "Lnet/minecraft/world/level/TickNextTickData;", NOW = "Lorg/kylebeep/legacyconnector/v1_17_1/migrate/TickNextTickData1171;";
    private static final String POS = "Lnet/minecraft/core/BlockPos;", ENTITY = "Lnet/minecraft/world/entity/Entity;";

    /** The one injector's wrapper after the whole migration of a jar of that version. */
    private static MethodNode hook(String source, String target, String arguments, String selector) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = "m/HookMixin";
        n.superName = "java/lang/Object";
        AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(mixin));
        MethodNode m = new MethodNode(ACC_PRIVATE, "hook", "(" + arguments + CI + ")V", null, null);
        m.instructions.add(new InsnNode(RETURN));
        m.maxLocals = 12;
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "HEAD"));
        AnnotationNode inject = new AnnotationNode(INJECT);
        inject.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(selector)), "at", new ArrayList<Object>(List.of(at))));
        m.visibleAnnotations = new ArrayList<>(List.of(inject));
        n.methods.add(m);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource(source), st);
        assertEquals(0, st.repair.dropped, source + " " + selector + ": the hook stays");
        for (MethodNode w : n.methods) if (w.name.equals("hook$mcc1201")) return w;
        return null;
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode c && !c.name.equals("hook")) out.add(c.name + c.desc);
        return out;
    }

    @SuppressWarnings("unchecked")
    private static String selector(MethodNode m) {
        for (List<AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (list != null) for (AnnotationNode a : list) if (a.desc.equals(INJECT)) return ((List<Object>) a.values.get(a.values.indexOf("method") + 1)).get(0).toString();
        }
        return null;
    }

    @Test
    void knockbackHadAFloatAndAnAttacker() {
        for (String selector : List.of("knockback", "knockback(FDD)V")) {
            MethodNode w = hook("1.16.5", "net/minecraft/world/entity/LivingEntity", "FDD", selector);
            assertNotNull(w, "a wrapper of 1.21.1's shape");
            assertEquals("(DDD" + CI + ")V", w.desc);
            assertEquals("knockback(DDD)V", selector(w));
            assertEquals(List.of("strength(D)F"), calls(w));
        }
        for (String source : List.of("1.14.4", "1.15.2")) {
            MethodNode w = hook(source, "net/minecraft/world/entity/LivingEntity", ENTITY + "FDD", "knockback(" + ENTITY + "FDD)V");
            assertNotNull(w, source);
            assertEquals("(DDD" + CI + ")V", w.desc);
            assertEquals(List.of("attacker(Ljava/lang/Object;)" + ENTITY, "strength(D)F"), calls(w));
        }
    }

    @Test
    void aScheduledTickWasHandedOverWhole() {
        for (String source : List.of("1.14.4", "1.16.5", "1.17.1")) {
            // the class is renamed before the mixins are looked at
            MethodNode block = hook(source, "net/minecraft/server/level/ServerLevel", NOW, "tickBlock(" + NOW + ")V");
            assertNotNull(block, source);
            assertEquals("tickBlock(" + POS + "Lnet/minecraft/world/level/block/Block;)V", selector(block));
            assertEquals(List.of("runningBlock(" + POS + "Lnet/minecraft/world/level/block/Block;)" + NOW), calls(block));
            MethodNode liquid = hook(source, "net/minecraft/server/level/ServerLevel", NOW, "tickLiquid");
            assertNotNull(liquid, source);
            assertEquals("tickFluid(" + POS + "Lnet/minecraft/world/level/material/Fluid;)V", selector(liquid));
            assertEquals(List.of("runningFluid(" + POS + "Lnet/minecraft/world/level/material/Fluid;)" + NOW), calls(liquid));
        }
        assertEquals(NOW, "L" + Mc1201Tables.forSource("1.16.5").classes.get(TICK.substring(1, TICK.length() - 1)) + ";");
    }

    @Test
    void theNetworkEventsControllerIsThePlayersGameMode() {
        String event = "net/neoforged/neoforge/client/event/ClientPlayerNetworkEvent", mode = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;";
        for (String source : List.of("1.14.4", "1.15.2", "1.16.5", "1.17.1")) for (String owner : List.of(event, event + "$LoggingIn")) {
            ClassNode n = new ClassNode();
            n.version = V1_8;
            n.access = ACC_PUBLIC;
            n.name = "test/Util";
            n.superName = "java/lang/Object";
            MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "call", "(L" + owner + ";)" + mode, null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, owner, "getController", "()" + mode, false));
            m.instructions.add(new InsnNode(ARETURN));
            n.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(n);
            Mc1201Migration.apply(n, h, Mc1201Tables.forSource(source));
            assertEquals(List.of("controller(L" + event + ";)" + mode), calls(m), source + " " + owner);
        }
    }
}
