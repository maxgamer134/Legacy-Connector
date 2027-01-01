package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** A whole jar: a menu that looks for the player among its listeners (1.16.5), and a tag file with Forge's old list of optional entries. */
class PlayerListener1165JarTest implements Opcodes {
    private static final String LISTENER = "net/minecraft/inventory/container/IContainerListener", PLAYER = "net/minecraft/entity/player/ServerPlayerEntity",
            MENU = "net/minecraft/inventory/container/Container";

    @TempDir
    Path dir;

    private JarFile translated(LegacyVersion source) throws Exception {
        ClassNode c = new ClassNode();
        c.version = V1_8;
        c.access = ACC_PUBLIC;
        c.name = "x/Menus";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "added", "(L" + MENU + ";L" + LISTENER + ";)Z", null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKEVIRTUAL, MENU, "func_75132_a", "(L" + LISTENER + ";)V", false);
        m.visitVarInsn(ALOAD, 1);
        m.visitTypeInsn(CHECKCAST, PLAYER);
        m.visitInsn(POP);
        m.visitVarInsn(ALOAD, 1);
        m.visitTypeInsn(INSTANCEOF, PLAYER);
        m.visitInsn(IRETURN);
        c.methods.add(m);
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(w);
        Path input = dir.resolve("in.jar"), output = dir.resolve("out.jar");
        try (var out = new JarOutputStream(Files.newOutputStream(input))) {
            out.putNextEntry(new JarEntry("x/Menus.class"));
            out.write(w.toByteArray());
            out.putNextEntry(new JarEntry("data/x/tags/items/foods.json"));
            out.write("{\"values\":[],\"optional\":[\"other:jam\"]}".getBytes(StandardCharsets.UTF_8));
        }
        LegacyJar legacy = new LegacyJar(input);
        legacy.version = LegacyVersion.V1_20_1;
        legacy.sourceVersion = source;
        Forge1201Transformer t = new Forge1201Transformer(ShimIndex.empty());
        t.useSourceOf(legacy);
        t.transform(legacy, output, Map.of());
        return new JarFile(output.toFile());
    }

    @Test
    void theMenuAsksTheLayer() throws Exception {
        try (JarFile jar = translated(LegacyVersion.V1_16_5)) {
            ClassNode c = new ClassNode();
            try (var in = jar.getInputStream(jar.getJarEntry("x/Menus.class"))) {
                new ClassReader(in.readAllBytes()).accept(c, 0);
            }
            List<String> calls = new ArrayList<>();
            for (MethodNode m : c.methods) {
                if (!m.name.equals("added")) continue;
                for (var in : m.instructions) {
                    if (in instanceof MethodInsnNode call) calls.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                    if (in instanceof TypeInsnNode type) calls.add(type.desc);
                }
            }
            assertEquals(List.of("PlayerListeners1165.addSlotListener", "PlayerListeners1165.asServerPlayer", "PlayerListeners1165.isServerPlayer"), calls);
        }
    }

    @ParameterizedTest
    @EnumSource(value = LegacyVersion.class, names = {"V1_16_5", "V1_15_2", "V1_14_4"})
    void theOptionalEntryStaysInTheTag(LegacyVersion source) throws Exception {
        try (JarFile jar = translated(source); var in = jar.getInputStream(jar.getJarEntry("data/x/tags/item/foods.json"))) {
            String tag = new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("\\s", "");
            assertTrue(tag.contains("{\"id\":\"other:jam\",\"required\":false}"), tag);
        }
    }
}
