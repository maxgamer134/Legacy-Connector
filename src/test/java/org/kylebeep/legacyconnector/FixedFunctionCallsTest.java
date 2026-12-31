package org.kylebeep.legacyconnector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * The game's OpenGL context is a core one: LWJGL has no address there for {@code glColor4f}, {@code glPushMatrix} and the other fixed-function calls and ends the
 * game when one is made. The layer's own code reaches them through the shims' {@code GL11}, never through LWJGL's. Which calls are gone is read from LWJGL:
 * {@code GL11} has them all, {@code GL11C} those of the core.
 */
class FixedFunctionCallsTest {
    private final Map<String, Set<String>> gone = new HashMap<>();

    /** The methods of an LWJGL class that its core half does not have; none for a class without one ({@code GL11C} itself, an extension). */
    private Set<String> gone(String owner) {
        return gone.computeIfAbsent(owner, o -> {
            Set<String> core = o.matches("org/lwjgl/opengl/GL\\d\\d") ? methods(o + "C") : Set.of(), all = new HashSet<>();
            if (!core.isEmpty()) all.addAll(methods(o));
            all.removeAll(core);
            return all;
        });
    }

    private static Set<String> methods(String name) {
        Set<String> out = new HashSet<>();
        try (var in = FixedFunctionCallsTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            if (in == null) return out;
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String method, String desc, String signature, String[] exceptions) {
                    if (method.startsWith("gl") || method.startsWith("ngl")) out.add(method + desc);
                    return null;
                }
            }, ClassReader.SKIP_CODE);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out;
    }

    private Set<String> calls(byte[] file) {
        Set<String> found = new TreeSet<>();
        ClassReader reader = new ClassReader(file);
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String method, String desc, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    private void call(String owner, String name, String type) {
                        if (gone(owner).contains(name + type)) found.add(reader.getClassName() + "." + method + ": " + owner.substring(owner.lastIndexOf('/') + 1) + "." + name);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String type, boolean itf) {
                        call(owner, name, type);
                    }

                    @Override
                    public void visitInvokeDynamicInsn(String name, String type, Handle bootstrap, Object... args) {
                        for (Object arg : args) if (arg instanceof Handle h) call(h.getOwner(), h.getName(), h.getDesc());
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found;
    }

    /** Made here, so that the check is known to see such calls. */
    private static final class Wrong {
        static Runnable direct() {
            org.lwjgl.opengl.GL11.glEnable(1);
            org.lwjgl.opengl.GL11.glPushMatrix();
            return org.lwjgl.opengl.GL11::glPopMatrix;
        }
    }

    @Test
    void theCheckSeesThem() throws IOException {
        try (var in = Wrong.class.getResourceAsStream("FixedFunctionCallsTest$Wrong.class")) {
            String of = "org/kylebeep/legacyconnector/FixedFunctionCallsTest$Wrong.direct: GL11.";
            assertEquals(Set.of(of + "glPushMatrix", of + "glPopMatrix"), calls(in.readAllBytes()));
        }
    }

    @Test
    void noClassOfTheLayerCallsThem() throws Exception {
        Path main = Path.of(legacyconnector.v1_7_10.net.minecraft.block.Block.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<Path> files;
        try (Stream<Path> walk = Files.walk(main)) {
            files = walk.filter(p -> p.toString().endsWith(".class")).toList();
        }
        assertTrue(files.size() > 1000, "the compiled classes are looked at: " + files.size());
        Set<String> found = new TreeSet<>();
        for (Path file : files) found.addAll(calls(Files.readAllBytes(file)));
        assertEquals(Set.of(), found, "these calls end the game: take the shim's GL11");
    }
}
