package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Hooks of 1.16.5 mods as their jars have them: the limit of {@code /clone} (Structure Gel), the blocks a villager's trade works at and the text for a player
 * who was put on an entity (Blue Skies).
 */
class EarlyAndCloneHooks1165Test implements Opcodes {
    private static final String SOURCE = "Lnet/minecraft/commands/CommandSourceStack;", SET = "Lcom/google/common/collect/ImmutableSet;";
    private static final String CLONE = "net/minecraft/server/commands/CloneCommands", TRADE = "net/minecraft/world/entity/npc/VillagerProfession";

    /** A static {@code @ModifyVariable} that answers its first argument, in a mixin of {@code target}. */
    private static ClassNode hook(String target, String desc, String selector, String point, int atOrdinal, int ordinal) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "m/Hook";
        n.superName = "java/lang/Object";
        AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(mixin));
        MethodNode m = new MethodNode(ACC_PRIVATE | ACC_STATIC, "hook", desc, null, null);
        Type value = Type.getReturnType(desc);
        m.instructions.add(new VarInsnNode(value.getOpcode(ILOAD), 0));
        m.instructions.add(new InsnNode(value.getOpcode(IRETURN)));
        m.maxLocals = Type.getArgumentsAndReturnSizes(desc) >> 2;
        m.maxStack = 1;
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", point));
        if (atOrdinal >= 0) at.values.addAll(List.of("ordinal", atOrdinal));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/ModifyVariable;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<Object>(List.of(selector)), "at", at));
        if (ordinal >= 0) a.values.addAll(List.of("ordinal", ordinal));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(m);
        return n;
    }

    /** What is left of the hook: the method it names and the handler Mixin calls. */
    private static String translated(ClassNode n) {
        return translated(n, Mc1201Tables.get());
    }

    private static String translated(ClassNode n, Mc1201Tables tables) {
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), tables, st);
        List<String> out = new ArrayList<>(List.of("dropped " + st.repair.dropped));
        for (MethodNode m : n.methods) {
            List<AnnotationNode> all = new ArrayList<>();
            if (m.visibleAnnotations != null) all.addAll(m.visibleAnnotations);
            if (m.invisibleAnnotations != null) all.addAll(m.invisibleAnnotations);
            for (AnnotationNode a : all) {
                if (!a.desc.endsWith("/ModifyVariable;")) continue;
                out.add(((List<?>) a.values.get(a.values.indexOf("method") + 1)).get(0) + " by " + m.desc);
                int o = a.values.indexOf("ordinal");
                if (o >= 0) out.add("ordinal " + a.values.get(o + 1));
            }
        }
        return String.join("\n", out);
    }

    @Test
    void theLimitOfTheCloneCommandIsAskedWhereItIsCounted() {
        String place = "Lnet/minecraft/server/commands/CloneCommands$DimensionAndPosition;", rest = "Ljava/util/function/Predicate;Lnet/minecraft/server/commands/CloneCommands$Mode;)I";
        String old = "clone(" + SOURCE + "Lnet/minecraft/core/BlockPos;".repeat(3) + rest, now = "clone(" + SOURCE + place.repeat(3) + rest;
        assertEquals("dropped 0\n" + now + " by (I" + SOURCE + place.repeat(3) + rest, translated(hook(CLONE, "(I" + SOURCE + ")I", old, "STORE", 0, -1)));
    }

    @Test
    void theKeyOfATextIsTakenWhereTheGameMakesIt() {
        keyOfAText("Lorg/kylebeep/legacyconnector/v1_18_2/migrate/LegacyTranslatableComponent1182;<init>");
        keyOfAText("org/kylebeep/legacyconnector/v1_18_2/migrate/LegacyTranslatableComponent1182.<init>"); // Mixin's other form, the one in the mod's jar
        // and the class under the name it still has when this step sees it
        keyOfAText("Lnet/minecraft/network/chat/TranslatableComponent;<init>");
        keyOfAText("net/minecraft/network/chat/TranslatableComponent.<init>");
    }

    private static void keyOfAText(String constructor) {
        keyOfAText(constructor, Mc1201Tables.get());
        keyOfAText(constructor, Mc1201Tables.forSource("1.16.5"));
    }

    private static void keyOfAText(String constructor, Mc1201Tables tables) {
        String text = constructor + "(Ljava/lang/String;[Ljava/lang/Object;)V";
        ClassNode n = hook("net/minecraft/client/multiplayer/ClientPacketListener", "(Ljava/lang/String;)Ljava/lang/String;",
                "handleSetEntityPassengersPacket(Lnet/minecraft/network/protocol/game/ClientboundSetPassengersPacket;)V", "INVOKE", -1, -1);
        MethodNode m = n.methods.get(0);
        m.access = ACC_PRIVATE;
        m.instructions.set(m.instructions.getFirst(), new VarInsnNode(ALOAD, 1));
        m.maxLocals = 2;
        AnnotationNode a = m.visibleAnnotations.get(0), at = (AnnotationNode) a.values.get(a.values.indexOf("at") + 1);
        at.values.addAll(List.of("target", text));
        a.desc = "Lorg/spongepowered/asm/mixin/injection/ModifyArg;";
        assertEquals("dropped 0", translated(n, tables));
        assertEquals("Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;",
                at.values.get(at.values.indexOf("target") + 1));
    }

    @Test
    void theBlocksOfEveryTradeAreAsked() {
        String predicate = "Ljava/util/function/Predicate;", rest = SET + SET + "Lnet/minecraft/sounds/SoundEvent;)L" + TRADE + ";";
        String old = "register(Ljava/lang/String;Lnet/minecraft/world/entity/ai/village/poi/PoiType;" + rest;
        String desc = "(" + SET + "Ljava/lang/String;)" + SET;
        assertEquals("dropped 0\nregister(Ljava/lang/String;" + predicate + predicate + rest + " by " + desc + "\nordinal 1", translated(hook(TRADE, desc, old, "HEAD", -1, 1)));
    }
}
