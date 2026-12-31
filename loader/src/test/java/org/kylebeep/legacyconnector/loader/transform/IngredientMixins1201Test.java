package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A mod mixes a method into Forge's custom ingredients (extending Forge's AbstractIngredient) that overrides a default of an interface it gives every
 * Ingredient. On 1.21.1 the mixin moves onto the class that carries the ingredient (the NeoForge record, or the data-component ingredient for the NBT
 * ones), the carrier implements the interface, and the interface default asks a plain Ingredient's custom part first.
 */
class IngredientMixins1201Test {
    private static final String BASE = "legacyconnector/v1_20_1/net/minecraftforge/common/crafting/AbstractIngredient";
    private static final String ITF = "m/IngredientExt";

    private static ClassNode mixin(String name, String... targets) {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT;
        n.name = name;
        n.superName = BASE;
        n.interfaces = new ArrayList<>();
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        List<Object> types = new ArrayList<>();
        for (String t : targets) types.add(Type.getObjectType(t));
        a.values = new ArrayList<>(List.of("value", types));
        n.invisibleAnnotations = new ArrayList<>(List.of(a));
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, BASE, "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(init);
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "ext$canMatch", "()Z", null, null);
        m.instructions.add(new InsnNode(Opcodes.ICONST_1));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        n.methods.add(m);
        return n;
    }

    private static void shadow(ClassNode n, String name, String desc) {
        FieldNode f = new FieldNode(Opcodes.ACC_PRIVATE, name, desc, null, null);
        f.invisibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;")));
        n.fields.add(f);
    }

    private static ClassNode itf() {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
        n.name = ITF;
        n.superName = "java/lang/Object";
        n.interfaces = new ArrayList<>();
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "ext$canMatch", "()Z", null, null);
        m.instructions.add(new InsnNode(Opcodes.ICONST_1));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        m.maxStack = 1;
        m.maxLocals = 1;
        n.methods.add(m);
        return n;
    }

    private static List<String> targets(ClassNode n) {
        List<String> out = new ArrayList<>();
        AnnotationNode a = n.invisibleAnnotations.get(0);
        for (Object o : (List<?>) a.values.get(1)) out.add(((Type) o).getInternalName());
        return out;
    }

    @Test
    void compoundAndDifferenceMixinsMoveOntoTheRecordsAndTheDefaultDispatches() {
        ClassNode diff = mixin("m/DifferenceMixin", "net/neoforged/neoforge/common/crafting/DifferenceIngredient");
        shadow(diff, "base", "Lnet/minecraft/world/item/crafting/Ingredient;");
        shadow(diff, "subtracted", "Lnet/minecraft/world/item/crafting/Ingredient;");
        ClassNode children = mixin("m/ChildrenMixin", "net/neoforged/neoforge/common/crafting/CompoundIngredient",
                "net/neoforged/neoforge/common/crafting/IntersectionIngredient");
        shadow(children, "children", "Ljava/util/List;");
        ClassNode ext = itf();
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(diff).add(children).add(ext);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(diff, Map.of(), h, Mc1201Tables.get(), st);
        Mixin1201.apply(children, Map.of(), h, Mc1201Tables.get(), st);
        assertEquals("java/lang/Record", diff.superName, String.valueOf(st.repair.notes));
        assertEquals(List.of("net/neoforged/neoforge/common/crafting/DifferenceIngredient"), targets(diff));
        assertTrue(diff.interfaces.contains(ITF), "the record implements the mod's interface");
        assertEquals("java/lang/Record", children.superName);
        assertFalse(st.droppedClasses.contains(diff.name) || st.droppedClasses.contains(children.name), String.valueOf(st.dropped));
        MethodInsnNode sup = null;
        for (AbstractInsnNode in : diff.methods.get(0).instructions) if (in instanceof MethodInsnNode mi) sup = mi;
        assertEquals("java/lang/Record", sup.owner);

        Mc1201Migration.apply(ext, h);
        MethodInsnNode first = null;
        for (AbstractInsnNode in : ext.methods.get(0).instructions) if (in instanceof MethodInsnNode mi) { first = mi; break; }
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/IngredientClasses1201", first.owner);
        assertEquals("customPart", first.name);
    }

    @Test
    void nbtIngredientMixinsMoveOntoTheDataComponentIngredient() {
        // the class table turned Forge's NBT ingredients into Ingredient: their runtime carrier is the data-component ingredient
        ClassNode trivial = mixin("m/TrivialMixin", "net/minecraft/world/item/crafting/Ingredient");
        ClassNode ext = itf();
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(trivial).add(ext);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(trivial, Map.of(), h, Mc1201Tables.get(), st);
        assertEquals(List.of(IngredientMixins1201.NBT_CARRIER, IngredientMixins1201.PARTIAL_CARRIER, IngredientMixins1201.STRICT_CARRIER), targets(trivial), String.valueOf(st.repair.notes));
        assertEquals("java/lang/Object", trivial.superName);
        assertTrue(trivial.interfaces.contains(ITF));
    }

    @Test
    void aShadowTheCarrierLacksKeepsTheOldOutcome() {
        ClassNode bad = mixin("m/BadMixin", "net/neoforged/neoforge/common/crafting/DifferenceIngredient");
        shadow(bad, "minuend", "Lnet/minecraft/world/item/crafting/Ingredient;");
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(bad);
        Mixin1201.Stats st = new Mixin1201.Stats();
        Mixin1201.apply(bad, Map.of(), h, Mc1201Tables.get(), st);
        assertEquals(BASE, bad.superName);
        assertTrue(st.repair.notes.stream().anyMatch(n -> n.contains("not moved") && n.contains("minuend")), String.valueOf(st.repair.notes));
    }

    @Test
    void anInterfaceNoIngredientMixinOverridesIsLeftAlone() {
        ClassNode ext = itf();
        Mc1201Hierarchy h = new Mc1201Hierarchy().add(ext);
        Mc1201Migration.apply(ext, h);
        assertEquals(Opcodes.ICONST_1, ext.methods.get(0).instructions.getFirst().getOpcode());
    }
}
