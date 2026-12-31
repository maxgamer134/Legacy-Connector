package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

/** 1.20.1 took an effect's curative items from any override of {@code IForgeMobEffect.getCurativeItems}, an interface default among them. */
class CurativeInterface1201Test implements Opcodes {
    private static final String EXTENSION = "net/neoforged/neoforge/common/extensions/IMobEffectExtension";
    private static final String NAMED = "org/kylebeep/legacyconnector/v1_20_1/migrate/Cures1201$Named";
    private static final String FILL = "(Ljava/util/Set;Lnet/minecraft/world/effect/MobEffectInstance;)V";

    private static ClassNode apply(int access, String name, String sup, String... interfaces) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = access;
        c.name = name;
        c.superName = sup;
        for (String i : interfaces) c.interfaces.add(i);
        MethodNode m = new MethodNode(ACC_PUBLIC, "getCurativeItems", "()Ljava/util/List;", null, null);
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ARETURN));
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
        return c;
    }

    private static long fills(ClassNode c) {
        return c.methods.stream().filter(m -> m.name.equals("fillEffectCures") && m.desc.equals(FILL)).count();
    }

    @Test
    void anInterfaceDefaultFillsTheCures() {
        ClassNode c = apply(ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT, "test/EffectMixin", "java/lang/Object", EXTENSION);
        assertEquals(1, fills(c));
        assertTrue(c.interfaces.contains(NAMED));
    }

    /** Both rows fit an effect class: it still gets one method. */
    @Test
    void anEffectClassGetsItOnce() {
        ClassNode c = apply(ACC_PUBLIC, "test/ModEffect", "net/minecraft/world/effect/MobEffect");
        assertEquals(1, fills(c));
        assertEquals(1, c.interfaces.stream().filter(NAMED::equals).count());
    }
}
