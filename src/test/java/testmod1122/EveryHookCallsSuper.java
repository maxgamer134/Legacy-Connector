package testmod1122;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Makes the class a mod could write that overrides every method of a legacy class and answers each with what the class it extends says ({@code return
 * super.x(...)}). In the original that was always harmless: here it finds the defaults that ask the modern object back, which asks the mod again.
 */
public final class EveryHookCallsSuper {
    private EveryHookCallsSuper() {}

    /** How deep a hook may be inside itself (a hook that asks its neighbours is there a few times). */
    private static final int DEEP = 24;
    private static final Map<String, Integer> INSIDE = new HashMap<>();
    /** The hooks that came back to themselves without end, with the call that showed it. */
    public static final Map<String, String> LOOPS = new TreeMap<>();
    /** The hooks that were reached at all. */
    public static final Set<String> REACHED = new TreeSet<>();
    private static String asked = "";
    private static int made;

    /** Not an exception a hook's caller catches. */
    private static final class Loop extends Error {
        Loop(String hook) {
            super(hook, null, false, false);
        }
    }

    public static void enter(String hook) {
        REACHED.add(hook);
        if (INSIDE.merge(hook, 1, Integer::sum) > DEEP) {
            LOOPS.putIfAbsent(hook, asked);
            throw new Loop(hook);
        }
    }

    public static void leave(String hook) {
        INSIDE.merge(hook, -1, Integer::sum);
    }

    private static boolean aHook(Method m) {
        int mod = m.getModifiers();
        return (Modifier.isPublic(mod) || Modifier.isProtected(mod)) && !Modifier.isStatic(mod) && !Modifier.isFinal(mod) && !m.isBridge() && !m.isSynthetic()
                && !m.getName().contains("$") && m.getDeclaringClass() != Object.class;
    }

    private static Map<String, Method> hooks(Class<?> base) {
        Map<String, Method> out = new LinkedHashMap<>();
        Set<String> closed = new TreeSet<>();
        for (Class<?> c = base; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                String key = m.getName() + Type.getMethodDescriptor(m);
                if (Modifier.isFinal(m.getModifiers())) closed.add(key);
                if (aHook(m) && !closed.contains(key)) out.putIfAbsent(key, m);
            }
        }
        // two MCP names of one method, each answering for the other: a mod's class has the one its names were made with
        if (out.containsKey("getTranslationKey()Ljava/lang/String;")) out.remove("getUnlocalizedName()Ljava/lang/String;");
        return out;
    }

    /** A block of such a class; {@code argument} for a constructor that takes one, null for the one without. */
    public static <T> T of(Class<T> base, Class<?> parameter, Object argument) throws ReflectiveOperationException {
        String name = "testmod1122/EveryHook" + made++ + base.getSimpleName(), parent = Type.getInternalName(base), helper = Type.getInternalName(EveryHookCallsSuper.class);
        var w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, parent, null);
        String made = parameter == null ? "()V" : "(" + Type.getDescriptor(parameter) + ")V";
        var init = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", made, null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        if (parameter != null) init.visitVarInsn(Opcodes.ALOAD, 1);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", made, false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        for (var e : hooks(base).entrySet()) {
            Method m = e.getValue();
            Type answer = Type.getReturnType(m);
            var v = w.visitMethod(m.getModifiers() & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED), m.getName(), Type.getMethodDescriptor(m), null, null);
            v.visitCode();
            v.visitLdcInsn(e.getKey());
            v.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "enter", "(Ljava/lang/String;)V", false);
            if (Modifier.isAbstract(m.getModifiers())) {
                if (answer.getSort() == Type.OBJECT || answer.getSort() == Type.ARRAY) v.visitInsn(Opcodes.ACONST_NULL);
                else if (answer.getSort() == Type.FLOAT) v.visitInsn(Opcodes.FCONST_0);
                else if (answer.getSort() == Type.DOUBLE) v.visitInsn(Opcodes.DCONST_0);
                else if (answer.getSort() == Type.LONG) v.visitInsn(Opcodes.LCONST_0);
                else if (answer.getSort() != Type.VOID) v.visitInsn(Opcodes.ICONST_0);
            } else {
                v.visitVarInsn(Opcodes.ALOAD, 0);
                int slot = 1;
                for (Type t : Type.getArgumentTypes(m)) {
                    v.visitVarInsn(t.getOpcode(Opcodes.ILOAD), slot);
                    slot += t.getSize();
                }
                v.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, m.getName(), Type.getMethodDescriptor(m), false);
            }
            v.visitLdcInsn(e.getKey());
            v.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "leave", "(Ljava/lang/String;)V", false);
            v.visitInsn(answer.getOpcode(Opcodes.IRETURN));
            v.visitMaxs(0, 0);
            v.visitEnd();
        }
        w.visitEnd();
        Class<?> type = MethodHandles.lookup().defineClass(w.toByteArray());
        return base.cast(parameter == null ? type.getConstructor().newInstance() : type.getConstructor(parameter).newInstance(argument));
    }

    /** Calls each of the methods with what is there for its parameters; what a call throws does not matter, only whether it goes round. */
    public static void ask(String who, Object on, Iterable<Method> methods, List<?> things) {
        for (Method m : methods) {
            Object[] arguments = new Object[m.getParameterCount()];
            for (int i = 0; i < arguments.length; i++) arguments[i] = one(m.getParameterTypes()[i], things);
            asked = who + "." + m.getName();
            INSIDE.clear();
            try {
                m.setAccessible(true);
                m.invoke(on, arguments);
            } catch (java.lang.reflect.InvocationTargetException e) {
                if (e.getCause() instanceof StackOverflowError) LOOPS.putIfAbsent(asked, "stack overflow");
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        }
        INSIDE.clear();
    }

    /** The hooks of the class, to be asked by {@link #ask}. */
    public static Iterable<Method> of(Class<?> base) {
        return hooks(base).values();
    }

    private static Object one(Class<?> type, List<?> things) {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == float.class) return 0F;
        if (type == double.class) return 0D;
        if (type == long.class) return 0L;
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == char.class) return 'a';
        for (Object thing : things) if (type.isInstance(thing)) return thing;
        if (type == java.util.List.class || type == java.util.Collection.class) return new java.util.ArrayList<>();
        if (type.isEnum()) return type.getEnumConstants()[0];
        return null;
    }

    public static void forget() {
        LOOPS.clear();
        REACHED.clear();
        INSIDE.clear();
    }
}
