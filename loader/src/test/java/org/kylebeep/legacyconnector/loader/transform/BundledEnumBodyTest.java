package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** A bundled copy of an enum the shim has takes its constant bodies with it: left behind, they extend a final enum. */
class BundledEnumBodyTest {
    private static byte[] type(String name, String superName, int access) {
        var writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, access, name, null, superName, null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    @Test
    void aConstantBodyNamesItsEnum() {
        assertEquals("a/Modifier", LegacyJarTransformer.enumConstantBodyOf("a/Modifier$1", type("a/Modifier$1", "a/Modifier", Opcodes.ACC_ENUM)));
    }

    @Test
    void otherNestedClassesDoNot() {
        assertNull(LegacyJarTransformer.enumConstantBodyOf("a/Modifier$1", type("a/Modifier$1", "java/lang/Object", 0)));
        assertNull(LegacyJarTransformer.enumConstantBodyOf("a/Modifier$1", type("a/Modifier$1", "a/Modifier", 0)));
        assertNull(LegacyJarTransformer.enumConstantBodyOf("a/Modifier$Body", type("a/Modifier$Body", "a/Modifier", Opcodes.ACC_ENUM)));
        assertNull(LegacyJarTransformer.enumConstantBodyOf("a/Modifier", type("a/Modifier", "java/lang/Enum", Opcodes.ACC_ENUM)));
    }
}
