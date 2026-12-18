package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Recipe rows of the 1.19.2 and 1.20.1 forward tables found by the ATM8 (1.19.2) recipe parse errors. */
class RecipeRows1192Test implements Opcodes {
    private static ClassNode cls(String name, String superName) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = superName;
        return n;
    }

    private static MethodNode migrate(ClassNode n, MethodNode m, String source) {
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource(source));
        return m;
    }

    private static String calls(MethodNode m) {
        StringBuilder sb = new StringBuilder();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode mi) sb.append(mi.owner).append('.').append(mi.name).append(mi.desc).append('\n');
            if (in instanceof FieldInsnNode fi) sb.append(fi.owner).append('.').append(fi.name).append(':').append(fi.desc).append('\n');
        }
        return sb.toString();
    }

    /** A smithing upgrade wrapper reads the 1.19.2 serializer constant: it is the transform serializer now (it was null, and fromJson threw). */
    @Test
    void smithingSerializerConstantIsTheTransformOne() {
        ClassNode n = cls("test/UpgradeSerializer", "java/lang/Object");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "inner", "()Lnet/minecraft/world/item/crafting/RecipeSerializer;", null, null);
        m.instructions.add(new FieldInsnNode(GETSTATIC, "net/minecraft/world/item/crafting/RecipeSerializer", "SMITHING", "Lnet/minecraft/world/item/crafting/RecipeSerializer;"));
        m.instructions.add(new InsnNode(ARETURN));
        String out = calls(migrate(n, m, "1.19.2"));
        assertTrue(out.contains("RecipeSerializer.SMITHING_TRANSFORM:"), out);
    }

    /** A cooking recipe subclass calls the 1.19.2 super constructor (type, id, group, ...): it becomes 1.21.1's (type, group, category, ...). */
    @Test
    void cookingRecipeSuperConstructorOf1192() {
        ClassNode n = cls("test/GrillRecipe", "net/minecraft/world/item/crafting/AbstractCookingRecipe");
        String old = "(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/resources/ResourceLocation;Ljava/lang/String;"
                + "Lnet/minecraft/world/item/crafting/Ingredient;Lnet/minecraft/world/item/ItemStack;FI)V";
        MethodNode m = new MethodNode(ACC_PUBLIC, "<init>", old, null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        for (int i = 1; i <= 5; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
        m.instructions.add(new VarInsnNode(FLOAD, 6));
        m.instructions.add(new VarInsnNode(ILOAD, 7));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, "net/minecraft/world/item/crafting/AbstractCookingRecipe", "<init>", old, false));
        m.instructions.add(new InsnNode(RETURN));
        String out = calls(migrate(n, m, "1.19.2"));
        assertTrue(out.contains("net/minecraft/world/item/crafting/AbstractCookingRecipe.<init>(Lnet/minecraft/world/item/crafting/RecipeType;Ljava/lang/String;"
                + "Lnet/minecraft/world/item/crafting/CookingBookCategory;Lnet/minecraft/world/item/crafting/Ingredient;Lnet/minecraft/world/item/ItemStack;FI)V"), out);
        assertTrue(out.contains("Recipes1192.cookingCategory"), out);
    }

    /** Forge's RecipeManager.fromJson with a condition context (nested recipes of a sequenced assembly) goes to the helper. */
    @Test
    void recipeManagerFromJsonWithContext() {
        ClassNode n = cls("test/Sequenced", "java/lang/Object");
        String desc = "(Lnet/minecraft/resources/ResourceLocation;Lcom/google/gson/JsonObject;Lnet/neoforged/neoforge/common/conditions/ICondition$IContext;)"
                + "Lnet/minecraft/world/item/crafting/Recipe;";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "read", desc, null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new VarInsnNode(ALOAD, 2));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "net/minecraft/world/item/crafting/RecipeManager", "fromJson", desc, false));
        m.instructions.add(new InsnNode(ARETURN));
        String out = calls(migrate(n, m, "1.20.1"));
        assertEquals("org/kylepitcock/legacyconnector/v1_20_1/migrate/Round6Compat.recipeFromJson" + desc + "\n", out);
    }
}
