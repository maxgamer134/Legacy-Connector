package org.kylebeep.legacyconnector;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * The classes the mod's constructor calls on a dedicated server pass Java's verifier without any client class. Handing a client object to a parameter of
 * another client type makes the verifier load both types; on a server that is an error and the server does not start (nightlies 651 to 653).
 */
class ServerStartClassesTest {
    private static final String LAYER = "org/kylebeep/legacyconnector/";

    @Test
    void verifyWithoutClientClasses() throws Exception {
        List<String> failed = new ArrayList<>();
        Set<String> classes = called();
        assertTrue(classes.contains("org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710"), classes.toString());
        for (String name : classes) {
            String client = clientClassNeeded(name);
            if (client != null) failed.add(name + " needs " + client);
        }
        assertTrue(failed.isEmpty(), String.join("\n", failed));
    }

    @Test
    void theCheckSeesSuchACall() {
        assertTrue(clientClassNeeded(Passes.class.getName()) != null);
    }

    /**
     * Jade loads the plugin of the server half by its name on a dedicated server too. A level of the client handed on as a plain level in one of the classes
     * it registers was enough to lose the whole plugin there ("Error loading plugin", and no legacy block or entity had its server data in the tooltip).
     */
    @Test
    void jadesServerPluginVerifiesWithoutClientClasses() throws Exception {
        Class.forName("snownee.jade.api.IWailaPlugin", false, ServerStartClassesTest.class.getClassLoader()); // else nothing below would be checked
        Set<String> classes = new TreeSet<>();
        java.util.ArrayDeque<String> open = new java.util.ArrayDeque<>(List.of("org.kylebeep.legacyconnector.compat.jade.LegacyConnectorJadeCommonPlugin"));
        while (!open.isEmpty()) {
            String name = open.pop();
            if (classes.add(name)) open.addAll(madeOrCalled(name, classes.size() == 1 ? "register" : "registerCommon"));
        }
        assertTrue(classes.contains("org.kylebeep.legacyconnector.compat.jade.LegacyWailaData1710") && classes.contains("org.kylebeep.legacyconnector.compat.jade.LegacyJade1122"),
                classes.toString());
        List<String> failed = new ArrayList<>();
        for (String name : classes) {
            String client = clientClassNeeded(name);
            if (client != null) failed.add(name + " needs " + client);
        }
        assertTrue(failed.isEmpty(), String.join("\n", failed));
    }

    /** The bridge's own classes that {@code method} of {@code owner} makes or calls statically. */
    private static Set<String> madeOrCalled(String owner, String method) throws IOException {
        Set<String> out = new TreeSet<>();
        String pack = LAYER + "compat/jade/";
        try (InputStream in = ServerStartClassesTest.class.getClassLoader().getResourceAsStream(owner.replace('.', '/') + ".class")) {
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    if (!name.equals(method)) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String callee, String calleeName, String calleeDesc, boolean itf) {
                            if (callee.startsWith(pack) && (opcode == Opcodes.INVOKESTATIC || calleeName.equals("<init>"))) out.add(callee.replace('/', '.'));
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return out;
    }

    /** What must not be in a common class. */
    static final class Passes {
        static void renderer(net.minecraft.client.renderer.entity.EntityRenderer<?> renderer) {}

        static void call(net.minecraft.client.renderer.entity.player.PlayerRenderer renderer) {
            renderer(renderer);
        }
    }

    /** The layer's classes the constructor calls statically, without those it calls on clients only (client packages, checked by their guard). */
    private static Set<String> called() throws IOException {
        Set<String> out = new TreeSet<>();
        try (InputStream in = ServerStartClassesTest.class.getClassLoader().getResourceAsStream(LAYER + "LegacyConnector.class")) {
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String method, String desc, String signature, String[] exceptions) {
                    if (!method.equals("<init>")) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                            if (opcode == Opcodes.INVOKESTATIC && owner.startsWith(LAYER) && !owner.contains("/client/")) out.add(owner.replace('/', '.'));
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return out;
    }

    /** The client class the verifier asked for while linking this class, or null. */
    private static String clientClassNeeded(String name) {
        String[] asked = new String[1];
        ClassLoader parent = ServerStartClassesTest.class.getClassLoader();
        ClassLoader server = new ClassLoader(parent) {
            @Override
            protected Class<?> loadClass(String n, boolean resolve) throws ClassNotFoundException {
                if (n.equals(name)) {
                    synchronized (getClassLoadingLock(n)) {
                        Class<?> c = findLoadedClass(n);
                        if (c != null) return c;
                        try (InputStream in = parent.getResourceAsStream(n.replace('.', '/') + ".class")) {
                            byte[] b = in.readAllBytes();
                            return defineClass(n, b, 0, b.length);
                        } catch (IOException e) {
                            throw new ClassNotFoundException(n, e);
                        }
                    }
                }
                if (n.startsWith("net.minecraft.client.") || n.startsWith("com.mojang.blaze3d.")) {
                    if (asked[0] == null) asked[0] = n;
                    throw new ClassNotFoundException(n);
                }
                return super.loadClass(n, resolve);
            }
        };
        try {
            // asking for the constructors links the class (and with it runs the verifier) but not its static initializer, which would register things twice
            Class.forName(name, false, server).getDeclaredConstructors();
        } catch (Throwable e) {
            for (Throwable t = e; t != null; t = t.getCause()) {
                if (asked[0] != null && t instanceof ClassNotFoundException && asked[0].equals(t.getMessage())) return asked[0];
            }
        }
        return null;
    }
}
