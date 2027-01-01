package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The dimension effects map, which 1.21.1 kept under its name and type but reads no longer: a mixin's shadow of it is the layer's live map. */
class DimensionEffectsShadow1165Test implements Opcodes {
    private static final String SKY = "net/minecraft/client/renderer/DimensionSpecialEffects", EFFECTS = "Lit/unimi/dsi/fastutil/objects/Object2ObjectMap;";

    private static ClassNode cls(String name, String sup) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = sup;
        return n;
    }

    private static List<String> uses(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (var in : m.instructions) {
            if (in instanceof MethodInsnNode c) out.add(c.owner + "." + c.name + c.desc);
            if (in instanceof FieldInsnNode f) out.add(f.owner + "." + f.name);
        }
        return out;
    }

    private static ClassNode mixin(String name, String target) {
        ClassNode n = cls(name, "java/lang/Object");
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        a.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(a));
        return n;
    }

    /** A mixin into the dimension effects that puts its own through a shadow of the map when the class loads. */
    @Test
    void aShadowOfTheDimensionEffectsIsTheLayersView() {
        for (String version : new String[] {"1.16.5", "1.17.1", "1.18.2"}) {
            ClassNode n = mixin("mod/mixin/SkyMixin", SKY);
            FieldNode shadow = new FieldNode(ACC_PRIVATE | ACC_STATIC | ACC_FINAL, "EFFECTS", EFFECTS, null, null);
            shadow.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
            n.fields.add(shadow);
            MethodNode m = new MethodNode(ACC_PRIVATE | ACC_STATIC, "effects", "()Ljava/lang/Object;", null, null);
            m.instructions.add(new FieldInsnNode(GETSTATIC, n.name, "EFFECTS", EFFECTS));
            m.instructions.add(new InsnNode(ARETURN));
            m.maxStack = 1;
            n.methods.add(m);
            Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource(version), new Mixin1201.Stats());
            assertEquals(List.of("org/kylebeep/legacyconnector/v1_16_5/client/DimensionEffects1165.effects()" + EFFECTS), uses(m), version);
            assertTrue(n.fields.isEmpty(), version);
        }
    }
}
