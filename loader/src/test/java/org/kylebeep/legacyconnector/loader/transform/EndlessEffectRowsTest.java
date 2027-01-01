package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Minecraft has effects without an end since 1.19.4: a mod for an older one has its largest number translated, and reads a number of its own game; newer mods do not. */
class EndlessEffectRowsTest implements Opcodes {
    private static final String EFFECT = "net/minecraft/world/effect/MobEffect", INSTANCE = "net/minecraft/world/effect/MobEffectInstance";
    private static final String[] FLAGS = {"I", "II", "IIZZ", "IIZZZ"};

    private static ClassNode translated(String source, MethodNode method, String sup) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/Mod";
        n.superName = sup;
        n.methods.add(method);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource(source));
        return n;
    }

    private static List<String> calls(ClassNode n) {
        List<String> out = new ArrayList<>();
        for (MethodNode m : n.methods) for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) {
            out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name + (c.name.equals("<init>") ? c.desc : ""));
        }
        return out;
    }

    private static List<String> given(String source, String numbers) {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "give", "(L" + EFFECT + ";)L" + INSTANCE + ";", null, null);
        m.instructions.add(new TypeInsnNode(NEW, INSTANCE));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new LdcInsnNode(Integer.MAX_VALUE));
        for (int i = 1; i < numbers.length(); i++) m.instructions.add(new InsnNode(ICONST_1));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, INSTANCE, "<init>", "(L" + EFFECT + ";" + numbers + ")V", false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 8;
        m.maxLocals = 1;
        return calls(translated(source, m, "java/lang/Object"));
    }

    private static List<String> read(String source, int op, String sup) {
        MethodNode m = op == INVOKESPECIAL ? new MethodNode(ACC_PUBLIC, "left", "()I", null, null)
                : new MethodNode(ACC_PUBLIC | ACC_STATIC, "left", "(L" + INSTANCE + ";)I", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(op, INSTANCE, "getDuration", "()I", false));
        m.instructions.add(new InsnNode(IRETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        return calls(translated(source, m, sup));
    }

    @Test
    void forEverOfAnOlderModIsTranslatedWhereItMakesTheEffect() {
        for (String source : new String[] {"1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.19.3"}) {
            for (String numbers : FLAGS) {
                List<String> calls = given(source, numbers);
                assertTrue(calls.contains("EndlessEffects.toModern"), source + " " + numbers + " " + calls);
                assertTrue(calls.contains("MobEffectInstance.<init>(Lnet/minecraft/core/Holder;" + numbers + ")V"), source + " " + numbers + " " + calls);
            }
        }
    }

    @Test
    void anOlderModReadsItsOwnNumber() {
        for (String source : new String[] {"1.13.2", "1.16.5", "1.19.2", "1.19.3"}) {
            assertEquals(List.of("EndlessEffects.toOld"), read(source, INVOKEVIRTUAL, "java/lang/Object"), source);
            assertEquals(List.of("EndlessEffects.toOldSuper"), read(source, INVOKESPECIAL, INSTANCE), source);
        }
    }

    @Test
    void modsThatKnowEndlessEffectsAreLeftAlone() {
        for (String source : new String[] {"1.19.4", "1.20.1"}) {
            for (String numbers : FLAGS) assertTrue(given(source, numbers).stream().noneMatch(c -> c.startsWith("EndlessEffects")), source + " " + numbers);
            assertEquals(List.of("MobEffectInstance.getDuration"), read(source, INVOKEVIRTUAL, "java/lang/Object"), source);
        }
    }

    /** The class is left out of the tables the 1.19.4 stage shares; 1.19.3, the last version with the mark, has the rows in its own. */
    @Test
    void theOldNoCounterMarkStillHasItsRow() {
        for (String source : new String[] {"1.18.2", "1.19.2", "1.19.3"}) {
            assertTrue(Mc1201Tables.forSource(source).calls.containsKey(INSTANCE + ".setNoCounter(Z)V"), source);
            assertTrue(Mc1201Tables.forSource(source).calls.containsKey(INSTANCE + ".isNoCounter()Z"), source);
        }
    }
}
