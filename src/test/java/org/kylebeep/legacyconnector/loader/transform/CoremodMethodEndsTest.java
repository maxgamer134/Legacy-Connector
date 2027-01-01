package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.mixinplugin.late.EndsHooks;
import org.kylebeep.legacyconnector.mixinplugin.late.EndsTarget;
import org.kylebeep.legacyconnector.mixinplugin.late.FixtureMixinService;
import org.kylebeep.legacyconnector.mixinplugin.late.MethodEndsRun;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** Code a coremod puts at the start and the returns of a method, copied to the same places of the shim's method and applied there by the real Mixin. */
class CoremodMethodEndsTest {
    private static final String TARGET = EndsTarget.class.getName().replace('.', '/'), HOOKS = EndsHooks.class.getName().replace('.', '/');
    private static final String TAG = "legacyconnector/v1_12_2/net/minecraft/nbt/NBTTagCompound", PACKAGE = "mcc_coremod/jtest/";
    private static final Consumer<MethodNode> NOTHING = m -> {};

    private static ClassNode read(String name) throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = CoremodMethodEndsTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            new ClassReader(in).accept(node, 0);
        }
        return node;
    }

    private static void hook(MethodNode m, String name, String desc) {
        m.visitMethodInsn(Opcodes.INVOKESTATIC, HOOKS, name, desc, false);
    }

    /** What a transformer does: code at the start, code before each return. */
    private static void patch(ClassNode c, String name, Consumer<MethodNode> head, Consumer<MethodNode> tail) {
        for (MethodNode m : c.methods) {
            if (!m.name.equals(name)) continue;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() < Opcodes.IRETURN || i.getOpcode() > Opcodes.RETURN) continue;
                MethodNode code = new MethodNode();
                tail.accept(code);
                m.instructions.insertBefore(i, code.instructions);
            }
            MethodNode code = new MethodNode();
            head.accept(code);
            m.instructions.insert(code.instructions);
            m.maxStack += 4;
        }
    }

    private static void enter(MethodNode m, int id) {
        m.visitIntInsn(Opcodes.BIPUSH, id);
        hook(m, "enter", "(I)V");
    }

    private static void filter(MethodNode m, int id) {
        m.visitIntInsn(Opcodes.BIPUSH, id);
        hook(m, "filter", "(ZI)Z");
    }

    private static ClassNode mixin(ClassNode before, ClassNode after) {
        return CoremodMethodEnds.mixin(before, after, PACKAGE, m -> true, m -> m, Set.of(), "test");
    }

    @Test
    void theCodeRunsAtTheSamePlaces(@TempDir Path dir) throws Exception {
        ClassNode after = read(TARGET);
        patch(after, "flag", m -> enter(m, 7), m -> filter(m, 7));
        patch(after, "pick", NOTHING, m -> {
            m.visitVarInsn(Opcodes.ILOAD, 1);
            hook(m, "more", "(II)I");
        });
        patch(after, "name", NOTHING, m -> {
            hook(m, "named", "(Ljava/lang/Object;)Ljava/lang/Object;");
            m.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/String");
        });
        patch(after, "run", m -> {
            Label on = new Label();
            m.visitVarInsn(Opcodes.ILOAD, 1);
            hook(m, "refuse", "(I)Z");
            m.visitJumpInsn(Opcodes.IFEQ, on);
            m.visitInsn(Opcodes.RETURN);
            m.visitLabel(on);
        }, NOTHING);
        patch(after, "measure", m -> {
            Label on = new Label();
            m.visitVarInsn(Opcodes.DLOAD, 1);
            m.visitInsn(Opcodes.D2I);
            m.visitVarInsn(Opcodes.ISTORE, 3);
            m.visitVarInsn(Opcodes.ILOAD, 3);
            hook(m, "refuse", "(I)Z");
            m.visitJumpInsn(Opcodes.IFEQ, on);
            m.visitLdcInsn(0.5);
            m.visitInsn(Opcodes.DRETURN);
            m.visitLabel(on);
        }, NOTHING);
        patch(after, "broken", m -> hook(m, "fails", "()V"), NOTHING);
        patch(after, "closed", m -> enter(m, 8), NOTHING);
        ClassNode tagBefore = read(TAG), tagAfter = read(TAG);
        patch(tagAfter, "hasNoTags", m -> enter(m, 9), m -> filter(m, 9));
        Map<String, String> want = new LinkedHashMap<>();
        want.put("flag", "true [enter 7, body, filter false 7]");
        want.put("pick1", "202 []");
        want.put("pick2", "904 []");
        want.put("name", "<a!> []");
        want.put("run0", "null []");
        want.put("run1", "null [ran 1]");
        want.put("run5", "null []");
        want.put("measure5", "0.5 []");
        want.put("measure1", "1.0 []");
        want.put("broken", "6 [failed on purpose]");
        want.put("closed", "6 []");
        want.put("tag", "false [enter 9, filter true 9]");
        assertEquals(want, run(dir, mixin(read(TARGET), after), mixin(tagBefore, tagAfter)));
    }

    /** A method without a value gets its object and its id at the end, at every return. */
    @Test
    void theEndOfAMethodWithoutAValue(@TempDir Path dir) throws Exception {
        ClassNode after = read(TARGET);
        patch(after, "run", NOTHING, m -> {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitIntInsn(Opcodes.BIPUSH, 3);
            hook(m, "done", "(Ljava/lang/Object;I)V");
        });
        Map<String, String> ran = run(dir, mixin(read(TARGET), after));
        assertEquals("null [done EndsTarget 3]", ran.get("run0"));
        assertEquals("null [ran 1, done EndsTarget 3]", ran.get("run1"));
        assertEquals("false [body]", ran.get("flag"), "no other method is touched");
    }

    /** A coremod's code in front of the sound library's {@code checkPitch()}: it runs once the engine has started a sound, with the sound's OpenAL source. */
    @Test
    void codeInsideAMethodOfTheSoundLibrary(@TempDir Path dir) throws Exception {
        String sound = "legacyconnector/v1_12_2/paulscode/sound/libraries/SourceLWJGLOpenAL", channel = sound.replace("Source", "Channel");
        ClassNode after = read(sound);
        for (MethodNode m : after.methods) {
            if (!m.name.equals("play")) continue;
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (!(i instanceof org.objectweb.asm.tree.MethodInsnNode call) || !call.name.equals("checkPitch")) continue;
                MethodNode code = new MethodNode();
                code.visitVarInsn(Opcodes.ALOAD, 0);
                code.visitFieldInsn(Opcodes.GETFIELD, sound, "channelOpenAL", "L" + channel + ";");
                code.visitFieldInsn(Opcodes.GETFIELD, channel, "ALSource", "Ljava/nio/IntBuffer;");
                code.visitInsn(Opcodes.ICONST_0);
                code.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/nio/IntBuffer", "get", "(I)I", false);
                hook(code, "enter", "(I)V");
                m.instructions.insertBefore(i, code.instructions);
            }
            m.maxStack += 2;
        }
        assertNull(mixin(read(sound), after), "neither its start nor its returns");
        ClassNode inside = CoremodInPlaceSwaps.changedInside(read(sound), after, PACKAGE, m -> true, m -> m, null, "test");
        assertEquals(Map.of("asked", "null []", "started", "null [enter 42]"), run(dir, "sound", inside));
    }

    @Test
    void anotherChangeIsLeftAlone() throws Exception {
        assertReason("changed inside", "flag", m -> {
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() != Opcodes.POP) continue;
                MethodNode code = new MethodNode();
                enter(code, 1);
                m.instructions.insert(i, code.instructions);
            }
        });
        // only one of the two returns
        assertReason("changed inside", "pick", m -> {
            MethodNode code = new MethodNode();
            enter(code, 1);
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() != Opcodes.IRETURN) continue;
                m.instructions.insertBefore(i, code.instructions);
                break;
            }
        });
        assertReason("changes a parameter", "pick", m -> {
            MethodNode code = new MethodNode();
            code.visitVarInsn(Opcodes.ILOAD, 1);
            code.visitInsn(Opcodes.ICONST_1);
            hook(code, "more", "(II)I");
            code.visitVarInsn(Opcodes.ISTORE, 1);
            m.instructions.insert(code.instructions);
        });
        ClassNode after = read(TARGET);
        patch(after, "flag", m -> m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Thread", "yield", "()V", false), NOTHING);
        assertNull(mixin(read(TARGET), after), "no call of a mod's");
        patch(after, "flag", m -> enter(m, 1), NOTHING);
        assertNotNull(mixin(read(TARGET), after));
        assertNull(CoremodMethodEnds.mixin(read(TARGET), after, PACKAGE, m -> true, m -> m, Set.of("flag()Z"), "test"), "a swapped method");
        assertNull(CoremodMethodEnds.mixin(read(TARGET), after, PACKAGE, m -> false, m -> m, Set.of(), "test"), "not a method of the shim class");
    }

    private static void assertReason(String reason, String method, Consumer<MethodNode> change) throws Exception {
        ClassNode after = read(TARGET);
        for (MethodNode m : after.methods) if (m.name.equals(method)) change.accept(m);
        List<String> why = new ArrayList<>();
        assertEquals(List.of(), CoremodMethodEnds.find(read(TARGET), after, m -> true, m -> m, why));
        assertEquals(1, why.size(), why.toString());
        assertTrue(why.getFirst().startsWith(method + "(") && why.getFirst().endsWith("(" + reason + ")"), why.toString());
    }

    private static Map<String, String> run(Path dir, ClassNode... mixins) throws Exception {
        return run(dir, null, mixins);
    }

    private static Map<String, String> run(Path dir, String what, ClassNode... mixins) throws Exception {
        Path root = dir.resolve("root"), log = dir.resolve("log.txt"), argFile = dir.resolve("args");
        StringBuilder names = new StringBuilder();
        for (ClassNode mixin : mixins) {
            assertNotNull(mixin);
            ClassWriter w = new ClassWriter(0);
            mixin.accept(w);
            Path file = root.resolve(mixin.name + ".class");
            Files.createDirectories(file.getParent());
            Files.write(file, w.toByteArray());
            names.append(names.isEmpty() ? "" : ",").append('"').append(mixin.name.substring(PACKAGE.length())).append('"');
        }
        Path services = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(services.getParent());
        Files.writeString(services, FixtureMixinService.Properties.class.getName());
        Files.writeString(root.resolve("ends.json"), "{\"required\":true,\"package\":\"" + PACKAGE.substring(0, PACKAGE.length() - 1).replace('/', '.')
                + "\",\"compatibilityLevel\":\"JAVA_8\",\"mixins\":[" + names + "]}");
        // the class path is longer than a Windows command line takes
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx512m\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
        var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, MethodEndsRun.class.getName(), "ends.json"));
        if (what != null) command.add(what);
        Process p = new ProcessBuilder(command)
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(180, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        String out = Files.readString(log, StandardCharsets.UTF_8);
        assertTrue(out.contains("DONE"), out);
        Map<String, String> ran = new LinkedHashMap<>();
        for (Matcher h = Pattern.compile("RUN ([^=]+)=(.*)").matcher(out); h.find();) ran.put(h.group(1), h.group(2).trim());
        return ran;
    }
}
