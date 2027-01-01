package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Recipes read out of the game's own collections. Up to 1.20.1 they held {@code Recipe}s, since 1.20.2 {@code RecipeHolder}s; the erased types are the same,
 * so the code links and fails when it runs. The calls that hand out such a collection have rows; a mixin also gets one as an argument, a local or a shadow
 * field, where no call of the mod is involved. Two places name the recipe type, and both ask {@code RecipeCompat.listed} first now:
 * <ul>
 * <li>the cast of what a generic call just answered ({@code list.get(0)}, {@code iterator.next()}, {@code entry.getValue()});</li>
 * <li>a lambda or method reference over recipes for an interface that takes an {@code Object} ({@code forEach(recipe -> ...)}), which casts in its generated
 * class: it goes through a static method of the mod's class.</li>
 * </ul>
 */
final class ListedRecipes1201 {
    private static final String RECIPE = "net/minecraft/world/item/crafting/Recipe";
    private static final String HELPER = Mc1201Tables.HELPER_PACKAGE + "RecipeCompat";
    private static final String OBJECT = "java/lang/Object";

    private ListedRecipes1201() {
    }

    private static boolean recipe(Type t, Mc1201Hierarchy h) {
        return t.getSort() == Type.OBJECT && (t.getInternalName().equals(RECIPE)
                || t.getInternalName().startsWith("net/minecraft/world/item/crafting/") && h.isSubclassOf(t.getInternalName(), RECIPE));
    }

    /** Puts the question in front of the cast; false when it casts something else. */
    static boolean cast(MethodNode m, TypeInsnNode cast, Mc1201Hierarchy h) {
        AbstractInsnNode before = cast.getPrevious();
        while (before != null && before.getOpcode() < 0) before = before.getPrevious();
        if (!(before instanceof MethodInsnNode call) || !call.desc.endsWith(")L" + OBJECT + ";") || call.owner.equals(HELPER)) return false;
        if (!recipe(Type.getObjectType(cast.desc), h)) return false;
        m.instructions.insertBefore(cast, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "listed", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
        return true;
    }

    /** Points the lambda at a generated method that takes the entry as it is, or answers false; the method goes to {@code made}. */
    static boolean lambda(ClassNode node, InvokeDynamicInsnNode d, Mc1201Hierarchy h, List<MethodNode> made) {
        if (node == null || !d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") || d.bsmArgs.length < 3 || !(d.bsmArgs[0] instanceof Type sam)
                || !(d.bsmArgs[1] instanceof Handle impl) || !(d.bsmArgs[2] instanceof Type typed)) return false;
        Type[] erased = sam.getArgumentTypes();
        Type[] params = typed.getArgumentTypes();
        boolean any = false;
        for (int i = 0; i < params.length; i++) any |= erased[i].getDescriptor().equals("L" + OBJECT + ";") && recipe(params[i], h);
        if (!any) return false;
        int op = switch (impl.getTag()) {
            case Opcodes.H_INVOKESTATIC -> Opcodes.INVOKESTATIC;
            case Opcodes.H_INVOKEINTERFACE -> Opcodes.INVOKEINTERFACE;
            case Opcodes.H_INVOKEVIRTUAL -> Opcodes.INVOKEVIRTUAL;
            case Opcodes.H_INVOKESPECIAL -> Opcodes.INVOKESPECIAL;   // the class's own private lambda body, called on its own instance
            default -> -1;
        };
        if (op < 0) return false;
        List<Type> takes = new ArrayList<>();
        if (op != Opcodes.INVOKESTATIC) takes.add(Type.getObjectType(impl.getOwner()));
        takes.addAll(List.of(Type.getArgumentTypes(impl.getDesc())));
        Type[] captured = Type.getArgumentTypes(d.desc);
        if (takes.size() != captured.length + params.length) return false;
        Type[] newParams = params.clone();
        for (int i = 0; i < params.length; i++) {
            Type to = takes.get(captured.length + i);
            if (to.getSort() < Type.ARRAY != params[i].getSort() < Type.ARRAY) return false;   // boxing is the metafactory's: left alone
            if (to.getSort() < Type.ARRAY && !to.equals(params[i])) return false;
            if (erased[i].getDescriptor().equals("L" + OBJECT + ";") && recipe(params[i], h)) newParams[i] = Type.getObjectType(OBJECT);
        }
        StringBuilder desc = new StringBuilder("(");
        for (Type t : captured) desc.append(t.getDescriptor());
        for (Type t : newParams) desc.append(t.getDescriptor());
        Type result = Type.getReturnType(impl.getDesc());
        desc.append(')').append(result.getDescriptor());
        String name = "lambda$mcc$listed$" + (node.methods.size() + made.size());
        MethodNode a = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, name, desc.toString(), null, null);
        int slot = 0;
        for (Type t : captured) {
            a.visitVarInsn(t.getOpcode(Opcodes.ILOAD), slot);
            slot += t.getSize();
        }
        for (int i = 0; i < newParams.length; i++) {
            a.visitVarInsn(newParams[i].getOpcode(Opcodes.ILOAD), slot);
            slot += newParams[i].getSize();
            Type to = takes.get(captured.length + i);
            if (!newParams[i].equals(params[i])) a.visitMethodInsn(Opcodes.INVOKESTATIC, HELPER, "listed", "(Ljava/lang/Object;)Ljava/lang/Object;", false);
            if (to.getSort() >= Type.ARRAY && !to.equals(newParams[i]) && !to.getInternalName().equals(OBJECT)) a.visitTypeInsn(Opcodes.CHECKCAST, to.getInternalName());
        }
        a.visitMethodInsn(op, impl.getOwner(), impl.getName(), impl.getDesc(), impl.isInterface());
        a.visitInsn(result.getOpcode(Opcodes.IRETURN));
        a.visitMaxs(slot + 2, slot);
        made.add(a);
        d.bsmArgs[1] = new Handle(Opcodes.H_INVOKESTATIC, node.name, name, desc.toString(), (node.access & Opcodes.ACC_INTERFACE) != 0);
        d.bsmArgs[2] = Type.getMethodType(typed.getReturnType(), newParams);
        return true;
    }
}
