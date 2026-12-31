package org.kylebeep.legacyconnector.loader.transform;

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
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/**
 * Hooks into methods of the game 1.21.1 builds otherwise: a thing used up by {@code consume} instead of a question and a {@code shrink}, the bow's shot in a
 * method of its own, saved player data in an {@code Optional}, commands that answer nothing, registrations with their info. Each a synthetic mixin run
 * through the whole proof against the real 1.21.1 member index.
 */
class ChangedMethodHooks1201Test implements Opcodes {
    private static final String P = "Lorg/spongepowered/asm/mixin/injection/";
    private static final String X = "Lcom/llamalad7/mixinextras/injector/";
    private static final String CI = P + "callback/CallbackInfo;";
    private static final String CIR = P + "callback/CallbackInfoReturnable;";
    private static final String OPERATION = X + "wrapoperation/Operation;";
    private static final String READ = "Lnet/minecraft/world/entity/player/Abilities;instabuild:Z";
    private static final String ABILITIES = "Lnet/minecraft/world/entity/player/Abilities;";
    private static final String STACK = "Lnet/minecraft/world/item/ItemStack;";
    private static final String CONSUME = STACK + "consume(ILnet/minecraft/world/entity/LivingEntity;)V";
    private static final String INFINITE = "Lnet/minecraft/world/entity/player/Player;hasInfiniteMaterials()Z";
    private static final String LIVING = "Lnet/minecraft/world/entity/LivingEntity;";
    private static final String USE = "use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;";
    private static final String RELEASE = "releaseUsing(" + STACK + "Lnet/minecraft/world/level/Level;" + LIVING + "I)V";
    private static final String SHOOT = "shootProjectile(" + LIVING + "Lnet/minecraft/world/entity/projectile/Projectile;IFFF" + LIVING + ")V";
    private static final String DRAW = "Lnet/minecraft/world/item/BowItem;draw(" + STACK + STACK + LIVING + ")Ljava/util/List;";
    private static final String ARROW = "Lnet/minecraft/world/entity/projectile/AbstractArrow;";
    private static final String ARROW_SHOT = ARROW + "shootFromRotation(Lnet/minecraft/world/entity/Entity;FFFFF)V";
    private static final String SHOT = "Lnet/minecraft/world/entity/projectile/Projectile;shootFromRotation(Lnet/minecraft/world/entity/Entity;FFFFF)V";

    /** One mixin with one hook, run through the translation. */
    private static final class Hook {
        final ClassNode node = new ClassNode();
        final MethodNode handler;
        final Mixin1201.Stats st = new Mixin1201.Stats();

        Hook(String target, String injector, String desc, String selector, Object... at) {
            this(target, injector, desc, selector, Map.of(), at);
        }

        Hook(String target, String injector, String desc, String selector, Map<String, Object> values, Object... at) {
            node.version = V17;
            node.access = ACC_PUBLIC;
            node.name = "m/ChangedMixin";
            node.superName = "java/lang/Object";
            AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
            mixin.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(target)))));
            node.invisibleAnnotations = new ArrayList<>(List.of(mixin));
            boolean fixed = selector.startsWith("completeModLoading");
            handler = new MethodNode(ACC_PRIVATE | (fixed ? ACC_STATIC : 0), "hook", desc, null, null);
            Type ret = Type.getReturnType(desc);
            // what a handler takes after the Operation it reads: one it does not read is taken out of it, and there is nothing to make for it then
            int read = 1;
            boolean after = false;
            for (Type t : Type.getArgumentTypes(desc)) {
                if (after) {
                    handler.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), read));
                    handler.instructions.add(new InsnNode(t.getSize() == 2 ? POP2 : POP));
                }
                after |= t.getDescriptor().equals(OPERATION);
                read += t.getSize();
            }
            if (ret.getSort() == Type.INT || ret.getSort() == Type.BOOLEAN) handler.instructions.add(new InsnNode(ICONST_0));
            else if (ret.getSort() == Type.FLOAT) handler.instructions.add(new InsnNode(FCONST_0));
            else if (ret.getSort() >= Type.ARRAY) handler.instructions.add(new VarInsnNode(ALOAD, 1));
            handler.instructions.add(new InsnNode(ret.getOpcode(IRETURN)));
            int slots = 1;
            for (Type t : Type.getArgumentTypes(desc)) slots += t.getSize();
            handler.maxLocals = slots;
            handler.maxStack = 1;
            AnnotationNode point = new AnnotationNode(P + "At;");
            point.values = new ArrayList<>(List.of(at));
            AnnotationNode a = new AnnotationNode(injector);
            a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(selector)), "at",
                    injector.equals(P + "Inject;") || injector.startsWith(X) ? new ArrayList<Object>(List.of(point)) : point));
            values.forEach((k, v) -> a.values.addAll(List.of(k, v)));
            handler.visibleAnnotations = new ArrayList<>(List.of(a));
            node.methods.add(handler);
            Mixin1201.apply(node, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.get(), st);
        }

        /** The hooks after the translation: {@code method, injector annotation} pairs. */
        List<Object[]> hooks() {
            List<Object[]> out = new ArrayList<>();
            for (MethodNode m : node.methods) for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (l != null) for (AnnotationNode a : l) if (a.values != null && a.values.contains("method") && a.values.contains("at")) out.add(new Object[] {m, a});
            }
            return out;
        }

        MethodNode only(String injector, String selector, String target) {
            assertEquals(0, st.repair.dropped + st.repair.atDropped, st.repair.notes.toString());
            assertEquals(1, hooks().size(), st.repair.notes.toString());
            MethodNode m = (MethodNode) hooks().get(0)[0];
            AnnotationNode a = (AnnotationNode) hooks().get(0)[1];
            assertEquals(injector, a.desc);
            assertEquals(selector, method(a));
            assertEquals(target, at(a, "target"));
            verify(node, m);
            return m;
        }
    }

    private static Object value(AnnotationNode a, String key) {
        for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    private static Object method(AnnotationNode a) {
        return value(a, "method") instanceof List<?> l ? l.get(0) : value(a, "method");
    }

    private static Object at(AnnotationNode a, String key) {
        Object at = value(a, "at");
        return value((AnnotationNode) (at instanceof List<?> l ? l.get(0) : at), key);
    }

    private static void verify(ClassNode node, MethodNode m) {
        try {
            new Analyzer<>(new BasicVerifier()).analyze(node.name, m);
        } catch (Exception e) {
            throw new AssertionError(m.name + m.desc, e);
        }
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode c) out.add(c.name);
        return out;
    }

    @Test
    void aRedirectedCreativeQuestionStandsAtTheConsume() {
        Hook h = new Hook("net/minecraft/world/item/SnowballItem", P + "Redirect;", "(" + ABILITIES + ")Z", USE, "value", "FIELD", "target", READ, "opcode", GETFIELD);
        MethodNode w = h.only(P + "Redirect;", USE, CONSUME);
        assertEquals("(" + STACK + "I" + LIVING + ")V", w.desc);
        assertEquals("INVOKE", at((AnnotationNode) h.hooks().get(0)[1], "value"));
        assertEquals(List.of("noPlayer", "consume", "abilities", "hook", "take"), calls(w), "the game's own call for anything but a player, else the old question and shrink");
    }

    @Test
    void theOtherHooksOfTheQuestionFollowToo() {
        MethodNode w = new Hook("net/minecraft/world/item/SnowballItem", X + "ModifyExpressionValue;", "(Z)Z", USE, "value", "FIELD", "target", READ)
                .only(X + "wrapoperation/WrapOperation;", USE, CONSUME);
        assertEquals("(" + STACK + "I" + LIVING + OPERATION + ")V", w.desc);
        assertEquals(List.of("noPlayer", "take", "creative", "hook", "take"), calls(w));
        w = new Hook("net/minecraft/world/item/SnowballItem", X + "wrapoperation/WrapOperation;", "(" + ABILITIES + OPERATION + ")Z", USE, "value", "FIELD", "target", READ)
                .only(X + "wrapoperation/WrapOperation;", USE, CONSUME);
        assertTrue(calls(w).containsAll(List.of("noPlayer", "read", "hook", "take")), calls(w).toString());
        new Hook("net/minecraft/world/item/SnowballItem", P + "Inject;", "(" + CIR + ")V", USE, "value", "FIELD", "target", READ).only(P + "Inject;", USE, CONSUME);
    }

    @Test
    void theQuestionTheGameStillAsksOfThePlayerIsAskedThere() {
        MethodNode w = new Hook("net/minecraft/world/item/BowItem", P + "Redirect;", "(" + ABILITIES + ")Z", USE, "value", "FIELD", "target", READ).only(P + "Redirect;", USE, INFINITE);
        assertEquals("(Lnet/minecraft/world/entity/player/Player;)Z", w.desc);
        MethodNode m = new Hook("net/minecraft/world/item/BowItem", X + "ModifyExpressionValue;", "(Z)Z", USE, "value", "FIELD", "target", READ)
                .only(X + "ModifyExpressionValue;", USE, INFINITE);
        assertEquals("hook", m.name, "the handler sees the plain answer: no wrapper");
    }

    @Test
    void aHookOfTheShrinkBehindItFollowsToTheConsume() {
        MethodNode w = new Hook("net/minecraft/world/item/SnowballItem", P + "Redirect;", "(" + STACK + "I)V", USE, "value", "INVOKE", "target", STACK + "shrink(I)V")
                .only(P + "Redirect;", USE, CONSUME);
        assertEquals(List.of("spared", "consume", "hook"), calls(w));
        MethodNode m = new Hook("net/minecraft/world/item/SnowballItem", P + "ModifyArg;", "(I)I", USE, "value", "INVOKE", "target", STACK + "shrink(I)V")
                .only(P + "ModifyArg;", USE, CONSUME);
        assertEquals("hook", m.name);
    }

    @Test
    void anOrdinalNamesTheSamePlace_andWithoutOneBothPlacesAreHooked() {
        String finish = "finishUsingItem(" + STACK + "Lnet/minecraft/world/level/Level;" + LIVING + ")" + STACK;
        Hook second = new Hook("net/minecraft/world/item/PotionItem", P + "Redirect;", "(" + ABILITIES + ")Z", finish, "value", "FIELD", "target", READ, "ordinal", 1);
        second.only(P + "Redirect;", finish, INFINITE);
        assertEquals(0, at((AnnotationNode) second.hooks().get(0)[1], "ordinal"));
        Hook both = new Hook("net/minecraft/world/item/PotionItem", P + "Redirect;", "(" + ABILITIES + ")Z", finish, "value", "FIELD", "target", READ);
        List<Object> targets = new ArrayList<>();
        for (Object[] h : both.hooks()) {
            targets.add(at((AnnotationNode) h[1], "target"));
            verify(both.node, (MethodNode) h[0]);
        }
        assertEquals(java.util.Set.of(CONSUME, INFINITE), java.util.Set.copyOf(targets));
        assertEquals(2, targets.size());
    }

    @Test
    void theBowsShotIsHookedWhereItIsMade() {
        MethodNode w = new Hook("net/minecraft/world/item/BowItem", P + "Redirect;", "(" + ARROW + "Lnet/minecraft/world/entity/Entity;FFFFF)V", RELEASE, "value", "INVOKE", "target", ARROW_SHOT)
                .only(P + "Redirect;", SHOOT, SHOT);
        assertEquals("(Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/world/entity/Entity;FFFFF)V", w.desc);
        new Hook("net/minecraft/world/item/BowItem", X + "wrapoperation/WrapOperation;", "(" + ARROW + "Lnet/minecraft/world/entity/Entity;FFFFF" + OPERATION + ")V", RELEASE,
                "value", "INVOKE", "target", ARROW_SHOT).only(X + "wrapoperation/WrapOperation;", SHOOT, SHOT);
        MethodNode m = new Hook("net/minecraft/world/item/BowItem", P + "ModifyArg;", "(F)F", RELEASE, Map.of("index", 4), "value", "INVOKE", "target", ARROW_SHOT)
                .only(P + "ModifyArg;", SHOOT, SHOT);
        assertEquals("hook", m.name);
    }

    /** A handler that cancels ends releaseUsing before the arrow is taken; on the client, which never shot, it is not asked. */
    @Test
    void aHookBeforeTheBowsShotCanCallTheWholeShotOff() {
        Hook h = new Hook("net/minecraft/world/item/BowItem", P + "Inject;", "(" + CI + ")V", RELEASE, "value", "INVOKE", "target", ARROW_SHOT);
        assertEquals(List.of("onServer", "hook"), calls(h.only(P + "Inject;", RELEASE, DRAW)));
        MethodNode w = new Hook("net/minecraft/world/item/BowItem", P + "Inject;", "(" + STACK + "Lnet/minecraft/world/level/Level;" + LIVING + "I" + CI + ")V", RELEASE,
                "value", "INVOKE", "target", ARROW_SHOT, "shift", new String[] {P + "At$Shift;", "AFTER"}).only(P + "Inject;", RELEASE, DRAW);
        assertEquals(List.of("onServer", "hook"), calls(w));
    }

    /** What the handler takes of releaseUsing after the call's own values comes from the shooter; a mixin with a parameter Mixin does not find is refused whole. */
    @Test
    void aHookOfTheBowsShotStillGetsTheOldMethodsArguments() {
        String level = "Lnet/minecraft/world/level/Level;", shot = ARROW + "Lnet/minecraft/world/entity/Entity;FFFFF", now = "Lnet/minecraft/world/entity/projectile/Projectile;";
        String shoot = LIVING + now + "IFFF" + LIVING, operands = now + "Lnet/minecraft/world/entity/Entity;FFFFF";
        MethodNode w = new Hook("net/minecraft/world/item/BowItem", P + "Redirect;", "(" + shot + STACK + level + LIVING + "I)V", RELEASE, "value", "INVOKE", "target", ARROW_SHOT)
                .only(P + "Redirect;", SHOOT, SHOT);
        assertEquals("(" + operands + shoot + ")V", w.desc);
        assertTrue(calls(w).containsAll(List.of("notArrow", "weapon", "shooterLevel", "timeLeft", "hook")), calls(w).toString());
        w = new Hook("net/minecraft/world/item/BowItem", X + "wrapoperation/WrapOperation;", "(" + shot + OPERATION + STACK + ")V", RELEASE, "value", "INVOKE", "target", ARROW_SHOT)
                .only(X + "wrapoperation/WrapOperation;", SHOOT, SHOT);
        assertEquals("(" + operands + OPERATION + shoot + ")V", w.desc);
        assertTrue(calls(w).containsAll(List.of("weapon", "hook")), calls(w).toString());
        // the arrow is the second value of the handler, no parameter of the old method
        Hook wrong = new Hook("net/minecraft/world/item/BowItem", P + "Redirect;", "(" + shot + LIVING + ")V", RELEASE, "value", "INVOKE", "target", ARROW_SHOT);
        assertEquals(0, wrong.hooks().stream().filter(o -> SHOOT.equals(method((AnnotationNode) o[1]))).count(), "not moved with a parameter that is none");
        // whether the call is made: a shot of something that is no arrow is, without the handler
        w = new Hook("net/minecraft/world/item/BowItem", X + "v2/WrapWithCondition;", "(" + shot + ")Z", RELEASE, "value", "INVOKE", "target", ARROW_SHOT)
                .only(X + "v2/WrapWithCondition;", SHOOT, SHOT);
        assertEquals(List.of("notArrow", "hook"), calls(w).stream().filter(c -> c.equals("notArrow") || c.equals("hook")).toList());
    }

    @Test
    void theQuestionAboutThePlayersMilkIsAskedWhereItIsUsedUp() {
        String finish = "finishUsingItem(" + STACK + "Lnet/minecraft/world/level/Level;" + LIVING + ")" + STACK, player = "Lnet/minecraft/world/entity/player/Player;";
        String filled = "Lnet/minecraft/world/item/ItemUtils;createFilledResult(" + STACK + player + STACK + "Z)" + STACK, milk = "net/minecraft/world/item/MilkBucketItem";
        MethodNode w = new Hook(milk, P + "Redirect;", "(" + ABILITIES + ")Z", finish, "value", "FIELD", "target", READ, "opcode", GETFIELD).only(P + "Redirect;", finish, filled);
        assertEquals("(" + STACK + player + STACK + "Z)" + STACK, w.desc);
        assertEquals(List.of("abilities", "hook", "filled"), calls(w));
        w = new Hook(milk, X + "ModifyExpressionValue;", "(Z)Z", finish, "value", "FIELD", "target", READ).only(X + "wrapoperation/WrapOperation;", finish, filled);
        assertEquals(List.of("creative", "hook", "filled"), calls(w));
        w = new Hook(milk, X + "wrapoperation/WrapOperation;", "(" + ABILITIES + OPERATION + ")Z", finish, "value", "FIELD", "target", READ).only(X + "wrapoperation/WrapOperation;", finish, filled);
        assertTrue(calls(w).containsAll(List.of("read", "hook", "filled")), calls(w).toString());
        new Hook(milk, P + "Inject;", "(" + CIR + ")V", finish, "value", "FIELD", "target", READ).only(P + "Inject;", finish, filled);
    }

    /** 1.20.1 asked only a player; 1.21.1 comes to the call for a fox that eats and a dispenser that places a block too. */
    @Test
    void aHookOfTheQuestionStaysWithPlayersWhereTheCallIsForAll() {
        String level = "Lnet/minecraft/world/level/Level;", eat = "eat(" + level + STACK + ")" + STACK, now = "eat(" + level + STACK + "Lnet/minecraft/world/food/FoodProperties;)" + STACK;
        MethodNode w = new Hook("net/minecraft/world/entity/LivingEntity", P + "Inject;", "(" + CIR + ")V", eat, "value", "FIELD", "target", READ, "shift", new String[] {P + "At$Shift;", "AFTER"})
                .only(P + "Inject;", now, CONSUME);
        assertEquals(List.of("player", "hook"), calls(w));
        w = new Hook("net/minecraft/world/entity/LivingEntity", P + "Inject;", "(" + level + STACK + CIR + ")V", eat, "value", "FIELD", "target", READ).only(P + "Inject;", now, CONSUME);
        assertEquals(List.of("player", "hook"), calls(w));
        w = new Hook("net/minecraft/world/entity/LivingEntity", X + "ModifyExpressionValue;", "(Z)Z", eat, "value", "FIELD", "target", READ).only(X + "wrapoperation/WrapOperation;", now, CONSUME);
        assertEquals(List.of("noPlayer", "take", "creative", "hook", "take"), calls(w));
        w = new Hook("net/minecraft/world/entity/LivingEntity", P + "ModifyVariable;", "(" + STACK + ")" + STACK, eat, Map.of("argsOnly", true), "value", "FIELD", "target", READ)
                .only(P + "ModifyVariable;", now, CONSUME);
        assertEquals(List.of("player", "hook"), calls(w));
        String place = "place(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/InteractionResult;";
        w = new Hook("net/minecraft/world/item/BlockItem", P + "Inject;", "(Lnet/minecraft/world/item/context/BlockPlaceContext;" + CIR + ")V", place, "value", "FIELD", "target", READ)
                .only(P + "Inject;", place, CONSUME);
        assertEquals(List.of("placer", "hook"), calls(w));
    }

    @Test
    void theLoadedPlayerDataIsHandedOverAndTakenBack() {
        String player = "Lnet/minecraft/world/entity/player/Player;";
        MethodNode w = new Hook("net/minecraft/world/level/storage/PlayerDataStorage", P + "Inject;", "(" + player + CIR + ")V",
                "load(" + player + ")Lnet/minecraft/nbt/CompoundTag;", "value", "RETURN").only(P + "Inject;", "load(" + player + ")Ljava/util/Optional;", null);
        assertTrue(calls(w).containsAll(List.of("loadedTag", "hook", "loadedTagOf", "propagateValue")), calls(w).toString());
        String server = "Lnet/minecraft/server/level/ServerPlayer;";
        new Hook("net/minecraft/server/players/PlayerList", P + "Inject;", "(" + server + CIR + ")V", "load(" + server + ")Lnet/minecraft/nbt/CompoundTag;", "value", "RETURN")
                .only(P + "Inject;", "load(" + server + ")Ljava/util/Optional;", null);
    }

    @Test
    void aCommandsTextIsStillChanged() {
        String args = "performPrefixedCommand(Lnet/minecraft/commands/CommandSourceStack;Ljava/lang/String;)";
        MethodNode m = new Hook("net/minecraft/commands/Commands", P + "ModifyVariable;", "(Ljava/lang/String;)Ljava/lang/String;", args + "I", Map.of("argsOnly", true), "value", "HEAD")
                .only(P + "ModifyVariable;", args + "V", null);
        assertEquals("hook", m.name);
        MethodNode w = new Hook("net/minecraft/commands/Commands", P + "Inject;", "(Lnet/minecraft/commands/CommandSourceStack;Ljava/lang/String;" + CIR + ")V", args + "I", "value", "HEAD")
                .only(P + "Inject;", args + "V", null);
        assertEquals("(Lnet/minecraft/commands/CommandSourceStack;Ljava/lang/String;" + CI + ")V", w.desc);
        String parsed = "performCommand(Lcom/mojang/brigadier/ParseResults;Ljava/lang/String;)";
        new Hook("net/minecraft/commands/Commands", P + "ModifyVariable;", "(Ljava/lang/String;)Ljava/lang/String;", parsed + "I", Map.of("argsOnly", true), "value", "HEAD")
                .only(P + "ModifyVariable;", parsed + "V", null);
    }

    @Test
    void theEndOfTheLoadingIsHooked() {
        String loader = "net/neoforged/neoforge/client/loading/ClientModLoader", now = "completeModLoading(Ljava/lang/Runnable;)Ljava/lang/Runnable;";
        MethodNode w = new Hook(loader, P + "Inject;", "(" + CIR + ")V", "completeModLoading()Z", "value", "HEAD").only(P + "Inject;", now, null);
        assertEquals("(Ljava/lang/Runnable;" + CIR + ")V", w.desc);
        assertTrue(calls(w).containsAll(List.of("hasScreen", "hook", "next", "propagateValue")), calls(w).toString());
        new Hook(loader, P + "Inject;", "(" + CIR + ")V", "completeModLoading()Z", "value", "RETURN").only(P + "Inject;", now, null);
    }

    @Test
    void aRegistrationIsSeenWithItsIdAndLifecycle() {
        String key = "Lnet/minecraft/resources/ResourceKey;Ljava/lang/Object;", life = "Lcom/mojang/serialization/Lifecycle;", info = "Lnet/minecraft/core/RegistrationInfo;";
        String holder = "Lnet/minecraft/core/Holder$Reference;";
        MethodNode w = new Hook("net/minecraft/core/MappedRegistry", P + "Inject;", "(I" + key + life + CIR + ")V", "registerMapping(I" + key + life + ")" + holder, "value", "HEAD")
                .only(P + "Inject;", "register(I" + key + info + ")" + holder, null);
        assertEquals("(I" + key + info + CIR + ")V", w.desc);
        assertNotNull(w);
        new Hook("net/minecraft/core/MappedRegistry", P + "Inject;", "(" + key + life + CIR + ")V", "register(" + key + life + ")" + holder, "value", "HEAD")
                .only(P + "Inject;", "register(" + key + info + ")" + holder, null);
    }
}
