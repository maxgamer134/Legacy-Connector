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
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * {@code RecipeManager.byName} is a map by id in 1.20.1 and in 1.21.1, but held recipes and holds their holders since. A mixin that shadows it and sets it to
 * a map with recipes of its own ended every join: "ShapedRecipe cannot be cast to RecipeHolder" (Platform, for Vanilla Backport).
 */
class RecipesByNameShadow1201Test implements Opcodes {
    private static final String MANAGER = "net/minecraft/world/item/crafting/RecipeManager", MAP = "Ljava/util/Map;";
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyRecipeMaps";

    @Test
    void aShadowReadsAndSetsRecipes() {
        for (String version : List.of("1.18.2", "1.19.2", "1.20.1")) {
            ClassNode n = new ClassNode();
            n.version = V17;
            n.access = ACC_PUBLIC | ACC_ABSTRACT;
            n.name = "m/RecipesMixin";
            n.superName = "java/lang/Object";
            AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
            mixin.values = new ArrayList<>(List.of("value", new ArrayList<Object>(List.of(Type.getObjectType(MANAGER)))));
            n.invisibleAnnotations = new ArrayList<>(List.of(mixin));
            FieldNode f = new FieldNode(ACC_PRIVATE, "byName", MAP, null, null);
            f.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
            n.fields.add(f);
            MethodNode m = new MethodNode(ACC_PUBLIC, "again", "()V", null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new FieldInsnNode(GETFIELD, n.name, "byName", MAP));
            m.instructions.add(new FieldInsnNode(PUTFIELD, n.name, "byName", MAP));
            m.instructions.add(new InsnNode(RETURN));
            m.maxStack = 2;
            m.maxLocals = 1;
            n.methods.add(m);
            Mixin1201.apply(n, Map.of(), new Mc1201Hierarchy(), Mc1201Tables.forSource(version), new Mixin1201.Stats());

            List<String> calls = new ArrayList<>(), fields = new ArrayList<>();
            for (AbstractInsnNode in : n.methods.get(0).instructions) {
                if (in instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name);
                if (in instanceof FieldInsnNode x) fields.add(x.name);
            }
            assertEquals(List.of(HELPER + ".byName", HELPER + ".setByName"), calls, version);
            assertEquals(List.of(), fields, version);
            assertTrue(n.fields.isEmpty(), version);
        }
    }
}
