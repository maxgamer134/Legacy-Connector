package org.kylepitcock.legacyconnector.loader.transform;

import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.Type;

/**
 * The 1.11.2 to 1.12.2 changes that are not a rename, a call redirect or a one-to-one bridge method table row (see docs/wiki/Legacy-1.11.2-Estimate.md).
 * Applies to jars whose {@code sourceVersion} is {@link LegacyVersion#V1_11_2}; the tables of the rest are in {@code legacyconnector/forward/1.11.2/}.
 */
public final class Forward1112 {
    private Forward1112() {}

    /**
     * 1.12's {@code IRecipe.canFit(int, int)} is abstract; 1.11 recipes stated their size with {@code getRecipeSize()} instead. A recipe class that has
     * the second and not the first gets {@code canFit(w, h) = getRecipeSize() <= w * h} (without a branch, so the class needs no stack map frame).
     *
     * <p>1.12 also made {@code IRecipe} a registry entry ({@link #registryEntry}).</p>
     *
     * @return the number of methods added
     */
    public static int apply(ClassNode node, Hierarchy h, LegacyVersion source) {
        if (source != LegacyVersion.V1_11_2 || (node.access & Opcodes.ACC_INTERFACE) != 0) return 0;
        String recipe = h.relocate("net/minecraft/item/crafting/IRecipe");
        if (!h.isSubclassOf(node.name, recipe)) return 0;
        return canFit(node) + registryEntry(node, h, recipe);
    }

    private static int canFit(ClassNode node) {
        boolean size = false;
        for (MethodNode m : node.methods) {
            if (m.name.equals("canFit") && m.desc.equals("(II)Z")) return 0;
            if (m.name.equals("getRecipeSize") && m.desc.equals("()I") && (m.access & Opcodes.ACC_STATIC) == 0) size = true;
        }
        if (!size) return 0;
        InsnList il = new InsnList();
        il.add(new VarInsnNode(Opcodes.ILOAD, 1));
        il.add(new VarInsnNode(Opcodes.ILOAD, 2));
        il.add(new InsnNode(Opcodes.IMUL));
        il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "getRecipeSize", "()I", false));
        il.add(new InsnNode(Opcodes.ISUB));
        il.add(new IntInsnNode(Opcodes.BIPUSH, 31));
        il.add(new InsnNode(Opcodes.IUSHR));
        il.add(new InsnNode(Opcodes.ICONST_1));
        il.add(new InsnNode(Opcodes.IXOR));
        il.add(new InsnNode(Opcodes.IRETURN));
        MethodNode canFit = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, "canFit", "(II)Z", null, null);
        canFit.instructions = il;
        canFit.maxLocals = 3;
        canFit.maxStack = 3;
        node.methods.add(canFit);
        return 1;
    }

    /**
     * 1.12's {@code IRecipe} extends {@code IForgeRegistryEntry}; a 1.11 recipe class that implements it itself (its superclass is no recipe) has no
     * {@code getRegistryName}/{@code setRegistryName}/{@code getRegistryType}, and the recipe registry's first call threw AbstractMethodError. It gets
     * them over a field of its own, as {@code IForgeRegistryEntry.Impl} keeps the name.
     */
    private static int registryEntry(ClassNode node, Hierarchy h, String recipe) {
        if (node.superName != null && h.isSubclassOf(node.superName, recipe)) return 0;
        for (MethodNode m : node.methods) if (m.name.equals("getRegistryName") && m.desc.startsWith("()")) return 0;
        String rl = h.relocate("net/minecraft/util/ResourceLocation");
        String field = "mcc$registryName1112";
        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC, field, "L" + rl + ";", null, null));

        MethodNode set = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, "setRegistryName", "(L" + rl + ";)Ljava/lang/Object;", null, null);
        set.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        set.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        set.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, field, "L" + rl + ";"));
        set.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        set.instructions.add(new InsnNode(Opcodes.ARETURN));
        set.maxLocals = 2;
        set.maxStack = 2;

        MethodNode get = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, "getRegistryName", "()L" + rl + ";", null, null);
        get.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        get.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, field, "L" + rl + ";"));
        get.instructions.add(new InsnNode(Opcodes.ARETURN));
        get.maxLocals = 1;
        get.maxStack = 1;

        MethodNode type = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, "getRegistryType", "()Ljava/lang/Class;", null, null);
        type.instructions.add(new LdcInsnNode(Type.getObjectType(recipe)));
        type.instructions.add(new InsnNode(Opcodes.ARETURN));
        type.maxLocals = 1;
        type.maxStack = 1;

        node.methods.add(set);
        node.methods.add(get);
        node.methods.add(type);
        return 3;
    }
}
