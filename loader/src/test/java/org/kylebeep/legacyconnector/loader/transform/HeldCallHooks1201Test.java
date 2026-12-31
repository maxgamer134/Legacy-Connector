package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/**
 * Hooks of a call that takes or answers a registry object in a {@code Holder} in 1.21.1, which no table row names: they are aimed at the new call and the
 * handler keeps getting the object. Before, the point named a call the game does not make and the hook was gone without a word.
 */
class HeldCallHooks1201Test implements Opcodes {
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;", WRAP = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;",
            ARG = "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", VALUE = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";
    private static final String LIVING = "net/minecraft/world/entity/LivingEntity", HOLDER = "Lnet/minecraft/core/Holder;",
            ATTRIBUTE = "Lnet/minecraft/world/entity/ai/attributes/Attribute;", EFFECT = "Lnet/minecraft/world/effect/MobEffect;",
            OPERATION = "Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;";

    private Mixin1201.Stats stats;

    /** The mixin's hook after translation; {@code moved} below reads where its annotation went. */
    private ClassNode hook(String target, String selector, String annotation, String call, String handler) {
        return hook(target, selector, annotation, "INVOKE", call, handler);
    }

    private ClassNode hook(String target, String selector, String annotation, String point, String call, String handler) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "m/HeldMixin";
        n.superName = "java/lang/Object";
        AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(mixin));
        MethodNode h = new MethodNode(ACC_PRIVATE, "hook", handler, null, null);
        Type ret = Type.getReturnType(handler);
        int slot = 1;
        for (Type t : Type.getArgumentTypes(handler)) {
            if (t.equals(ret)) h.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            slot += t.getSize();
            if (t.equals(ret)) break;
        }
        if (h.instructions.size() == 0 && ret.getSort() != Type.VOID) h.instructions.add(new InsnNode(ret.getSort() == Type.DOUBLE ? DCONST_0 : ret.getSort() == Type.BOOLEAN ? ICONST_0 : ACONST_NULL));
        h.instructions.add(new InsnNode(ret.getOpcode(IRETURN)));
        h.maxLocals = 1 + 2 * Type.getArgumentTypes(handler).length;
        h.maxStack = 2;
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", point, "target", call));
        AnnotationNode a = new AnnotationNode(annotation);
        boolean list = !annotation.equals(REDIRECT) && !annotation.equals(ARG) && !annotation.equals(ARGS);
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(selector)), "at", list ? new ArrayList<Object>(List.of(at)) : at));
        h.visibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(h);
        stats = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), stats);
        return n;
    }

    private MethodNode moved(ClassNode n, String annotation, String target) throws Exception {
        for (MethodNode m : n.methods) {
            if (m.visibleAnnotations == null) continue;
            for (AnnotationNode a : m.visibleAnnotations) {
                if (!a.desc.equals(annotation)) continue;
                Object at = a.values.get(a.values.indexOf("at") + 1);
                AnnotationNode point = (AnnotationNode) (at instanceof List<?> l ? l.get(0) : at);
                assertEquals(target, point.values.get(point.values.indexOf("target") + 1), String.valueOf(stats.repair.notes));
                new Analyzer<>(new BasicVerifier()).analyze(n.name, m);
                return m;
            }
        }
        throw new AssertionError("no hook left: " + stats.repair.notes);
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) out.add(c.name);
        return out;
    }

    private static final String VALUE_OLD = "L" + LIVING + ";getAttributeValue(" + ATTRIBUTE + ")D", VALUE_NEW = "L" + LIVING + ";getAttributeValue(" + HOLDER + ")D";

    @Test
    void aRedirectGetsTheAttribute() throws Exception {
        MethodNode m = moved(hook("net/minecraft/world/entity/Mob", "doHurtTarget(Lnet/minecraft/world/entity/Entity;)Z", REDIRECT, VALUE_OLD, "(L" + LIVING + ";" + ATTRIBUTE + ")D"),
                REDIRECT, VALUE_NEW);
        assertEquals("(L" + LIVING + ";" + HOLDER + ")D", m.desc);
        assertEquals(List.of("value", "hook"), calls(m));
    }

    @Test
    void aWrapGetsTheAttributeAndAnOperationOfIt() throws Exception {
        MethodNode m = moved(hook("net/minecraft/world/entity/Mob", "doHurtTarget(Lnet/minecraft/world/entity/Entity;)Z", WRAP, VALUE_OLD, "(L" + LIVING + ";" + ATTRIBUTE + OPERATION + ")D"),
                WRAP, VALUE_NEW);
        assertEquals("(L" + LIVING + ";" + HOLDER + OPERATION + ")D", m.desc);
        assertEquals(List.of("value", "operation", "hook"), calls(m));
    }

    @Test
    void aModifiedArgumentGoesBackIntoAHolder() throws Exception {
        MethodNode m = moved(hook("net/minecraft/world/entity/Mob", "doHurtTarget(Lnet/minecraft/world/entity/Entity;)Z", ARG, VALUE_OLD, "(" + ATTRIBUTE + ")" + ATTRIBUTE), ARG, VALUE_NEW);
        assertEquals("(" + HOLDER + ")" + HOLDER, m.desc);
        assertEquals(List.of("value", "hook", "replaced"), calls(m));
    }

    private static final String EFFECT_OLD = "Lnet/minecraft/world/effect/MobEffectInstance;getEffect()" + EFFECT, EFFECT_NEW = "Lnet/minecraft/world/effect/MobEffectInstance;getEffect()" + HOLDER;

    @Test
    void anAnsweredEffectIsTheEffect() throws Exception {
        String in = "canBeAffected(Lnet/minecraft/world/effect/MobEffectInstance;)Z";
        MethodNode value = moved(hook(LIVING, in, VALUE, EFFECT_OLD, "(" + EFFECT + ")" + EFFECT), VALUE, EFFECT_NEW);
        assertEquals("(" + HOLDER + ")" + HOLDER, value.desc);
        MethodNode redirect = moved(hook(LIVING, in, REDIRECT, EFFECT_OLD, "(Lnet/minecraft/world/effect/MobEffectInstance;)" + EFFECT), REDIRECT, EFFECT_NEW);
        assertEquals("(Lnet/minecraft/world/effect/MobEffectInstance;)" + HOLDER, redirect.desc);
        assertEquals(List.of("hook", "answered"), calls(redirect));
        MethodNode wrap = moved(hook(LIVING, in, WRAP, EFFECT_OLD, "(Lnet/minecraft/world/effect/MobEffectInstance;" + OPERATION + ")" + EFFECT), WRAP, EFFECT_NEW);
        assertEquals(List.of("operation", "hook", "answered"), calls(wrap));
    }

    @Test
    void aScopedRowDoesNotShutOutTheOtherMethods() throws Exception {
        // the table names hasEffect(MobEffect) for a few methods only
        MethodNode m = moved(hook("net/minecraft/world/entity/Mob", "doHurtTarget(Lnet/minecraft/world/entity/Entity;)Z", REDIRECT, "L" + LIVING + ";hasEffect(" + EFFECT + ")Z",
                "(L" + LIVING + ";" + EFFECT + ")Z"), REDIRECT, "L" + LIVING + ";hasEffect(" + HOLDER + ")Z");
        assertEquals(List.of("value", "hook"), calls(m));
    }

    @Test
    void aStandInClassIsHandedOver() throws Exception {
        String old = "Lnet/minecraft/world/item/ArmorItem;getMaterial()Lnet/minecraft/world/item/ArmorMaterial;";
        String material = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyArmorMaterial;";
        MethodNode m = moved(hook("net/minecraft/world/entity/Mob", "doHurtTarget(Lnet/minecraft/world/entity/Entity;)Z", VALUE, old, "(" + material + ")" + material), VALUE, "Lnet/minecraft/world/item/ArmorItem;getMaterial()" + HOLDER);
        assertEquals("(" + HOLDER + ")" + HOLDER, m.desc);
    }

    private static final String ARGS = "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;", RECEIVER = "Lcom/llamalad7/mixinextras/injector/ModifyReceiver;",
            HURT = "doHurtTarget(Lnet/minecraft/world/entity/Entity;)Z", MOB = "net/minecraft/world/entity/Mob";

    @Test
    void modifiedArgumentsAreTheObjectsAndGoBackIntoHolders() throws Exception {
        String args = "(Lorg/spongepowered/asm/mixin/injection/invoke/arg/Args;)V";
        MethodNode m = moved(hook(MOB, HURT, ARGS, VALUE_OLD, args), ARGS, VALUE_NEW);
        assertEquals(args, m.desc);
        assertEquals(List.of("get", "value", "of", "hook", "get", "get", "replaced", "set"), calls(m));
    }

    @Test
    void aConditionIsAskedWithTheObject() throws Exception {
        String entity = "Lnet/minecraft/world/entity/Entity;", event = "Lnet/minecraft/world/level/gameevent/GameEvent;";
        for (String condition : List.of("Lcom/llamalad7/mixinextras/injector/WrapWithCondition;", "Lcom/llamalad7/mixinextras/injector/v2/WrapWithCondition;")) {
            MethodNode m = moved(hook(MOB, HURT, condition, entity + "gameEvent(" + event + ")V", "(" + entity + event + ")Z"), condition, entity + "gameEvent(" + HOLDER + ")V");
            assertEquals("(" + entity + HOLDER + ")Z", m.desc);
            assertEquals(List.of("value", "hook"), calls(m));
        }
    }

    @Test
    void aModifiedReceiverIsStillTheReceiver() throws Exception {
        MethodNode m = moved(hook(MOB, HURT, RECEIVER, VALUE_OLD, "(L" + LIVING + ";" + ATTRIBUTE + ")L" + LIVING + ";"), RECEIVER, VALUE_NEW);
        assertEquals("(L" + LIVING + ";" + HOLDER + ")L" + LIVING + ";", m.desc);
        assertEquals(List.of("value", "hook"), calls(m));
    }

    private static final String INSTANCE = "Lnet/minecraft/world/effect/MobEffectInstance;", NEW_OLD = "(" + EFFECT + "II)" + INSTANCE, NEW_NEW = "(" + HOLDER + "II)" + INSTANCE;

    @Test
    void anArgumentOfAConstructorIsTheObject() throws Exception {
        MethodNode m = moved(hook("net/minecraft/world/entity/animal/Bee", HURT, ARG, INSTANCE + "<init>(" + EFFECT + "II)V", "(" + EFFECT + ")" + EFFECT), ARG,
                INSTANCE + "<init>(" + HOLDER + "II)V");
        assertEquals("(" + HOLDER + ")" + HOLDER, m.desc);
    }

    @Test
    void aMadeObjectThatTakesAHolderNow() throws Exception {
        String bee = "net/minecraft/world/entity/animal/Bee";
        // the point as the constructor's descriptor, and as the class alone
        for (String at : List.of(NEW_OLD, "net/minecraft/world/effect/MobEffectInstance", INSTANCE)) {
            MethodNode redirect = moved(hook(bee, HURT, REDIRECT, "NEW", at, NEW_OLD), REDIRECT, NEW_NEW);
            assertEquals(NEW_NEW, redirect.desc);
            assertEquals(List.of("value", "hook"), calls(redirect));
            MethodNode wrap = moved(hook(bee, HURT, WRAP, "NEW", at, "(" + EFFECT + "II" + OPERATION + ")" + INSTANCE), WRAP, NEW_NEW);
            assertEquals("(" + HOLDER + "II" + OPERATION + ")" + INSTANCE, wrap.desc);
            assertEquals(List.of("value", "valueOf", "valueOf", "operation", "hook"), calls(wrap));
        }
        // a hook of the made object alone keeps its handler
        MethodNode value = moved(hook(bee, HURT, VALUE, "NEW", NEW_OLD, "(" + INSTANCE + ")" + INSTANCE), VALUE, NEW_NEW);
        assertEquals("hook", value.name);
    }

    @Test
    void aMadeObjectTheLayerHasAClassFor() throws Exception {
        String instance = "Lnet/minecraft/world/item/enchantment/EnchantmentInstance;", mine = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyEnchantment;";
        MethodNode m = moved(hook(LIVING, "canBeAffected(" + INSTANCE + ")Z", REDIRECT, "NEW",
                "(Lnet/minecraft/world/item/enchantment/Enchantment;I)" + instance, "(" + mine + "I)" + instance), REDIRECT, "(" + HOLDER + "I)" + instance);
        assertEquals("(" + HOLDER + "I)" + instance, m.desc);
    }

    @Test
    void aConstructorThatIsTheSameIsLeftAlone() throws Exception {
        String copy = "(" + INSTANCE + ")" + INSTANCE;
        assertEquals("hook", moved(hook(LIVING, "canBeAffected(" + INSTANCE + ")Z", REDIRECT, "NEW", copy, copy), REDIRECT, copy).name);
    }

    @Test
    void aHookThatStaysDeadIsNoted() {
        hook("net/minecraft/world/entity/Mob", "doHurtTarget(Lnet/minecraft/world/entity/Entity;)Z", REDIRECT, "L" + LIVING + ";noSuchCall(" + EFFECT + ")Z", "(L" + LIVING + ";" + EFFECT + ")Z");
        assertTrue(stats.repair.notes.stream().anyMatch(n -> n.contains("noSuchCall")), String.valueOf(stats.repair.notes));
    }
}
