package org.kylebeep.legacyconnector.originalcheck.modern;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** An input: what it is now (to try the call) and the code that makes it in the generated class. */
record Expr(Class<?> type, String show, Value value, Code code) {
    interface Value {
        Object get() throws Throwable;
    }

    interface Code {
        void write(MethodVisitor m);
    }

    static Expr plain(Class<?> type, Object v) {
        String show = v instanceof String s ? '"' + s + '"' : String.valueOf(v);
        return new Expr(type, show, () -> v, m -> {
            if (v instanceof Boolean b) m.visitInsn(b ? Opcodes.ICONST_1 : Opcodes.ICONST_0);
            else if (v instanceof Character c) m.visitLdcInsn((int) c);
            else if (v instanceof Byte || v instanceof Short) m.visitLdcInsn(((Number) v).intValue());
            else m.visitLdcInsn(v);
        });
    }

    static Expr field(Field f, String name) {
        return new Expr(f.getType(), f.getDeclaringClass().getSimpleName() + "." + name, () -> {
            f.setAccessible(true);
            return f.get(null);
        }, m -> m.visitFieldInsn(Opcodes.GETSTATIC, Type.getInternalName(f.getDeclaringClass()), f.getName(), Type.getDescriptor(f.getType())));
    }

    static Expr make(Constructor<?> c, List<Expr> args) {
        Class<?> owner = c.getDeclaringClass();
        return new Expr(owner, "new " + owner.getSimpleName() + show(args), () -> invoke(() -> c.newInstance(values(args))), m -> {
            m.visitTypeInsn(Opcodes.NEW, Type.getInternalName(owner));
            m.visitInsn(Opcodes.DUP);
            write(m, c.getParameterTypes(), args);
            m.visitMethodInsn(Opcodes.INVOKESPECIAL, Type.getInternalName(owner), "<init>", Type.getConstructorDescriptor(c), false);
        });
    }

    /** {@code on} is null for a static method. */
    static Expr call(Method k, String name, Expr on, List<Expr> args) {
        return new Expr(k.getReturnType(), (on == null ? k.getDeclaringClass().getSimpleName() : on.show) + "." + name + show(args), () -> {
            Object target = on == null ? null : on.value.get();
            return invoke(() -> k.invoke(target, values(args)));
        }, m -> {
            if (on != null) on.write(m, seenAs(k.getDeclaringClass(), on.type));
            write(m, k.getParameterTypes(), args);
            instruction(m, k, on == null ? null : on.type);
        });
    }

    static void instruction(MethodVisitor m, Method k) {
        instruction(m, k, null);
    }

    /** The call as a compiler writes it: on the class the object is known as, with the method's shape there. */
    static void instruction(MethodVisitor m, Method k, Class<?> known) {
        Class<?> owner = known == null || Modifier.isStatic(k.getModifiers()) ? k.getDeclaringClass() : seenAs(k.getDeclaringClass(), known);
        if (owner != k.getDeclaringClass()) {
            for (Method there : owner.getMethods()) {
                if (!there.isBridge() && there.getName().equals(k.getName()) && java.util.Arrays.equals(there.getParameterTypes(), k.getParameterTypes()) && !Modifier.isStatic(there.getModifiers())) {
                    k = there;
                    break;
                }
            }
        }
        m.visitMethodInsn(Modifier.isStatic(k.getModifiers()) ? Opcodes.INVOKESTATIC : owner.isInterface() ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL,
                Type.getInternalName(owner), k.getName(), Type.getMethodDescriptor(k), owner.isInterface());
    }

    static Class<?> seenAs(Class<?> declaring, Class<?> known) {
        return declaring != Object.class && declaring.isAssignableFrom(known) && Inputs.open(known) && !known.isArray() ? known : declaring;
    }

    static Expr function(Class<?> type, Expr answer) {
        return new Expr(type, type.getSimpleName() + "->" + answer.show, () -> original.calls.Fn.of(type.getName(), answer.value.get()), m -> {
            m.visitLdcInsn(type.getName());
            answer.write(m, Object.class);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "original/calls/Fn", "of", "(Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;", false);
            m.visitTypeInsn(Opcodes.CHECKCAST, Type.getInternalName(type));
        });
    }

    /** A list, set or the like made of an array: {@code owner.name(Object[])}. */
    static Expr gathered(Class<?> type, Class<?> owner, String name, List<Expr> elements) {
        Expr array = array(Object.class, elements);
        return new Expr(type, name + show(elements), () -> owner.getMethod(name, Object[].class).invoke(null, array.value.get()), m -> {
            array.code.write(m);
            Method k;
            try {
                k = owner.getMethod(name, Object[].class);
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException(e);
            }
            instruction(m, k);
        });
    }

    static Expr array(Class<?> component, List<Expr> elements) {
        return new Expr(component.arrayType(), component.getSimpleName() + "[]" + show(elements), () -> {
            Object a = java.lang.reflect.Array.newInstance(component, elements.size());
            for (int i = 0; i < elements.size(); i++) java.lang.reflect.Array.set(a, i, elements.get(i).value.get());
            return a;
        }, m -> {
            m.visitLdcInsn(elements.size());
            if (component.isPrimitive()) {
                m.visitIntInsn(Opcodes.NEWARRAY, switch (component.getName()) {
                    case "boolean" -> Opcodes.T_BOOLEAN;
                    case "char" -> Opcodes.T_CHAR;
                    case "float" -> Opcodes.T_FLOAT;
                    case "double" -> Opcodes.T_DOUBLE;
                    case "byte" -> Opcodes.T_BYTE;
                    case "short" -> Opcodes.T_SHORT;
                    case "int" -> Opcodes.T_INT;
                    default -> Opcodes.T_LONG;
                });
            } else {
                m.visitTypeInsn(Opcodes.ANEWARRAY, Type.getInternalName(component));
            }
            for (int i = 0; i < elements.size(); i++) {
                m.visitInsn(Opcodes.DUP);
                m.visitLdcInsn(i);
                elements.get(i).write(m, component);
                m.visitInsn(Type.getType(component).getOpcode(Opcodes.IASTORE));
            }
        });
    }

    /** The value as {@code wanted} on the stack. */
    void write(MethodVisitor m, Class<?> wanted) {
        code.write(m);
        if (type.isPrimitive() && !wanted.isPrimitive()) box(m, type);
        else if (!wanted.isPrimitive() && wanted != Object.class && !wanted.isAssignableFrom(type)) m.visitTypeInsn(Opcodes.CHECKCAST, Type.getInternalName(wanted));
    }

    static void write(MethodVisitor m, Class<?>[] types, List<Expr> args) {
        for (int i = 0; i < types.length; i++) args.get(i).write(m, types[i]);
    }

    static void box(MethodVisitor m, Class<?> primitive) {
        if (primitive == void.class) {
            m.visitInsn(Opcodes.ACONST_NULL);
            return;
        }
        Class<?> box = java.lang.invoke.MethodType.methodType(primitive).wrap().returnType();
        m.visitMethodInsn(Opcodes.INVOKESTATIC, Type.getInternalName(box), "valueOf", "(" + Type.getDescriptor(primitive) + ")" + Type.getDescriptor(box), false);
    }

    static Object[] values(List<Expr> args) throws Throwable {
        List<Object> out = new ArrayList<>();
        for (Expr e : args) out.add(e.value.get());
        return out.toArray();
    }

    static String show(List<Expr> args) {
        return args.stream().map(Expr::show).collect(Collectors.joining(", ", "(", ")"));
    }

    private static Object invoke(Value call) throws Throwable {
        try {
            return call.get();
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
