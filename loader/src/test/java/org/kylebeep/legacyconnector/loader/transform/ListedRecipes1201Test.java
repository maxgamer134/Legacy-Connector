package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A mod's code reads recipes out of a collection of the game, which holds {@code RecipeHolder}s since 1.20.2 (a recipe book fix that sorts the groups by
 * their first recipe's id threw the player out on joining; others walk them with {@code forEach(recipe -> ...)}). The classes are run against small
 * stand-ins of the two game classes and of the layer's helper.
 */
class ListedRecipes1201Test {
    private static final String RECIPE = "net/minecraft/world/item/crafting/Recipe";
    private static final String HOLDER = "net/minecraft/world/item/crafting/RecipeHolder";
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_20_1/migrate/RecipeCompat";
    private static final Handle LMF = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                    + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);

    /** {@code first(List)} casts {@code list.get(0)}; {@code each(List)} walks the list with this object's lambda, which adds what it gets to {@code out}. */
    private static ClassNode mod() {
        ClassNode c = new ClassNode();
        c.version = Opcodes.V17;
        c.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER;
        c.name = "test/RecipeReader";
        c.superName = "java/lang/Object";
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        c.methods.add(init);
        MethodNode first = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "first", "(Ljava/util/List;)L" + RECIPE + ";", null, null);
        first.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        first.instructions.add(new InsnNode(Opcodes.ICONST_0));
        first.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, "java/util/List", "get", "(I)Ljava/lang/Object;", true));
        first.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, RECIPE));
        first.instructions.add(new InsnNode(Opcodes.ARETURN));
        c.methods.add(first);
        MethodNode text = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "text", "(Ljava/util/List;)Ljava/lang/String;", null, null);
        text.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        text.instructions.add(new InsnNode(Opcodes.ICONST_0));
        text.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, "java/util/List", "get", "(I)Ljava/lang/Object;", true));
        text.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, "java/lang/String"));
        text.instructions.add(new InsnNode(Opcodes.ARETURN));
        c.methods.add(text);
        MethodNode body = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC, "lambda$each$0", "(Ljava/util/List;L" + RECIPE + ";)V", null, null);
        body.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        body.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        body.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, "java/util/List", "add", "(Ljava/lang/Object;)Z", true));
        body.instructions.add(new InsnNode(Opcodes.POP));
        body.instructions.add(new InsnNode(Opcodes.RETURN));
        c.methods.add(body);
        MethodNode each = new MethodNode(Opcodes.ACC_PUBLIC, "each", "(Ljava/util/List;)Ljava/util/function/Consumer;", null, null);
        each.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        each.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        each.instructions.add(new InvokeDynamicInsnNode("accept", "(Ltest/RecipeReader;Ljava/util/List;)Ljava/util/function/Consumer;", LMF,
                Type.getMethodType("(Ljava/lang/Object;)V"), new Handle(Opcodes.H_INVOKESPECIAL, c.name, "lambda$each$0", body.desc, false),
                Type.getMethodType("(L" + RECIPE + ";)V")));
        each.instructions.add(new InsnNode(Opcodes.ARETURN));
        c.methods.add(each);
        return c;
    }

    private static byte[] type(String name, int access) {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V17, access, name, null, "java/lang/Object", null);
        w.visitEnd();
        return w.toByteArray();
    }

    private static final class Loader extends ClassLoader {
        private final Map<String, byte[]> classes = new HashMap<>();

        Loader() {
            super(ListedRecipes1201Test.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            byte[] own = classes.get(name.replace('.', '/'));
            if (own == null) return super.loadClass(name, resolve);
            Class<?> k = findLoadedClass(name);
            return k != null ? k : defineClass(name, own, 0, own.length);
        }
    }

    /** The mod's class with the game's two classes (a holder with a public {@code value}, a recipe class) and the helper's {@code listed}. */
    private static Loader load(ClassNode mod) {
        Loader l = new Loader();
        l.classes.put(RECIPE, type(RECIPE, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE));
        ClassWriter own = new ClassWriter(0);
        own.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "test/OwnRecipe", null, "java/lang/Object", new String[] {RECIPE});
        constructor(own);
        l.classes.put("test/OwnRecipe", own.toByteArray());
        ClassWriter holder = new ClassWriter(0);
        holder.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOLDER, null, "java/lang/Object", null);
        holder.visitField(Opcodes.ACC_PUBLIC, "value", "Ljava/lang/Object;", null, null).visitEnd();
        constructor(holder);
        l.classes.put(HOLDER, holder.toByteArray());
        ClassWriter helper = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        helper.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HELPER, null, "java/lang/Object", null);
        MethodVisitor m = helper.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "listed", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        org.objectweb.asm.Label other = new org.objectweb.asm.Label();
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitTypeInsn(Opcodes.INSTANCEOF, HOLDER);
        m.visitJumpInsn(Opcodes.IFEQ, other);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitTypeInsn(Opcodes.CHECKCAST, HOLDER);
        m.visitFieldInsn(Opcodes.GETFIELD, HOLDER, "value", "Ljava/lang/Object;");
        m.visitInsn(Opcodes.ARETURN);
        m.visitLabel(other);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        helper.visitEnd();
        l.classes.put(HELPER, helper.toByteArray());
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        mod.accept(w);
        l.classes.put(mod.name, w.toByteArray());
        return l;
    }

    private static void constructor(ClassWriter w) {
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
        w.visitEnd();
    }

    private static Object[] recipeAndHolder(Loader l) throws Exception {
        Object recipe = l.loadClass("test.OwnRecipe").getConstructor().newInstance();
        Class<?> h = l.loadClass(HOLDER.replace('/', '.'));
        Object holder = h.getConstructor().newInstance();
        h.getField("value").set(holder, recipe);
        return new Object[] {recipe, holder};
    }

    @SuppressWarnings("unchecked")
    private static List<Object> walk(Loader l, Object entry) throws Exception {
        Class<?> k = l.loadClass("test.RecipeReader");
        List<Object> out = new ArrayList<>();
        Consumer<Object> each = (Consumer<Object>) k.getMethod("each", List.class).invoke(k.getConstructor().newInstance(), out);
        List.of(entry).forEach(each);
        return out;
    }

    @Test
    void untranslatedCodeFailsOnTheHolder() throws Exception {
        Loader l = load(mod());
        Object holder = recipeAndHolder(l)[1];
        var first = l.loadClass("test.RecipeReader").getMethod("first", List.class);
        assertTrue(assertThrows(java.lang.reflect.InvocationTargetException.class, () -> first.invoke(null, List.of(holder))).getCause() instanceof ClassCastException);
        assertThrows(ClassCastException.class, () -> walk(l, holder));
    }

    @Test
    void theCastAndTheLambdaGetTheRecipeInEveryStage() throws Exception {
        for (String source : List.of("1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1")) {
            ClassNode c = mod();
            Mc1201Migration.apply(c, new Mc1201Hierarchy(), source.equals("1.20.1") ? Mc1201Tables.get() : Mc1201Tables.forSource(source));
            int methods = c.methods.size();
            Mc1201Migration.apply(c, new Mc1201Hierarchy(), Mc1201Tables.get());
            assertEquals(methods, c.methods.size(), "a second pass adds nothing");
            Loader l = load(c);
            Object[] both = recipeAndHolder(l);
            var first = l.loadClass("test.RecipeReader").getMethod("first", List.class);
            for (Object entry : both) {
                assertEquals(both[0], first.invoke(null, List.of(entry)), source);
                assertEquals(List.of(both[0]), walk(l, entry), source);
            }
        }
    }

    @Test
    void otherCastsStayAsTheyAre() {
        ClassNode c = mod();
        Mc1201Migration.apply(c, new Mc1201Hierarchy(), Mc1201Tables.get());
        for (MethodNode m : c.methods) {
            if (!m.name.equals("text")) continue;
            for (var in : m.instructions) assertFalse(in instanceof MethodInsnNode call && call.owner.equals(HELPER));
        }
    }
}
