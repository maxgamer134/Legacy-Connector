package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** A 1.0 to 1.5.2 mod that adds its armor set to its own copy of the game's player renderer (#786). */
class OwnArmorNamesTest {
    /** A class whose static initializer fills a list of names, like the player renderer's. */
    private static byte[] listing(String name, String... names) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        w.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "j", "[Ljava/lang/String;", null, null).visitEnd();
        var m = w.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        m.visitCode();
        m.visitIntInsn(Opcodes.BIPUSH, names.length);
        m.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/String");
        for (int i = 0; i < names.length; i++) {
            m.visitInsn(Opcodes.DUP);
            m.visitIntInsn(Opcodes.BIPUSH, i);
            m.visitLdcInsn(names[i]);
            m.visitInsn(Opcodes.AASTORE);
        }
        m.visitFieldInsn(Opcodes.PUTSTATIC, name, "j", "[Ljava/lang/String;");
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    private static final String[] SETS = {"cloth", "chain", "iron", "diamond", "gold", "suit"};

    @Test
    void theListOfTheCopyIsKept() {
        for (LegacyVersion version : new LegacyVersion[] {LegacyVersion.V1_2_5, LegacyVersion.V1_4_7, LegacyVersion.V1_5_2}) {
            Map<String, byte[]> classes = new HashMap<>(), resources = new HashMap<>();
            classes.put("mod_Suit", listing("mod_Suit", "one", "two"));
            classes.put("we", listing("we", SETS));
            assertEquals("Armor textures of the jar's own player renderer: [suit]", OwnArmorNames.keep(version, classes, resources));
            assertEquals("cloth\nchain\niron\ndiamond\ngold\nsuit", new String(resources.get(BetaDeobfuscator.ARMOR_NAMES), StandardCharsets.UTF_8));
        }
    }

    @Test
    void anUneditedCopyAndLaterVersionsHaveNone() {
        Map<String, byte[]> resources = new HashMap<>();
        assertNull(OwnArmorNames.keep(LegacyVersion.V1_2_5, Map.of("we", listing("we", "cloth", "chain", "iron", "diamond", "gold")), resources));
        assertNull(OwnArmorNames.keep(LegacyVersion.V1_7_10, Map.of("we", listing("we", SETS)), resources));
        assertNull(OwnArmorNames.keep(LegacyVersion.V1_2_5, Map.of("a/mod/Names", listing("a/mod/Names", SETS)), resources), "a mod's own class");
        assertEquals(Map.of(), resources);
    }
}
