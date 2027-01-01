package org.kylebeep.legacyconnector.compat.tinkers;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * A subclass of another mod's abstract class, made at run time for a mod this project does not compile against: its constructor is
 * {@code (String, int, InvocationHandler)}, passing the first two to the {@code (String, int)} constructor of the base, and the named methods of
 * an interface of the base call the handler, as a {@link java.lang.reflect.Proxy} would. Every other method is the base's own.
 */
final class ForwardingSubclass {
    private static final AtomicInteger COUNT = new AtomicInteger();

    private ForwardingSubclass() {}

    /** The subclass of {@code base} that forwards {@code methods} of {@code iface} (which {@code base} implements). */
    static Class<?> define(Class<?> base, Class<?> iface, Set<String> methods) throws ReflectiveOperationException {
        List<Method> forwarded = new ArrayList<>();
        for (Method m : iface.getMethods()) {
            if (methods.contains(m.getName()) && !Modifier.isStatic(m.getModifiers())) forwarded.add(m);
        }
        String name = "legacyconnector.generated.Forwarding" + base.getSimpleName() + COUNT.incrementAndGet();
        byte[] bytes = bytes(name.replace('.', '/'), base, iface, forwarded);
        Class<?> made = new ClassLoader(base.getClassLoader()) {
            Class<?> add() {
                return defineClass(name, bytes, 0, bytes.length);
            }
        }.add();
        made.getField("methods").set(null, forwarded.toArray(Method[]::new));
        return made;
    }

    private static byte[] bytes(String name, Class<?> base, Class<?> iface, List<Method> forwarded) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        String parent = Type.getInternalName(base);
        String handler = Type.getDescriptor(InvocationHandler.class);
        cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, parent, null);
        cw.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "handler", handler, null, null).visitEnd();
        // the Method objects the handler is given, filled after the class is defined
        cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "methods", "[Ljava/lang/reflect/Method;", null, null).visitEnd();

        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(Ljava/lang/String;I" + handler + ")V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitVarInsn(Opcodes.ALOAD, 1);
        init.visitVarInsn(Opcodes.ILOAD, 2);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", "(Ljava/lang/String;I)V", false);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitVarInsn(Opcodes.ALOAD, 3);
        init.visitFieldInsn(Opcodes.PUTFIELD, name, "handler", handler);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        for (int i = 0; i < forwarded.size(); i++) {
            Method m = forwarded.get(i);
            MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, m.getName(), Type.getMethodDescriptor(m), null, null);
            mv.visitCode();
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitFieldInsn(Opcodes.GETFIELD, name, "handler", handler);
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitFieldInsn(Opcodes.GETSTATIC, name, "methods", "[Ljava/lang/reflect/Method;");
            mv.visitLdcInsn(i);
            mv.visitInsn(Opcodes.AALOAD);
            Class<?>[] params = m.getParameterTypes();
            mv.visitLdcInsn(params.length);
            mv.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
            int slot = 1;
            for (int p = 0; p < params.length; p++) {
                Type type = Type.getType(params[p]);
                mv.visitInsn(Opcodes.DUP);
                mv.visitLdcInsn(p);
                mv.visitVarInsn(type.getOpcode(Opcodes.ILOAD), slot);
                if (params[p].isPrimitive()) {
                    Class<?> box = java.lang.invoke.MethodType.methodType(params[p]).wrap().returnType();
                    mv.visitMethodInsn(Opcodes.INVOKESTATIC, Type.getInternalName(box), "valueOf",
                            Type.getMethodDescriptor(Type.getType(box), type), false);
                }
                mv.visitInsn(Opcodes.AASTORE);
                slot += type.getSize();
            }
            mv.visitMethodInsn(Opcodes.INVOKEINTERFACE, Type.getInternalName(InvocationHandler.class), "invoke",
                    "(Ljava/lang/Object;Ljava/lang/reflect/Method;[Ljava/lang/Object;)Ljava/lang/Object;", true);
            Class<?> out = m.getReturnType();
            if (out == void.class) {
                mv.visitInsn(Opcodes.POP);
                mv.visitInsn(Opcodes.RETURN);
            } else {
                Type type = Type.getType(out);
                if (out.isPrimitive()) {
                    Class<?> box = java.lang.invoke.MethodType.methodType(out).wrap().returnType();
                    mv.visitTypeInsn(Opcodes.CHECKCAST, Type.getInternalName(box));
                    mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, Type.getInternalName(box), out.getName() + "Value",
                            Type.getMethodDescriptor(type), false);
                } else {
                    mv.visitTypeInsn(Opcodes.CHECKCAST, Type.getInternalName(out));
                }
                mv.visitInsn(type.getOpcode(Opcodes.IRETURN));
            }
            mv.visitMaxs(0, 0);
            mv.visitEnd();
        }
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** A new instance of a defined subclass whose forwarded methods call {@code handler}. */
    static Object create(Class<?> subclass, String id, int color, InvocationHandler handler) throws ReflectiveOperationException {
        return subclass.getConstructor(String.class, int.class, InvocationHandler.class).newInstance(id, color, handler);
    }
}
