package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** Edits other than a call of a hook: a constant that became a field, a number returned on a hook's answer, an annotation, a class of FML's own. */
class CoremodEditsSeenTest {
    private static ClassNode type(String name, String method, String desc, Consumer<MethodNode> code) {
        ClassNode c = new ClassNode();
        c.version = Opcodes.V1_6;
        c.access = Opcodes.ACC_PUBLIC;
        c.name = name;
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, method, desc, null, null);
        code.accept(m);
        c.methods.add(m);
        return c;
    }

    private static ClassNode server(Consumer<MethodNode> first, Consumer<MethodNode> second) {
        return type("net/minecraft/server/MinecraftServer", "run", "()V", m -> {
            m.visitVarInsn(Opcodes.LLOAD, 1);
            first.accept(m);
            m.visitInsn(Opcodes.LCMP);
            m.visitInsn(Opcodes.POP);
            m.visitVarInsn(Opcodes.LLOAD, 3);
            second.accept(m);
            m.visitInsn(Opcodes.LSUB);
            m.visitVarInsn(Opcodes.LSTORE, 3);
            m.visitInsn(Opcodes.RETURN);
        });
    }

    private static final Consumer<MethodNode> FIFTY = m -> m.visitLdcInsn(50L);

    private static Consumer<MethodNode> field(String owner) {
        return m -> m.visitFieldInsn(Opcodes.GETSTATIC, owner, "millis", "J");
    }

    @Test
    void aConstantThatBecameAFieldIsAHookAtThatConstant() {
        var hooks = CoremodHookDiscovery.hooks(server(FIFTY, FIFTY), server(field("mod/Rate"), field("mod/Rate")));
        assertEquals(List.of("net/minecraft/server/MinecraftServer.run()V#const:50", "net/minecraft/server/MinecraftServer.run()V#const:50@2"),
                hooks.stream().map(CoremodHookDiscovery.Hook::site).toList());
        assertEquals("mod/Rate millis J", hooks.getFirst().owner() + " " + hooks.getFirst().name() + " " + hooks.getFirst().desc());
        assertEquals("net/minecraft/server/MinecraftServer.run()V#const:50\tmod/Rate\tmillis\tJ\t", CoremodHookScan.line(hooks.getFirst(), "", "1.7.10"));
        assertEquals(List.of(), CoremodHookDiscovery.hooks(server(FIFTY, FIFTY), server(field("net/minecraft/util/Rate"), FIFTY)), "a field of the game's own");
    }

    private static ClassNode biome(Consumer<MethodNode> head) {
        return type("net/minecraft/world/biome/BiomeGenBase", "func_150564_a", "(III)F", m -> {
            head.accept(m);
            m.visitVarInsn(Opcodes.ILOAD, 2);
            m.visitIntInsn(Opcodes.BIPUSH, 64);
            m.visitInsn(Opcodes.IADD);
            m.visitInsn(Opcodes.I2F);
            m.visitInsn(Opcodes.FRETURN);
        });
    }

    @Test
    void theNumberReturnedOnAnAnswerIsListed() {
        for (boolean onTrue : new boolean[] {true, false}) {
            var hooks = CoremodHookDiscovery.hooks(biome(m -> {}), biome(m -> {
                Label on = new Label();
                m.visitVarInsn(Opcodes.ILOAD, 2);
                m.visitMethodInsn(Opcodes.INVOKESTATIC, "mod/Hooks", "cold", "(I)Z", false);
                m.visitJumpInsn(onTrue ? Opcodes.IFEQ : Opcodes.IFNE, on);
                m.visitLdcInsn(0.05F);
                m.visitInsn(Opcodes.FRETURN);
                m.visitLabel(on);
            }));
            assertEquals(1, hooks.size());
            assertEquals("answers:" + onTrue + ":0.05", hooks.getFirst().combineOp());
        }
        var own = CoremodHookDiscovery.hooks(biome(m -> {}), biome(m -> {
            m.visitVarInsn(Opcodes.ILOAD, 1);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "mod/Hooks", "temperature", "(I)F", false);
            m.visitInsn(Opcodes.FRETURN);
        }));
        assertEquals("answers:itself", own.getFirst().combineOp());
    }

    @Test
    void anAddedAnnotationGoesOnTheClass() {
        ClassNode before = biome(m -> {}), after = biome(m -> {});
        after.visitAnnotation("Lmod/Marked;", true).visit("value", "x");
        assertFalse(CoremodHookDiscovery.sameStructure(before, after));
        assertTrue(CoremodHookDiscovery.sameStructure(after, after));
        assertEquals(List.of("annotation\tnet/minecraft/world/biome/BiomeGenBase\tmod/Marked\t\t0"),
                CoremodHookDiscovery.additions(before, after).stream().map(Object::toString).toList());
        Set<String> done = new HashSet<>();
        ClassNode mixin = CoremodAdditionMixins.mixin(before, after, "gen/", Set.of(), done, true, true, n -> false);
        assertNotNull(mixin);
        assertEquals("Lmod/Marked;", mixin.visibleAnnotations.getFirst().desc);
        assertEquals(List.of("value", "x"), mixin.visibleAnnotations.getFirst().values);
        assertNull(CoremodAdditionMixins.mixin(before, after, "gen/", Set.of(), done, true, true, n -> false), "once");
        assertNull(CoremodAdditionMixins.mixin(before, after, "gen/", Set.of(), new HashSet<>(), false, true, n -> false), "only for the jar whose transformer did it");
    }

    @Test
    void aHookInFmlsOwnListOfModsHasItsPlacesKey() {
        String list = "cpw/mods/fml/client/GuiModList";
        Consumer<MethodNode> own = m -> {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, list, "buttons", "()V", false);
        };
        var hooks = CoremodHookDiscovery.hooks(type(list, "func_73866_w_", "()V", own.andThen(m -> m.visitInsn(Opcodes.RETURN))), type(list, "func_73866_w_", "()V", own.andThen(m -> {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitMethodInsn(Opcodes.INVOKESTATIC, "mod/Hooks", "buttons", "(L" + list + ";)V", false);
            m.visitInsn(Opcodes.RETURN);
        })));
        assertEquals(List.of(list + ".func_73866_w_()V#tail"), hooks.stream().map(CoremodHookDiscovery.Hook::site).toList());
    }

    @Test
    void fmlsClassesComeFromForgesJar(@TempDir Path dir) throws Exception {
        String handler = "cpw/mods/fml/client/FMLClientHandler";
        assertNull(ForgeBinPatches.NONE.forgeClass(handler));
        Path jar = dir.resolve("forge.jar");
        try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry(handler + ".class"));
            zip.write(new byte[] {1, 2, 3});
        }
        assertArrayEquals(new byte[] {1, 2, 3}, ForgeBinPatches.of(jar).forgeClass(handler));
        assertNull(ForgeBinPatches.of(jar).forgeClass("cpw/mods/fml/client/GuiModList"));
    }
}
