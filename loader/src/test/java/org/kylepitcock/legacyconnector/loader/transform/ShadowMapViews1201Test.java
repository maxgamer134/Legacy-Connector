package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A mixin's {@code @Shadow} of a map field whose key type 1.21.1 changed reads through a view keyed the 1.20.1 way, found from the two key types. */
class ShadowMapViews1201Test {
    private static ClassNode mixin(String field, String key) {
        ClassNode n = new ClassNode();
        n.name = "mod/mixin/BakeryMixin";
        n.superName = "java/lang/Object";
        n.access = Opcodes.ACC_PUBLIC;
        FieldNode f = new FieldNode(Opcodes.ACC_PRIVATE, field, "Ljava/util/Map;", "Ljava/util/Map<" + key + "Ljava/lang/Object;>;", null);
        f.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(f);
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE, "init", "()V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, n.name, field, "Ljava/util/Map;"));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(m);
        return n;
    }

    private static String after(ClassNode n, String field) {
        for (AbstractInsnNode in : n.methods.get(0).instructions) {
            if (in instanceof FieldInsnNode fi && fi.name.equals(field)) return in.getNext() instanceof MethodInsnNode mi ? mi.owner + "." + mi.name : null;
        }
        return null;
    }

    private static final String RL = "Lnet/minecraft/resources/ResourceLocation;";
    private static final String BAKERY = "net/minecraft/client/resources/model/ModelBakery";

    @Test
    void bakeryTopLevelModelsReadThroughTheModelMapView() {
        ClassNode n = mixin("topLevelModels", RL);
        Mixin1201.wrapShadowMapViews(n, List.of(BAKERY), new Mc1201Hierarchy(), new ArrayList<>());
        assertEquals("org/kylepitcock/legacyconnector/v1_20_1/migrate/ModelMapView1201.of", after(n, "topLevelModels"));
    }

    @Test
    void activeEffectsOfASubclassTargetStillReadThroughTheEffectView() {
        ClassNode n = mixin("activeEffects", "Lnet/minecraft/world/effect/MobEffect;");
        Mixin1201.wrapShadowMapViews(n, List.of("net/minecraft/world/entity/player/Player"), new Mc1201Hierarchy(), new ArrayList<>());
        assertEquals("org/kylepitcock/legacyconnector/v1_20_1/migrate/EffectMapView1201.of", after(n, "activeEffects"));
    }

    @Test
    void aMapWhoseKeyDidNotChangeIsLeftAlone() {
        ClassNode n = mixin("unbakedCache", RL);
        Mixin1201.wrapShadowMapViews(n, List.of(BAKERY), new Mc1201Hierarchy(), new ArrayList<>());
        assertNull(after(n, "unbakedCache"));
    }

    @Test
    void aKeyChangeWithoutConverterIsNotedAsALoss() {
        ClassNode n = mixin("topLevelModels", "Ljava/lang/String;");
        List<String> notes = new ArrayList<>();
        Mixin1201.wrapShadowMapViews(n, List.of(BAKERY), new Mc1201Hierarchy(), notes);
        assertNull(after(n, "topLevelModels"));
        assertEquals(1, notes.size());
        assertTrue(notes.get(0).contains("loss"), notes.get(0));
    }

    @Test
    void theIndexKnowsTheChangedKeys() {
        assertEquals("Lnet/minecraft/client/resources/model/ModelResourceLocation;", Mixin1201.mapKeys().get(BAKERY + ".topLevelModels"));
        assertEquals("Lnet/minecraft/world/effect/MobEffect;", Mixin1201.firstTypeArgument("Ljava/util/Map<Lnet/minecraft/world/effect/MobEffect;Ljava/lang/Object;>;"));
        assertEquals("Lnet/minecraft/core/Holder<Lnet/minecraft/world/effect/MobEffect;>;",
                Mixin1201.firstTypeArgument("Ljava/util/Map<Lnet/minecraft/core/Holder<Lnet/minecraft/world/effect/MobEffect;>;Ljava/lang/Object;>;"));
    }
}
