package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

class GeneratedClassesTest {
    private static final Set<String> SHIM = Set.of("legacyconnector/v1_7_10/net/minecraft/inventory/ISidedInventory");

    private static byte[] passThrough(String iface) {
        var writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, "example/Made", null, "java/lang/Object",
                new String[] {iface});
        writer.visitEnd();
        return writer.toByteArray();
    }

    @Test
    void aGameClassAGeneratedClassNamesIsMovedToTheShims() {
        byte[] in = passThrough("net/minecraft/inventory/ISidedInventory");
        byte[] out = GeneratedClasses.translate(in, 0, in.length, "legacyconnector/v1_7_10/", SHIM::contains);
        assertArrayEquals(new String[] {"legacyconnector/v1_7_10/net/minecraft/inventory/ISidedInventory"}, new ClassReader(out).getInterfaces());
        assertEquals("example/Made", new ClassReader(out).getClassName());
    }

    @Test
    void aClassThatNamesNoMovedClassStays() {
        byte[] in = passThrough("net/minecraft/world/Container");
        assertNull(GeneratedClasses.translate(in, 0, in.length, "legacyconnector/v1_7_10/", SHIM::contains));
    }

    @Test
    void theVersionsTranslatedInPlaceAreLeftAlone() {
        assertEquals("legacyconnector/v1_7_10/", GeneratedClasses.root("1.7.10"));
        assertEquals("legacyconnector/v1_12_2/", GeneratedClasses.root("1.12.2"));
        assertEquals("legacyconnector/v1_12_2/", GeneratedClasses.root("1.8.9"));
        assertEquals("legacyconnector/v1_7_10/", GeneratedClasses.root("1.4.7"));
        assertNull(GeneratedClasses.root("1.16.5"));
        assertNull(GeneratedClasses.root("1.20.1"));
        assertNull(GeneratedClasses.root(""));
    }
}
