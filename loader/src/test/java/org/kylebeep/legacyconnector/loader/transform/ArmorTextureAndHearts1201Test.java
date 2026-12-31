package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.InjectionRepair;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Two rows of 1.16.5 to 1.20.1 mods: Forge's {@code HumanoidArmorLayer.getArmorResource}, which the layer puts back, so that an injection into it and a call
 * of it stay; and {@code LivingEntity.setAbsorptionAmount}, which 1.21.1 clamps to an attribute that is 0.
 */
class ArmorTextureAndHearts1201Test implements Opcodes {
    private static final String LAYER = "net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer";
    private static final String OLD = "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;"
            + "Ljava/lang/String;)Lnet/minecraft/resources/ResourceLocation;";

    @Test
    void aHookOnTheArmourTextureIsKept() {
        MethodNode h = new MethodNode(ACC_PRIVATE, "texture", OLD.substring(0, OLD.indexOf(')'))
                + "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V", null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "HEAD"));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        a.values = new ArrayList<>(List.of("at", new ArrayList<>(List.of(at)), "method", new ArrayList<>(List.of("getArmorResource")), "cancellable", Boolean.TRUE,
                "remap", Boolean.FALSE));
        h.visibleAnnotations = new ArrayList<>(List.of(a));
        h.instructions.add(new InsnNode(RETURN));
        h.maxLocals = 6;
        ClassNode node = new ClassNode();
        node.name = "mod/mixin/ArmorLayerMixin";
        node.methods.add(h);
        InjectionRepair.run(node, List.of(LAYER), new McHostIndex1201(new Mc1201Hierarchy()), Map.of(), new InjectionRepair.Counts());
        assertTrue(node.methods.contains(h), "the injector is kept");
        assertTrue(((String) ((List<?>) a.values.get(3)).get(0)).startsWith("getArmorResource"), a.values.toString());
    }

    private static ClassNode cls(String name, String sup) {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = name;
        c.superName = sup;
        return c;
    }

    private static List<String> calls(ClassNode c, int opcode, String owner, String name, String desc) {
        return calls("1.20.1", c, opcode, owner, name, desc);
    }

    private static List<String> calls(String source, ClassNode c, int opcode, String owner, String name, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC, "run", desc, null, null);
        m.instructions.add(new MethodInsnNode(opcode, owner, name, desc, false));
        m.instructions.add(new InsnNode(RETURN));
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h, Mc1201Tables.forSource(source));
        new SoftLink1201(List.of(c), h).apply(c);
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode mi) out.add(mi.getOpcode() + " " + mi.owner + "." + mi.name + mi.desc);
        return out;
    }

    /** A call of the method, and the super call of a mod's own armor layer, reach the put-back with the hooks in it. */
    @Test
    void callsOfTheArmourTextureReachThePutBack() {
        assertEquals(List.of(INVOKEVIRTUAL + " " + LAYER + ".getArmorResource" + OLD),
                calls(cls("mod/Caller", "java/lang/Object"), INVOKEVIRTUAL, LAYER, "getArmorResource", OLD));
        assertEquals(List.of(INVOKESPECIAL + " " + LAYER + ".getArmorResource" + OLD),
                calls(cls("mod/OwnLayer", LAYER), INVOKESPECIAL, LAYER, "getArmorResource", OLD));
    }

    /** The older mods on the same pipeline: Forge 36, 40 and 43 have the same method, and the game clamped the hearts in none of them. */
    @Test
    void olderModsTakeTheSameWay() {
        for (String source : List.of("1.16.5", "1.18.2", "1.19.2")) {
            assertEquals(List.of(INVOKEVIRTUAL + " " + LAYER + ".getArmorResource" + OLD),
                    calls(source, cls("mod/Caller", "java/lang/Object"), INVOKEVIRTUAL, LAYER, "getArmorResource", OLD), source);
            assertEquals(List.of(INVOKESTATIC + " org/kylebeep/legacyconnector/core/LegacyAbsorption.set(Lnet/minecraft/world/entity/LivingEntity;F)V"),
                    calls(source, cls("mod/Hearts", "java/lang/Object"), INVOKEVIRTUAL, "net/minecraft/world/entity/player/Player", "setAbsorptionAmount", "(F)V"), source);
        }
    }

    @Test
    void goldenHeartsRaiseTheirMaximum() {
        String helper = INVOKESTATIC + " org/kylebeep/legacyconnector/core/LegacyAbsorption.set(Lnet/minecraft/world/entity/LivingEntity;F)V";
        for (String owner : List.of("net/minecraft/world/entity/LivingEntity", "net/minecraft/world/entity/player/Player", "net/minecraft/server/level/ServerPlayer")) {
            assertEquals(List.of(helper), calls(cls("mod/Hearts", "java/lang/Object"), INVOKEVIRTUAL, owner, "setAbsorptionAmount", "(F)V"), owner);
        }
        // the super call of an override stays: through the helper it would be the override again
        assertEquals(List.of(INVOKESPECIAL + " net/minecraft/world/entity/monster/Monster.setAbsorptionAmount(F)V"),
                calls(cls("mod/Mob", "net/minecraft/world/entity/monster/Monster"), INVOKESPECIAL, "net/minecraft/world/entity/monster/Monster", "setAbsorptionAmount", "(F)V"));
    }
}
