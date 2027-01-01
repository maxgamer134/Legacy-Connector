package org.kylebeep.legacyconnector.util;

import java.io.InputStream;
import java.lang.reflect.Modifier;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Which classes name one of Minecraft's client classes in a method's signature, by their class files. On a dedicated server a question for the methods of such
 * a class always fails, and the loader writes an error line for every time it is asked (an item with its armour model in one method: four lines, for the four
 * old hooks the layer looks for). {@link Declared} asks here first and gives its answer without the line.
 */
final class ClientSignatures {
    private ClientSignatures() {
    }

    /** The first client class a declared method names, and the first one a public method names; null for none. */
    private record Named(String any, String inPublic) {}

    private static final ClassValue<Named> NAMED = new ClassValue<>() {
        @Override
        protected Named computeValue(Class<?> type) {
            return read(type);
        }
    };

    static boolean onServer() {
        return net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.DEDICATED_SERVER;
    }

    /** The client class {@link Class#getDeclaredMethods} of {@code owner} would load, or null. */
    static String declared(Class<?> owner) {
        return own(owner).any;
    }

    /** The client class {@link Class#getMethod} would load: it goes up from {@code owner} to the first class that has the method. Null for none. */
    static String publicMethod(Class<?> owner, String name, Class<?>... params) {
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            String client = own(c).inPublic;
            if (client != null) return client;
            if (own(c) == PLAIN || OwnMethods.ofFile(c).stream().anyMatch(s -> OwnMethods.isPublic(s, name, params))) return null;
        }
        return null;
    }

    /** The client class {@link Class#getMethods} would load, or null. */
    static String publicMethods(Class<?> owner) {
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            String client = own(c).inPublic;
            if (client != null) return client;
        }
        return null;
    }

    private static final Named PLAIN = new Named(null, null);

    private static Named own(Class<?> c) {
        // Java's own classes name none, and the game's are there as the server has them
        if (c.isPrimitive() || c.isArray() || c.getClassLoader() == null || c.getName().startsWith("net.minecraft.")) return PLAIN;
        return NAMED.get(c);
    }

    private static Named read(Class<?> type) {
        String[] found = new String[3]; // in any method, in a public one, in a lambda's body
        boolean[] removed = {false};
        try (InputStream in = type.getClassLoader().getResourceAsStream(type.getName().replace('.', '/') + ".class")) {
            if (in == null) return new Named(null, null);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    String client = name.startsWith("<") ? null : clientClass(desc);
                    return new MethodVisitor(Opcodes.ASM9) {
                        boolean gone;

                        @Override
                        public AnnotationVisitor visitAnnotation(String annotation, boolean visible) {
                            if (annotation.endsWith("/api/distmarker/OnlyIn;")) gone = true; // the loader takes the method out on the other side
                            return null;
                        }

                        @Override
                        public void visitEnd() {
                            if (gone) removed[0] = true;
                            if (gone || client == null) return;
                            int at = (access & Opcodes.ACC_SYNTHETIC) != 0 && name.startsWith("lambda$") ? 2 : 0;
                            if (found[at] == null) found[at] = client;
                            if (at == 0 && Modifier.isPublic(access) && found[1] == null) found[1] = client;
                        }
                    };
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (java.io.IOException | RuntimeException e) {
            return new Named(null, null);
        }
        // the loader also takes out the lambdas of the methods it removed: which ones those are is its business, so then reflection is asked
        return new Named(found[0] != null || removed[0] ? found[0] : found[2], found[1]);
    }

    /** The first class of the client in a descriptor ({@code net/minecraft/client/model/HumanoidModel}), or null. */
    static String clientClass(String desc) {
        for (int i = desc.indexOf('L'); i >= 0; i = desc.indexOf('L', desc.indexOf(';', i))) {
            if (desc.startsWith("net/minecraft/client/", i + 1) || desc.startsWith("com/mojang/blaze3d/", i + 1)) return desc.substring(i + 1, desc.indexOf(';', i));
        }
        return null;
    }
}
