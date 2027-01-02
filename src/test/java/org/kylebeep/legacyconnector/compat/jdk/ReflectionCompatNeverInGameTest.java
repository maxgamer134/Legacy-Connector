package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.synth.NeverInGame;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** A class that exists for linking only is not found by name; the synthesized classes of the game are. */
class ReflectionCompatNeverInGameTest {
    private static ClassLoader loader(String name, boolean never) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, name.replace('.', '/'), null, "java/lang/Object", null);
        if (never) cw.visitAnnotation(Type.getDescriptor(NeverInGame.class), true).visitEnd();
        cw.visitEnd();
        byte[] bytes = cw.toByteArray();
        return new ClassLoader(ReflectionCompatNeverInGameTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String asked) throws ClassNotFoundException {
                if (!asked.equals(name)) throw new ClassNotFoundException(asked);
                return defineClass(name, bytes, 0, bytes.length);
            }
        };
    }

    @Test
    void absentByNameWhenTheGameNeverHadIt() {
        String name = "legacyconnector_synth.v1_12_2.net.minecraftforge.client.event.TestOnlyElsewhere";
        assertThrows(ClassNotFoundException.class, () -> ReflectionCompat.forName(name, false, loader(name, true)));
    }

    @Test
    void foundWhenTheGameHadIt() throws Exception {
        String name = "legacyconnector_synth.v1_12_2.net.minecraftforge.client.event.TestInGame";
        ClassLoader loader = loader(name, false);
        assertSame(loader.loadClass(name), ReflectionCompat.forName(name, false, loader));
    }

    /** What a mod of 1.12.2 or older asks for to tell which game it runs on; the names its own game had stay visible. */
    @Test
    void classesOfNewerGamesAreKnownAsSuch() {
        for (String name : new String[] {"net.neoforged.fml.ModLoader", "net.neoforged.neoforge.common.NeoForge", "net.minecraft.SharedConstants",
                "net.minecraft.world.level.Level", "net.minecraft.core.BlockPos"}) assertTrue(ReflectionCompat.isNewerThanOldGame(name), name);
        for (String name : new String[] {null, "net.minecraft.client.Minecraft", "net.minecraft.client.main.Main", "net.minecraft.world.World",
                "net.minecraft.entity.Entity", "net.minecraft.server.MinecraftServer", "net.minecraftforge.fml.common.Loader", "cpw.mods.fml.common.Loader"})
            assertFalse(ReflectionCompat.isNewerThanOldGame(name), name);
    }

    /** A caller that is not a mod of such a version (the layer, a 1.13 or newer mod) keeps seeing the host's classes. */
    @Test
    void othersStillFindThem() throws Exception {
        String name = "net.neoforged.legacyconnectortest.OnlyHere";
        ClassLoader loader = loader(name, false);
        assertSame(loader.loadClass(name), ReflectionCompat.forName(name, false, loader));
    }
}
