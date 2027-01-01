package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** An old player's inventory lets go of a world that was left, also when a mod hooks {@code Inventory.setItem} and reads the player ({@link LeftInventoryRun}). */
class LeftInventoryTest {
    private static final String INVENTORY = "net/minecraft/world/entity/player/Inventory", PLAYER = "net/minecraft/world/entity/player/Player";

    @TempDir
    Path dir;

    /** The game's class with {@code player.getId()} at the head of {@code setItem}, as an item tracker's mixin has it. */
    private static byte[] hooked() throws Exception {
        try (InputStream in = LeftInventoryTest.class.getClassLoader().getResourceAsStream(INVENTORY + ".class")) {
            ClassReader reader = new ClassReader(in);
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    MethodVisitor to = super.visitMethod(access, name, desc, signature, exceptions);
                    if (!name.equals("setItem")) return to;
                    return new MethodVisitor(Opcodes.ASM9, to) {
                        @Override
                        public void visitCode() {
                            super.visitCode();
                            visitVarInsn(Opcodes.ALOAD, 0);
                            visitFieldInsn(Opcodes.GETFIELD, INVENTORY, "player", "L" + PLAYER + ";");
                            visitMethodInsn(Opcodes.INVOKEVIRTUAL, PLAYER, "getId", "()I", false);
                            visitInsn(Opcodes.POP);
                        }
                    };
                }
            }, 0);
            return writer.toByteArray();
        }
    }

    @Test
    void theSlotsStayAndNoHookIsAskedForThePlayer() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir), target = root.resolve(INVENTORY + ".class");
        Files.createDirectories(target.getParent());
        Files.write(target, hooked());
        assertEquals(List.of("LEFT hook asks left own true 7 minecraft:diamond, 1 minecraft:iron_helmet, 1 minecraft:shield selected 3"),
                FakePlayers1201MixinTest.run(dir, "leave", root, "-Dfile.encoding=UTF-8", LeftInventoryRun.class.getName()).stream()
                        .filter(l -> l.startsWith("LEFT ")).toList());
    }
}
